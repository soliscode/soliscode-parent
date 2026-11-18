package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
        write("s-0.json", "{\"metrics\":[{\"name\":\"p99\",\"unit\":\"ms\",\"value\":1.0}]}");
        write("s-1.json", "{\"metrics\":[{\"name\":\"p99\",\"unit\":\"ms\",\"value\":3.0}]}");
        write("s-2.json", "{\"metrics\":[{\"name\":\"p99\",\"unit\":\"ms\",\"value\":2.0}]}");

        RawOutput output = RawOutput.read(raw);

        assertThat(output.coverageAgent()).isTrue();
        assertThat(output.cases()).hasSize(2);
        assertThat(output.cases().getFirst()).isEqualTo(new MeasuredCase("a.B.c[mode=sample,threads=2]", "jmh",
            List.of(new MeasuredMetric("score", "us/op", 3.5, 0.25, 3))));
        MeasuredCase scenario = output.cases().get(1);
        assertThat(scenario.id()).isEqualTo("feed[n=2,rate=100]");
        assertThat(scenario.kind()).isEqualTo("scenario");
        MeasuredMetric p99 = scenario.metrics().getFirst();
        assertThat(p99.value()).isEqualTo(2.0);
        assertThat(p99.samples()).isEqualTo(3);
        // the 99.9% Student-t half-width of 1, 3 and 2: t(0.9995, 2 degrees of freedom) = 31.60, times 1 / sqrt(3)
        assertThat(p99.error()).isCloseTo(18.24, within(0.01));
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
