/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class MainTest {

    /// One fork, no warmup, five short measurement iterations: five samples, quickly.
    private static final Map<String, String> QUICK = Map.of("forks", "1", "warmupIterations", "0",
        "measurementIterations", "5", "time", "10ms");

    /// Whether this test JVM has JaCoCo's agent, as the runner in it reports: a build with jacoco.skip has none.
    private static final boolean TESTS_HAVE_AGENT = ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
        .anyMatch(Main::isCoverageAgent);

    @TempDir
    private Path raw;

    @Test
    @DisplayName("A benchmark is run in a fork of its own, and the runner writes JMH's JSON and its declarations")
    void benchmarkRuns() throws IOException {
        int exit = run(Optional.of("PlainBenchmark\\.noop$"), QUICK, Map.of(), List.of("-Dsoliscode.it=1"));

        assertThat(exit).as(error()).isEqualTo(RunnerFiles.EXIT_MEASURED);
        String jmh = Files.readString(raw.resolve("jmh-0.json"));
        assertThat(jmh).contains("\"benchmark\" : \"com.soliscode.performance.runner.PlainBenchmark.noop\"")
            .contains("\"mode\" : \"avgt\"").contains("-Dsoliscode.it=1").doesNotContain("jacoco");
        String declarations = Files.readString(raw.resolve(RunnerFiles.DECLARATIONS));
        assertThat(declarations).contains("\"name\":\"com.soliscode.performance.runner.PlainBenchmark.noop\"")
            .contains("\"result\":\"jmh-0.json\"").contains("\"jvmArgsAppend\":[\"-Dsoliscode.it=1\"]")
            .contains("\"coverageAgent\":" + TESTS_HAVE_AGENT).contains("\"scenarios\":[]");
    }

    @Test
    @DisplayName("A run writes its load's windows, and each fork its collectors, beside JMH's JSON")
    void loadAndCollectors() throws IOException {
        int exit = run(Optional.of("PlainBenchmark\\.noop$"), QUICK, Map.of(), List.of("-XX:+UseSerialGC"));

        assertThat(exit).as(error()).isEqualTo(RunnerFiles.EXIT_MEASURED);
        String load = Files.readString(raw.resolve(RunnerFiles.LOAD));
        assertThat(load).contains("\"tickRate\":").contains("\"windows\":[{\"startMillis\":");
        try (var files = Files.list(raw)) {
            List<Path> marks = files.filter(file -> file.getFileName().toString().matches("jmh-0-\\d+\\.gc"))
                .toList();
            assertThat(marks).hasSize(1);
            assertThat(Files.readAllLines(marks.getFirst())).contains("Copy", "MarkSweepCompact");
        }
    }

    @Test
    @DisplayName("The plan mode plans and estimates every case, reports its JVM and measures nothing; describe "
        + "writes the JVM alone")
    void planAndDescribe() throws IOException {
        new RunRequest(System.getProperty("java.class.path"), Optional.of("PlainBenchmark\\.noop$|^good$"), QUICK,
            Map.of(), List.of(), List.of(TestOutputs.directory().toString())).store(raw.resolve(RunnerFiles.REQUEST));

        assertThat(Main.run(new String[] {"plan", raw.toString()})).as(error()).isEqualTo(RunnerFiles.EXIT_MEASURED);
        assertThat(Files.readString(raw.resolve(RunnerFiles.PLAN)))
            .containsPattern("\\{\"name\":\"com.soliscode.performance.runner.PlainBenchmark.noop\",\"cases\":1,"
                + "\"seconds\":1\\.0[45]\\d*}")
            .containsPattern("\\{\"name\":\"good\",\"cases\":2,\"seconds\":10\\.0[45]\\d*}");
        assertThat(raw.resolve("jmh-0.json")).doesNotExist();
        assertThat(raw.resolve(RunnerFiles.LOAD)).doesNotExist();
        // the plan reports its JVM too, for the run's key before it measures (design.md, section 12.5)
        assertThat(Files.readString(raw.resolve(RunnerFiles.RUNNER))).contains("\"feature\":"
            + Runtime.version().feature());
        Files.delete(raw.resolve(RunnerFiles.RUNNER));

        assertThat(Main.run(new String[] {"describe", raw.toString()})).isEqualTo(RunnerFiles.EXIT_MEASURED);
        assertThat(Files.readString(raw.resolve(RunnerFiles.RUNNER))).contains("\"vendor\":")
            .contains("\"feature\":" + Runtime.version().feature()).contains("\"garbageCollectors\":[");
        assertThat(Main.run(new String[] {"other", raw.toString()})).isEqualTo(RunnerFiles.EXIT_CONFIGURATION);
        assertThat(Main.run(new String[0])).isEqualTo(RunnerFiles.EXIT_CONFIGURATION);
    }

    @Test
    @DisplayName("A scenario's every point is run its repeats, each in a fresh JVM, and its results written")
    void scenarioRuns() throws IOException {
        int exit = run(Optional.of("^good$"), Map.of(), Map.of(), List.of("-Dsoliscode.scenario=1"));

        assertThat(exit).as(error()).isEqualTo(RunnerFiles.EXIT_MEASURED);
        for (int point = 0; point < 2; point++) {
            for (int repeat = 0; repeat < 5; repeat++) {
                String result = "scenario-0-" + point + "-" + repeat + ".json";
                assertThat(raw.resolve(result)).exists();
                assertThat(raw.resolve(result + ".scratch/ran")).content().endsWith(" [-Dsoliscode.scenario=1]");
            }
        }
        assertThat(Files.readString(raw.resolve("scenario-0-1-0.json")))
            .contains("{\"name\":\"p99\",\"kind\":\"TIME\",\"unit\":\"ms\",\"value\":2.0}")
            .contains("\"bounds\":[{\"metric\":\"p99\",\"limit\":10.0}]")
            .contains("\"factors\":[{\"metric\":\"p99\",\"reference\":{\"size\":\"1\"},\"max\":3.0}]");
        assertThat(Files.readString(raw.resolve(RunnerFiles.DECLARATIONS)))
            .contains("\"class\":\"com.soliscode.performance.runner.TestScenarios$Good\"")
            .contains("\"parameters\":{\"size\":\"2\"},\"estimateMillis\":5")
            .contains("\"benchmarks\":[]");
    }

    @Test
    @DisplayName("A scenario that fails fails the run, naming it and its error")
    void scenarioFails() throws IOException {
        int exit = run(Optional.of("^failing$"), Map.of(), Map.of(), List.of());

        assertThat(exit).isEqualTo(RunnerFiles.EXIT_FAILURE);
        assertThat(error()).contains("the scenario failing failed in scenario-0-0-0.json (exit 1)")
            .contains("the failing scenario failed");
    }

    @Test
    @DisplayName("A configuration error is refused before anything is measured")
    void configurationRefused() throws IOException {
        int exit = run(Optional.of("PlainBenchmark|RefusedBenchmark\\.fewSamples"), QUICK, Map.of(), List.of());

        assertThat(exit).isEqualTo(RunnerFiles.EXIT_CONFIGURATION);
        assertThat(error()).contains("the benchmark com.soliscode.performance.runner.RefusedBenchmark.fewSamples "
            + "measures 1 forks x 2 measurement iterations = 2 samples");
        assertThat(raw.resolve("jmh-0.json")).doesNotExist();
    }

    @Test
    @DisplayName("A module with nothing to measure, or an include that matches nothing, is refused")
    void nothingRefused() throws IOException {
        assertThat(run(Optional.of("^nothing$"), Map.of(), Map.of(), List.of()))
            .isEqualTo(RunnerFiles.EXIT_CONFIGURATION);
        assertThat(error()).contains("no JMH benchmark or scenario matches ^nothing$");
    }

    @Test
    @DisplayName("An include that is not a regular expression is refused")
    void badIncludeRefused() throws IOException {
        assertThat(run(Optional.of("("), Map.of(), Map.of(), List.of())).isEqualTo(RunnerFiles.EXIT_CONFIGURATION);
        assertThat(error()).contains("soliscode.performance.include is not a regular expression");
    }

    @Test
    @DisplayName("A scenario with too few repeats, or no point, is refused")
    void scenarioRefused() throws IOException {
        assertThat(run(Optional.of("^fewRepeats$"), Map.of(), Map.of(), List.of()))
            .isEqualTo(RunnerFiles.EXIT_CONFIGURATION);
        assertThat(error()).contains("the scenario fewRepeats repeats each point 3 times, fewer than the 5");
        assertThat(run(Optional.of("^noPoints$"), Map.of(), Map.of(), List.of()))
            .isEqualTo(RunnerFiles.EXIT_CONFIGURATION);
        assertThat(error()).contains("the scenario noPoints has no point");
    }

    @Test
    @DisplayName("An unexpected failure in the runner is written as its error")
    void unexpectedFailure() throws IOException {
        assertThat(run(Optional.of("^throwing$"), Map.of(), Map.of(), List.of())).isEqualTo(RunnerFiles.EXIT_FAILURE);
        assertThat(error()).contains("the runner failed: java.lang.IllegalStateException: the points cannot be listed");
    }

    @Test
    @DisplayName("Benchmarks and scenarios outside the module's own output directories are not the module's")
    void onlyTheModulesOwn() throws IOException {
        new RunRequest(System.getProperty("java.class.path"), Optional.empty(), QUICK, Map.of(), List.of(),
            List.of(raw.resolve("elsewhere").toString())).store(raw.resolve(RunnerFiles.REQUEST));

        assertThat(Main.run(raw)).isEqualTo(RunnerFiles.EXIT_CONFIGURATION);
        assertThat(error()).contains("no JMH benchmark in its test sources and no scenario");
    }

    @Test
    @DisplayName("The module's own scenarios are found through a symbolic link to its output directory")
    void outputsThroughSymbolicLink() throws IOException {
        Path link = Files.createSymbolicLink(raw.resolve("linked-classes"), TestOutputs.directory());
        new RunRequest(System.getProperty("java.class.path"), Optional.of("^good$"), Map.of(), Map.of(), List.of(),
            List.of(link.toString())).store(raw.resolve(RunnerFiles.REQUEST));

        assertThat(Main.run(raw)).as(error()).isEqualTo(RunnerFiles.EXIT_MEASURED);
        assertThat(raw.resolve("scenario-0-0-0.json")).exists();
    }

    @Test
    @DisplayName("A point listed twice, or two scenarios of one name, are refused")
    void duplicatesRefused() throws IOException {
        assertThat(run(Optional.of("^repeatedPoint$"), Map.of(), Map.of(), List.of()))
            .isEqualTo(RunnerFiles.EXIT_CONFIGURATION);
        assertThat(error()).contains("the scenario repeatedPoint lists a point twice");

        Path output = Files.createDirectories(raw.resolve("module/META-INF/services"));
        Files.writeString(output.resolve("com.soliscode.performance.PerformanceScenario"),
            TestScenarios.Good.class.getName() + "\n" + TestScenarios.Good.class.getName() + "\n"
                + TestScenarios.GoodTwin.class.getName() + "\n");
        new RunRequest(System.getProperty("java.class.path"), Optional.empty(), Map.of(), Map.of(), List.of(),
            List.of(raw.resolve("module").toString())).store(raw.resolve(RunnerFiles.REQUEST));

        assertThat(Main.run(raw)).isEqualTo(RunnerFiles.EXIT_CONFIGURATION);
        assertThat(error()).contains("the scenarios " + TestScenarios.Good.class.getName() + " and "
            + TestScenarios.GoodTwin.class.getName() + " are both named good");
    }

    @Test
    @DisplayName("A scenario the module lists that cannot be loaded is refused, naming it")
    void unloadableScenarioRefused() throws IOException {
        Path output = Files.createDirectories(raw.resolve("module/META-INF/services"));
        Files.writeString(output.resolve("com.soliscode.performance.PerformanceScenario"),
            "# the module's scenarios\ncom.soliscode.Missing\n");
        new RunRequest(System.getProperty("java.class.path"), Optional.empty(), Map.of(), Map.of(), List.of(),
            List.of(raw.resolve("module").toString())).store(raw.resolve(RunnerFiles.REQUEST));

        assertThat(Main.run(raw)).isEqualTo(RunnerFiles.EXIT_CONFIGURATION);
        assertThat(error()).contains("the scenario com.soliscode.Missing, listed in the module's META-INF/services/");
    }

    @Test
    @DisplayName("A missing request fails the run")
    void missingRequestFails() throws IOException {
        assertThat(Main.run(raw)).isEqualTo(RunnerFiles.EXIT_FAILURE);
        assertThat(error()).contains(RunnerFiles.REQUEST);
    }

    @Test
    @DisplayName("Only a -javaagent naming JaCoCo is the coverage agent")
    void coverageAgent() {
        assertThat(Main.isCoverageAgent("-javaagent:/r/org/jacoco/org.jacoco.agent-0.8.16-runtime.jar=destfile=x"))
            .isTrue();
        assertThat(Main.isCoverageAgent("-javaagent:/r/other-agent.jar")).isFalse();
        assertThat(Main.isCoverageAgent("-Djacoco=1")).isFalse();
    }

    private int run(final Optional<String> include, final Map<String, String> defaults,
                    final Map<String, String> overrides, final List<String> jvmOptions) throws IOException {
        new RunRequest(System.getProperty("java.class.path"), include, defaults, overrides, jvmOptions,
            List.of(TestOutputs.directory().toString())).store(raw.resolve(RunnerFiles.REQUEST));
        return Main.run(raw);
    }

    private String error() throws IOException {
        Path error = raw.resolve(RunnerFiles.ERROR);
        return Files.exists(error) ? Files.readString(error) : "no error";
    }
}
