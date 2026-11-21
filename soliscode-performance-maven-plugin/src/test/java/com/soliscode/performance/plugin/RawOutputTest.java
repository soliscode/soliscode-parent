/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soliscode.performance.MetricKind;
import com.soliscode.performance.runner.RunnerFiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class RawOutputTest {

    @TempDir
    private Path raw;

    @Test
    @DisplayName("SampleTime's samples are its iterations, and a scenario's metrics are averaged over its repeats")
    void readsSampleTimeAndScenarios() throws Exception {
        write(RunnerFiles.DECLARATIONS, """
            {"runner":{"coverageAgent":true},
             "benchmarks":[{"name":"a.B.c","result":"jmh-0.json"}],
             "scenarios":[{"name":"feed","points":[{"parameters":{"rate":"100","n":"2"},
                                                   "results":["s-0.json","s-1.json","s-2.json"]}]}]}
            """);
        write("jmh-0.json", """
            [{"benchmark":"a.B.c","mode":"sample","threads":2,
              "primaryMetric":{"score":3.5,"scoreError":0.25,"scoreUnit":"us/op",
                               "rawDataHistogram":[[[[1.0,2]],[[2.0,1]]],[[[1.0,3]]]]}}]
            """);
        write("s-0.json", "{\"metrics\":[{\"name\":\"p99\",\"kind\":\"TIME\",\"unit\":\"ms\",\"value\":1.0}],"
            + "\"bounds\":[{\"metric\":\"p99\",\"limit\":5.0}],"
            + "\"factors\":[{\"metric\":\"p99\",\"reference\":{\"rate\":\"10\",\"n\":\"2\"},\"max\":2.0}]}");
        write("s-1.json", "{\"metrics\":[{\"name\":\"p99\",\"kind\":\"TIME\",\"unit\":\"ms\",\"value\":3.0}]}");
        write("s-2.json", "{\"metrics\":[{\"name\":\"p99\",\"kind\":\"TIME\",\"unit\":\"ms\",\"value\":2.0}]}");

        RawOutput output = RawOutput.read(raw);

        assertThat(output.coverageAgent()).isTrue();
        assertThat(output.cases()).hasSize(2);
        MeasuredCase sample = output.cases().getFirst();
        assertThat(sample.id()).isEqualTo("a.B.c[mode=sample,threads=2]");
        assertThat(sample.metrics().getFirst()).isEqualTo(new MeasuredMetric("score", MetricKind.TIME, "ns", 3500,
            250, 3, "us/op"));
        // the percentiles, per iteration from the histogram: p50 of the iterations is 1, 2, 1 µs
        assertThat(sample.metrics()).extracting(MeasuredMetric::name).containsExactly("score", "p50", "p90", "p99",
            "p99.9");
        assertThat(sample.metrics().get(1).value()).isCloseTo(4000.0 / 3, within(1e-6));
        MeasuredCase scenario = output.cases().get(1);
        assertThat(scenario.id()).isEqualTo("feed[n=2,rate=100]");
        assertThat(scenario.kind()).isEqualTo("scenario");
        MeasuredMetric p99 = scenario.metrics().getFirst();
        assertThat(p99.value()).isEqualTo(2e6);
        assertThat(p99.sourceUnit()).isEqualTo("ms");
        assertThat(scenario.limits().bounds()).containsExactly(new Limits.Bound("p99", 5e6,
            "the scenario's bound of 5.0"));
        assertThat(scenario.limits().factors()).singleElement().satisfies(factor ->
            assertThat(factor.reference()).isEqualTo("feed[n=2,rate=10]"));
        assertThat(p99.samples()).isEqualTo(3);
        // the 99.9% Student-t half-width of 1, 3 and 2: t(0.9995, 2 degrees of freedom) = 31.60, times 1 / sqrt(3)
        assertThat(p99.error()).isCloseTo(18.24e6, within(0.01e6));
    }

    @Test
    @DisplayName("A scenario metric missing from a repeat, or not a number in one, fails the run")
    void incompleteScenarioMetric() throws IOException {
        write(RunnerFiles.DECLARATIONS, """
            {"benchmarks":[],
             "scenarios":[{"name":"feed","points":[{"parameters":{},"results":["s-0.json","s-1.json","s-2.json"]}]}]}
            """);
        write("s-0.json", "{\"metrics\":[{\"name\":\"p99\",\"unit\":\"ms\",\"value\":1.0}]}");
        write("s-1.json", "{\"metrics\":[{\"name\":\"p99\",\"unit\":\"ms\",\"value\":null}]}");
        write("s-2.json", "{\"metrics\":[]}");

        assertThatThrownBy(() -> RawOutput.read(raw)).isInstanceOf(RunFailureException.class)
            .hasMessageContaining("the scenario case feed[] reported its metric p99 as a finite number in 1 of its 3");
    }

    @Test
    @DisplayName("A fork with JaCoCo's agent is found in JMH's JSON, and a scenario metric's unit must not change")
    void forkAgentAndUnits() throws Exception {
        write(RunnerFiles.DECLARATIONS, """
            {"runner":{"coverageAgent":false},"benchmarks":[{"name":"a.B.c","result":"jmh-0.json"}],"scenarios":[]}
            """);
        write("jmh-0.json", """
            [{"benchmark":"a.B.c","mode":"avgt","threads":1,"jvmArgs":["-javaagent:/r/org.jacoco.agent-runtime.jar"],
              "primaryMetric":{"score":1.0,"scoreError":0.1,"scoreUnit":"ns/op","rawData":[[1.0,1.0,1.0,1.0,1.0]]}}]
            """);

        assertThat(RawOutput.read(raw).coverageAgent()).isTrue();

        write(RunnerFiles.DECLARATIONS, """
            {"benchmarks":[],
             "scenarios":[{"name":"feed","points":[{"parameters":{},"results":["s-0.json","s-1.json"]}]}]}
            """);
        write("s-0.json", "{\"metrics\":[{\"name\":\"p99\",\"kind\":\"TIME\",\"unit\":\"ms\",\"value\":1.0}]}");
        write("s-1.json", "{\"metrics\":[{\"name\":\"p99\",\"kind\":\"TIME\",\"unit\":\"us\",\"value\":1000.0}]}");
        assertThatThrownBy(() -> RawOutput.read(raw)).isInstanceOf(RunFailureException.class)
            .hasMessageContaining("reported its metric p99 as TIME ms and as TIME us");
        write("s-1.json", "{\"metrics\":[{\"name\":\"p99\",\"kind\":\"RATE\",\"unit\":\"ms\",\"value\":1.0}]}");
        assertThatThrownBy(() -> RawOutput.read(raw)).hasMessageContaining("as TIME ms and as RATE ms");
    }

    @Test
    @DisplayName("A benchmark's declarations become its limits; its fork's options its effective options")
    void benchmarkLimits() throws Exception {
        write(RunnerFiles.DECLARATIONS, """
            {"runner":{"vendor":"Oracle","feature":25,"garbageCollectors":["G1 Young Generation"]},
             "jvmOptions":["-Xmx1g"],
             "benchmarks":[{"name":"a.B.c","result":"jmh-0.json","factors":[{"reference":"d","max":1.5}],
                            "allocationBound":2.0,"tolerance":{"time":0.2,"allocation":null,"loss":null}}],
             "scenarios":[]}
            """);
        write("jmh-0.json", """
            [{"benchmark":"a.B.c","mode":"thrpt","threads":1,"params":{"n":"8"},"jmhVersion":"1.37",
              "jvmArgs":["-Xmx1g","-ea","-XX:+UseSerialGC"],
              "primaryMetric":{"score":2.0,"scoreError":0.1,"scoreUnit":"ops/us","rawData":[[2,2,2,2,2]]},
              "secondaryMetrics":{"gc.alloc.rate.norm":{"score":0.5,"scoreError":0.0,"scoreUnit":"B/op",
                                                       "rawData":[[0.5,0.5,0.5,0.5,0.5]]}}}]
            """);

        RawOutput output = RawOutput.read(raw);

        MeasuredCase measured = output.cases().getFirst();
        assertThat(measured.id()).isEqualTo("a.B.c[mode=thrpt,threads=1,n=8]");
        assertThat(measured.metrics().getFirst()).isEqualTo(new MeasuredMetric("score", MetricKind.RATE, "ops/s",
            2e6, 1e5, 5, "ops/us"));
        assertThat(measured.metric(RawOutput.ALLOCATION)).hasValueSatisfying(metric ->
            assertThat(metric.kind()).isEqualTo(MetricKind.ALLOCATION));
        assertThat(measured.limits().factors()).containsExactly(new Limits.Factor("score",
            "a.B.d[mode=thrpt,threads=1,n=8]", 1.5, "@Factor(reference = \"d\", max = 1.5)"));
        assertThat(measured.limits().bounds()).containsExactly(new Limits.Bound(RawOutput.ALLOCATION, 2.0,
            "@AllocationBound(bytesPerOp = 2.0)"));
        assertThat(measured.limits().time()).isEqualTo(0.2);
        assertThat(measured.limits().allocation()).isNaN();
        assertThat(measured.jvmOptions()).containsExactly("-Xmx1g", "-XX:+UseSerialGC");
        assertThat(output.runner()).isEqualTo(new HostKey.RunnerJvm("Oracle", "unknown", "25",
            List.of("G1 Young Generation")));
        assertThat(output.jmh()).isEqualTo("1.37");
        assertThat(output.jvmOptions()).containsExactly("-Xmx1g");
    }

    @Test
    @DisplayName("A benchmark that allocated nothing, which JMH reports as gc.alloc.rate alone, allocates 0 B/op")
    void zeroAllocation() throws Exception {
        write(RunnerFiles.DECLARATIONS, """
            {"benchmarks":[{"name":"a.B.c","result":"jmh-0.json","allocationBound":1.0}],"scenarios":[]}
            """);
        write("jmh-0.json", """
            [{"benchmark":"a.B.c","mode":"avgt","threads":1,
              "primaryMetric":{"score":2.0,"scoreError":0.1,"scoreUnit":"ns/op","rawData":[[2,2,2,2,2]]},
              "secondaryMetrics":{"gc.alloc.rate":{"score":0.0,"scoreError":0.0,"scoreUnit":"MB/sec",
                                                  "rawData":[[0,0,0,0,0]]}}}]
            """);

        assertThat(RawOutput.read(raw).cases().getFirst().metric(RawOutput.ALLOCATION)).contains(new MeasuredMetric(
            RawOutput.ALLOCATION, MetricKind.ALLOCATION, "B/op", 0, 0, 5, "B/op"));
    }

    @Test
    @DisplayName("A unit that is not of its metric's kind is refused, naming the case")
    void unknownUnit() throws Exception {
        write(RunnerFiles.DECLARATIONS, """
            {"benchmarks":[{"name":"a.B.c","result":"jmh-0.json"}],"scenarios":[]}
            """);
        write("jmh-0.json", """
            [{"benchmark":"a.B.c","mode":"avgt","threads":1,
              "primaryMetric":{"score":2.0,"scoreError":0.1,"scoreUnit":"ops/s","rawData":[[2,2,2,2,2]]}}]
            """);

        assertThatThrownBy(() -> RawOutput.read(raw)).isInstanceOf(GateException.class)
            .hasMessage("the case a.B.c[mode=avgt,threads=1] reports its metric score in ops/s, which is not a unit of "
                + "a time metric");
    }

    @Test
    @DisplayName("A percentile is the value below which its share of an iteration's samples lies")
    void percentile() throws Exception {
        JsonNode histogram = new ObjectMapper().readTree("[[3.0,1],[1.0,8],[2.0,1]]");

        assertThat(RawOutput.percentile(histogram, 0.5)).isEqualTo(1.0);
        assertThat(RawOutput.percentile(histogram, 0.9)).isEqualTo(2.0);
        assertThat(RawOutput.percentile(histogram, 0.99)).isEqualTo(3.0);
        assertThat(RawOutput.percentile(new ObjectMapper().readTree("[]"), 0.5)).isNaN();
    }

    @Test
    @DisplayName("Output that is missing or not JSON fails, naming the file")
    void unreadable() throws IOException {
        assertThatThrownBy(() -> RawOutput.read(raw)).isInstanceOf(RunFailureException.class)
            .hasMessageContaining(RunnerFiles.DECLARATIONS);
        write(RunnerFiles.DECLARATIONS, "{not json");
        assertThatThrownBy(() -> RawOutput.read(raw)).hasMessageContaining("cannot be read");
    }

    @Test
    @DisplayName("A case id lists its labels, then its parameters in name order")
    void caseIds() {
        assertThat(MeasuredCase.id("x.Y.z", Map.of(), Map.of())).isEqualTo("x.Y.z[]");
        assertThat(MeasuredCase.id("x.Y.z", Map.of("mode", "avgt"), Map.of("b", "2", "a", "1")))
            .isEqualTo("x.Y.z[mode=avgt,a=1,b=2]");
        assertThat(MeasuredCase.id("s", Map.of(), Map.of("a", "x,b=y", "b", "z")))
            .isNotEqualTo(MeasuredCase.id("s", Map.of(), Map.of("a", "x", "b", "y,b=z")))
            .isEqualTo("s[a=x\\,b\\=y,b=z]");
    }

    private void write(final String name, final String content) throws IOException {
        Files.writeString(raw.resolve(name), content);
    }
}
