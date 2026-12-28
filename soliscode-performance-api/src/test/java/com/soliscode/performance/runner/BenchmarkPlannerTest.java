/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.runner.BenchmarkListEntry;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.TimeValue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BenchmarkPlannerTest {

    private static final String PACKAGE = "com.soliscode.performance.runner.";

    private static final List<Path> OUTPUTS = List.of(TestOutputs.directory());

    private final ClassLoader loader = getClass().getClassLoader();

    @Test
    @DisplayName("A benchmark that sets nothing runs with the plugin's defaults, each given to JMH")
    void pluginDefaults() throws ConfigurationException {
        PlannedBenchmark plain = plan(JmhSettings.NONE, JmhSettings.NONE, "PlainBenchmark.noop");

        assertThat(plain.modes()).containsExactly(Mode.AverageTime);
        assertThat(plain.effective()).isEqualTo(JmhSettings.PLUGIN);
        assertThat(plain.applied()).isEqualTo(JmhSettings.PLUGIN);
        assertThat(plain.jvmArgs()).isEmpty();
        assertThat(plain.profilesAllocation()).isFalse();
        assertThat(plain.declared()).containsEntry("factors", List.of());
    }

    @Test
    @DisplayName("A module's defaults replace the plugin's")
    void moduleDefaults() throws ConfigurationException {
        JmhSettings defaults = JmhSettings.parse(Map.of("forks", "1", "measurementIterations", "10",
            "time", "50ms", "mode", "thrpt"), "test");

        PlannedBenchmark plain = plan(defaults, JmhSettings.NONE, "PlainBenchmark.noop");

        assertThat(plain.modes()).containsExactly(Mode.Throughput);
        assertThat(plain.forks()).isEqualTo(1);
        assertThat(plain.applied().measurementIterations()).contains(10);
        assertThat(plain.applied().time()).contains(TimeValue.milliseconds(50));
        assertThat(plain.applied().warmupIterations()).contains(4);
    }

    @Test
    @DisplayName("A benchmark's own settings are kept, left to JMH, and its JVM arguments joined to the module's")
    void ownSettingsKept() throws ConfigurationException {
        PlannedBenchmark declared = new BenchmarkPlanner(JmhSettings.NONE, JmhSettings.NONE, List.of("-XX:+UseZGC"),
            loader).plan(BenchmarkPlanner.listed(OUTPUTS), (PACKAGE + "AnnotatedBenchmark.declared")::equals)
            .getFirst();

        assertThat(declared.modes()).containsExactly(Mode.AverageTime, Mode.SampleTime);
        assertThat(declared.applied()).isEqualTo(JmhSettings.NONE);
        assertThat(declared.forks()).isEqualTo(2);
        assertThat(declared.effective().measurementIterations()).contains(3);
        assertThat(declared.effective().time()).contains(TimeValue.milliseconds(30));
        assertThat(declared.effective().warmupTime()).contains(TimeValue.milliseconds(20));
        assertThat(declared.effective().threads()).contains(2);
        assertThat(declared.effective().timeUnit()).contains(TimeUnit.MICROSECONDS);
        assertThat(declared.jvmArgs()).containsExactly("-Xmx64m");
        assertThat(declared.jvmArgsAppend()).containsExactly("-XX:+UseZGC", "-Dannotated=true");
        assertThat(declared.profilesAllocation()).isTrue();
        assertThat(declared.declaration("jmh-0.json")).containsEntry("allocationBound", 1.0)
            .containsEntry("tolerance", Map.of("time", 0.05, "allocation", Double.NaN, "loss", Double.NaN))
            .containsEntry("factors", List.of(Map.of("reference", "reference", "max", 1.5),
                Map.of("reference", "other", "max", 2.0)))
            .containsEntry("modes", List.of("avgt", "sample"));
        Options options = declared.options(Path.of("r.json"), Path.of("r.log")).build();
        assertThat(options.getForkCount().hasValue()).isFalse();
        assertThat(options.getJvmArgs().get()).containsExactly("-Xmx64m");
        assertThat(options.getJvmArgsAppend().get()).containsExactly("-XX:+UseZGC", "-Dannotated=true");
        // the gc profiler for the allocation bound, and the fork mark, which writes each fork's collectors
        assertThat(options.getProfilers()).extracting(profiler -> profiler.getKlass())
            .containsExactly(ForkMark.class.getName(), org.openjdk.jmh.profile.GCProfiler.class.getName());
        assertThat(options.getProfilers().getFirst().getOpts()).isEqualTo("r");
        assertThat(declared.points()).isEqualTo(1);
        assertThat(declared.estimateSeconds()).isPositive();
    }

    @Test
    @DisplayName("A benchmark's declaration holds every setting it runs with, and those the runner gave JMH")
    void declarationSettings() throws ConfigurationException {
        PlannedBenchmark plain = plan(JmhSettings.NONE, JmhSettings.NONE, "PlainBenchmark.noop");

        Map<String, Object> plugin = Map.of("mode", Optional.of("avgt"), "forks", Optional.of(3),
            "warmupIterations", Optional.of(4), "measurementIterations", Optional.of(5),
            "warmupTime", Optional.of("1 s"), "time", Optional.of("1 s"), "threads", Optional.of(1),
            "timeUnit", Optional.of("NANOSECONDS"));
        assertThat(plain.declaration("jmh-3.json"))
            .containsEntry("name", PACKAGE + "PlainBenchmark.noop")
            .containsEntry("settings", plugin)
            .containsEntry("overridden", plugin)
            .containsEntry("jvmArgs", List.of())
            .containsEntry("jvmArgsAppend", List.of())
            .containsEntry("result", "jmh-3.json");
        assertThat(plain.estimateSeconds()).as("3 forks of 4 + 5 iterations of 1 s, and 1 s for each fork")
            .isEqualTo(30.0);
    }

    @Test
    @DisplayName("The command line's overrides replace a benchmark's own settings, and may go below the minimum")
    void overridesWin() throws ConfigurationException {
        JmhSettings overrides = JmhSettings.parse(Map.of("forks", "1", "measurementIterations", "1",
            "threads", "1", "timeUnit", "nanoseconds", "mode", "avgt", "warmupIterations", "0", "time", "1ms"),
            "test");

        PlannedBenchmark declared = plan(JmhSettings.NONE, overrides, "AnnotatedBenchmark.declared");

        assertThat(declared.modes()).containsExactly(Mode.AverageTime);
        assertThat(declared.applied()).isEqualTo(overrides);
        Options options = declared.options(Path.of("r.json"), Path.of("r.log")).build();
        assertThat(options.getForkCount().get()).isEqualTo(1);
        assertThat(options.getMeasurementTime().get()).isEqualTo(TimeValue.milliseconds(1));
        assertThat(options.getWarmupTime().get()).isEqualTo(TimeValue.milliseconds(1));
    }

    @Test
    @DisplayName("A benchmark with fewer than five samples is refused, naming it")
    void fewSamplesRefused() {
        assertThatThrownBy(() -> plan(JmhSettings.NONE, JmhSettings.NONE, "RefusedBenchmark.fewSamples"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("RefusedBenchmark.fewSamples measures 1 forks x 2 measurement iterations")
            .hasMessageContaining("= 2 samples");
    }

    @Test
    @DisplayName("Forks 0 is refused from the annotation, the module's defaults and the command line")
    void noForkRefused() {
        assertThatThrownBy(() -> plan(JmhSettings.NONE, JmhSettings.NONE, "RefusedBenchmark.noFork"))
            .hasMessageContaining("RefusedBenchmark.noFork runs with forks 0, which would run it in the runner's own");
        JmhSettings noFork = new JmhSettings(Optional.empty(), Optional.of(0), Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
        assertThatThrownBy(() -> new BenchmarkPlanner(noFork, JmhSettings.NONE, List.of(), loader))
            .hasMessageContaining("the module's defaults set forks 0");
        assertThatThrownBy(() -> new BenchmarkPlanner(JmhSettings.NONE, noFork, List.of(), loader))
            .hasMessageContaining("the command line's overrides set forks 0");
    }

    @Test
    @DisplayName("A listed benchmark whose class is missing is refused")
    void missingClassRefused() throws ConfigurationException {
        BenchmarkListEntry plain = BenchmarkPlanner.listed(OUTPUTS).stream()
            .filter(entry -> entry.getUsername().endsWith("PlainBenchmark.noop")).findFirst().orElseThrow();
        // the line's fields are prefixed with their lengths, so the class is renamed to one of the same length
        BenchmarkListEntry missing = new BenchmarkListEntry(plain.toLine().replace("PlainBenchmark", "MissingBenchmk"));
        BenchmarkPlanner planner = new BenchmarkPlanner(JmhSettings.NONE, JmhSettings.NONE, List.of(), loader);

        assertThatThrownBy(() -> planner.plan(List.of(missing), name -> true))
            .hasMessageContaining("its class " + PACKAGE + "MissingBenchmk cannot be loaded");
    }

    @Test
    @DisplayName("A group is planned from its members' declarations, which JMH lists under the group's name")
    void groupMembers() throws ConfigurationException {
        PlannedBenchmark group = plan(JmhSettings.NONE, JmhSettings.NONE, "GroupBenchmarks.pingPong");

        assertThat(group.modes()).containsExactly(Mode.Throughput);
        assertThat(group.applied().mode()).isEmpty();
        assertThat(group.profilesAllocation()).isTrue();
        assertThat(group.declared()).containsEntry("allocationBound", 2.0);
        assertThat(group.applied().threads()).contains(1);
        assertThat(group.effective().threads()).as("one thread for each of the group's two members").contains(2);
    }

    @Test
    @DisplayName("A group whose members declare a limit differently is refused")
    void groupConflictRefused() {
        assertThatThrownBy(() -> plan(JmhSettings.NONE, JmhSettings.NONE, "GroupBenchmarks.conflicting"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("GroupBenchmarks.conflicting declares @AllocationBound differently on its methods");
        assertThatThrownBy(() -> plan(JmhSettings.NONE, JmhSettings.NONE, "GroupBenchmarks.factors"))
            .hasMessageContaining("GroupBenchmarks.factors declares @Factor differently on its methods");
    }

    @Test
    @DisplayName("A benchmark in a nested class is loaded by its binary name")
    void nestedClass() throws ConfigurationException {
        List<PlannedBenchmark> planned = new BenchmarkPlanner(JmhSettings.NONE, JmhSettings.NONE, List.of(), loader)
            .plan(BenchmarkPlanner.listed(OUTPUTS), name -> name.contains("NestedBenchmarks"));

        assertThat(planned).singleElement().extracting(PlannedBenchmark::name).asString().endsWith("Inner.run");
    }

    @Test
    @DisplayName("A module without JMH's list has no benchmark")
    void noListNoBenchmark() throws ConfigurationException {
        assertThat(BenchmarkPlanner.listed(List.of(Path.of("/no/such/directory")))).isEmpty();
    }

    private PlannedBenchmark plan(final JmhSettings defaults, final JmhSettings overrides, final String name)
        throws ConfigurationException {
        List<PlannedBenchmark> planned = new BenchmarkPlanner(defaults, overrides, List.of(), loader)
            .plan(BenchmarkPlanner.listed(OUTPUTS), (PACKAGE + name)::equals);
        assertThat(planned).hasSize(1);
        return planned.getFirst();
    }
}
