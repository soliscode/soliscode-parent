/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/// The runner's launches under a comparison configuration (design.md, section 12.6).
class ComparedRunTest {

    /// Two forks, no warmup, five iterations of 20 ms: a measured phase of 100 ms in each fork.
    private static final Map<String, String> TWO_FORKS = Map.of("forks", "2", "warmupIterations", "0",
        "measurementIterations", "5", "time", "20ms");

    /// One call's entry in the calls' file.
    private static final Pattern CALL = Pattern.compile("\\{\"call\":\"(\\w+)\",\"atMillis\":\\d+"
        + "(?:,\"measurement\":(\\d+))?(,\"error\":\"[^\"]*\")?}");

    private static final String CONFIGURATIONS = TestConfigurations.class.getName() + "$";

    @TempDir
    private Path raw;

    @Test
    @DisplayName("Start, a freeze and a resume inside each fork's measurement, then stop; the forks get the id")
    void callsInOrder() throws IOException {
        int exit = run("ComparedBenchmarks\\.noop$", "frozen", "Frozen", TWO_FORKS);

        assertThat(exit).as(error()).isEqualTo(RunnerFiles.EXIT_MEASURED);
        assertThat(calls()).isEqualTo("start freeze@1 resume@1 freeze@2 resume@2 stop");
        assertThat(Files.readString(raw.resolve("jmh-0.json")))
            .contains("-Dsoliscode.performance.configuration=frozen")
            .contains("-Dsoliscode.performance.scratch=" + raw.resolve("scratch-dir"));
        assertThat(Files.readString(raw.resolve(RunnerFiles.CALLS))).doesNotContain("\"error\":\"");
    }

    @Test
    @DisplayName("A measurement that ends frozen is resumed as it ends, before the next and before stop")
    void endsFrozen() throws IOException {
        int exit = run("ComparedBenchmarks\\.noop$", "frozen", "Long", TWO_FORKS);

        assertThat(exit).as(error()).isEqualTo(RunnerFiles.EXIT_MEASURED);
        assertThat(calls()).isEqualTo("start freeze@1 resume@1 freeze@2 resume@2 stop");
    }

    @Test
    @DisplayName("A configuration with no freeze is started and stopped around the cases")
    void noFreeze() throws IOException {
        assertThat(run("ComparedBenchmarks\\.noop$", "quiet", "Quiet", TWO_FORKS)).as(error())
            .isEqualTo(RunnerFiles.EXIT_MEASURED);
        assertThat(calls()).isEqualTo("start stop");
    }

    @Test
    @DisplayName("A start that throws fails the launch, and stop is still called; no case runs")
    void startFails() throws IOException {
        assertThat(run("ComparedBenchmarks\\.noop$", "frozen", "NoStart", TWO_FORKS))
            .isEqualTo(RunnerFiles.EXIT_FAILURE);
        assertThat(calls()).isEqualTo("start! stop");
        assertThat(error()).contains("the comparison configuration frozen did not start");
        assertThat(raw.resolve("jmh-0.json")).doesNotExist();
    }

    @Test
    @DisplayName("A stop that throws fails the launch, its own entry holding its error")
    void stopFails() throws IOException {
        assertThat(run("ComparedBenchmarks\\.noop$", "frozen", "NoStop", TWO_FORKS))
            .isEqualTo(RunnerFiles.EXIT_FAILURE);
        assertThat(calls()).isEqualTo("start stop!");
    }

    @Test
    @DisplayName("A case that fails while frozen is resumed before stop, and no second fork is measured")
    void failsWhileFrozen() throws IOException {
        assertThat(run("ComparedBenchmarks\\.fails$", "frozen", "Long", TWO_FORKS))
            .isEqualTo(RunnerFiles.EXIT_FAILURE);
        assertThat(calls()).isEqualTo("start freeze@1 resume@1 stop");
    }

    @Test
    @DisplayName("A fork that exits with status 0 while frozen is resumed before another fork starts, and fails")
    void exitsWhileFrozen() throws IOException {
        assertThat(run("ComparedBenchmarks\\.exits$", "frozen", "Long", TWO_FORKS))
            .isEqualTo(RunnerFiles.EXIT_FAILURE);
        // whichever way JMH goes on, measurement 1 is resumed before anything else is frozen or stopped
        assertThat(calls()).startsWith("start freeze@1 resume@1").endsWith("stop");
    }

    @Test
    @DisplayName("A warmup fork is measured and frozen as a measured fork is, and the launch completes")
    void warmupFork() throws IOException {
        Map<String, String> defaults = Map.of("forks", "1", "warmupIterations", "0", "measurementIterations", "5",
            "time", "20ms");
        assertThat(run("ComparedBenchmarks\\.warmed$", "frozen", "Frozen", defaults)).as(error())
            .isEqualTo(RunnerFiles.EXIT_MEASURED);
        assertThat(calls()).isEqualTo("start freeze@1 resume@1 freeze@2 resume@2 stop");
    }

    @Test
    @DisplayName("A fork that exits with status 0 in its warmup, before a healthy fork, fails the launch")
    void exitsInWarmup() throws IOException {
        Map<String, String> warmed = Map.of("forks", "2", "warmupIterations", "1", "measurementIterations", "5",
            "time", "20ms");

        assertThat(run("ComparedBenchmarks\\.exitsOnce$", "quiet", "Quiet", warmed))
            .isEqualTo(RunnerFiles.EXIT_FAILURE);
        assertThat(error()).contains("a fork ended before its last measured iteration");
    }

    @Test
    @DisplayName("A healthy fork, then a last fork that exits with status 0 in its warmup, fails the launch at "
        + "Runner.run's return")
    void lastExitsInWarmup() throws IOException {
        Map<String, String> warmed = Map.of("forks", "2", "warmupIterations", "1", "measurementIterations", "5",
            "time", "20ms");

        assertThat(run("ComparedBenchmarks\\.exitsLast$", "quiet", "Quiet", warmed))
            .isEqualTo(RunnerFiles.EXIT_FAILURE);
        assertThat(error()).contains("a fork ended before its last measured iteration");
    }

    @Test
    @DisplayName("A resume that throws aborts the launch at once: stop is called, and no second fork starts")
    void resumeFails() throws Exception {
        request("ComparedBenchmarks\\.noop$", Map.of("frozen", CONFIGURATIONS + "ResumeFails"), TWO_FORKS);

        assertThat(inItsOwnJvm()).isEqualTo(RunnerFiles.EXIT_FAILURE);
        assertThat(calls()).isEqualTo("start freeze@1 resume@1! stop");
        assertThat(error()).contains("cannot resume").contains("the launch was aborted");
        // JMH prints each fork's header before it starts the fork's JVM: the second was never announced
        assertThat(Files.readString(raw.resolve("jmh-0.log"))).contains("# Fork: 1 of 2")
            .doesNotContain("# Fork: 2 of 2");
    }

    @Test
    @DisplayName("A timed resume that throws while the fork runs aborts the launch, and the fork is killed")
    void timedResumeFails() throws Exception {
        Map<String, String> lasting = Map.of("forks", "1", "warmupIterations", "0", "measurementIterations", "5",
            "time", "100ms");
        request("ComparedBenchmarks\\.lingers$", Map.of("frozen", CONFIGURATIONS + "TimedResumeFails"), lasting);

        assertThat(inItsOwnJvm()).isEqualTo(RunnerFiles.EXIT_FAILURE);
        assertThat(calls()).isEqualTo("start freeze@1 resume@1! stop");
        long fork = Long.parseLong(Files.readString(raw.resolve("scratch-dir/fork.pid")).strip());
        // killed with the runner, not left to sleep out the rest of its 3 s invocation
        ProcessHandle.of(fork).ifPresent(handle -> assertThat(handle.onExit().orTimeout(1, TimeUnit.SECONDS).join()
            .isAlive()).isFalse());
    }

    @Test
    @DisplayName("A measurement that ends before its freezeAt calls neither freeze nor resume")
    void endsBeforeFreeze() throws IOException {
        assertThat(run("ComparedBenchmarks\\.noop$", "frozen", "Late", TWO_FORKS)).as(error())
            .isEqualTo(RunnerFiles.EXIT_MEASURED);
        assertThat(calls()).isEqualTo("start stop");
    }

    @Test
    @DisplayName("A freeze that throws, an Error included, aborts the launch at once: stop is called, no second fork")
    void freezeFails() throws Exception {
        request("ComparedBenchmarks\\.noop$", Map.of("frozen", CONFIGURATIONS + "FreezeFails"), TWO_FORKS);

        assertThat(inItsOwnJvm()).isEqualTo(RunnerFiles.EXIT_FAILURE);
        assertThat(calls()).isEqualTo("start freeze@1! stop");
        assertThat(error()).contains("failed to freeze in measurement 1").contains("cannot freeze")
            .contains("the launch was aborted");
        assertThat(Files.readString(raw.resolve("jmh-0.log"))).doesNotContain("# Fork: 2 of 2");
    }

    @Test
    @DisplayName("A comparison's launch runs no sampler, whose samples it never reads")
    void noSampler() throws IOException {
        assertThat(run("ComparedBenchmarks\\.noop$", "quiet", "Quiet", TWO_FORKS)).as(error())
            .isEqualTo(RunnerFiles.EXIT_MEASURED);
        assertThat(raw.resolve(RunnerFiles.LOAD)).doesNotExist();
    }

    @Test
    @DisplayName("A start that throws an Error fails the launch, and stop is still called")
    void startErrs() throws IOException {
        assertThat(run("ComparedBenchmarks\\.noop$", "frozen", "StartErrs", TWO_FORKS))
            .isEqualTo(RunnerFiles.EXIT_FAILURE);
        assertThat(calls()).isEqualTo("start! stop");
    }

    @Test
    @DisplayName("Each repeat of a scenario is a measurement, frozen and resumed, and its JVM gets the properties")
    void scenarioRepeats() throws IOException {
        assertThat(run("^configured$", "frozen", "Frozen", TWO_FORKS)).as(error())
            .isEqualTo(RunnerFiles.EXIT_MEASURED);
        assertThat(calls()).isEqualTo("start freeze@1 resume@1 freeze@2 resume@2 freeze@3 resume@3 freeze@4 resume@4 "
            + "freeze@5 resume@5 stop");
        assertThat(Files.readString(raw.resolve("scenario-0-0-0.json.scratch/properties")))
            .isEqualTo("frozen " + raw.resolve("scratch-dir"));
    }

    @Test
    @DisplayName("A freeze that does not return within the timeout of its measurement's end aborts the launch, "
        + "never waited on")
    void hangingFreeze() throws Exception {
        List<Integer> halts = new ArrayList<>();
        Configured configured = Configured.load(ComparedRunTest.class.getClassLoader(), "frozen",
            CONFIGURATIONS + "HangingFreeze", halts::add, Duration.ofMillis(200));
        Measurements.Open open = configured.open();
        TimeUnit.MILLISECONDS.sleep(50);

        long start = System.nanoTime();
        assertThatThrownBy(open::end).isInstanceOf(MeasurementException.class)
            .hasMessageContaining("did not return within");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        assertThat(halts).containsExactly(RunnerFiles.EXIT_FAILURE);
        // the hung freeze's own entry holds the error, so that the plugin ends the comparison; the stop was called
        assertThat(configured.calls()).anySatisfy(call -> assertThat(call).containsEntry("call", "freeze")
            .hasEntrySatisfying("error", error -> assertThat(error.toString()).contains("did not return within")));
        assertThat(configured.calls()).anySatisfy(call -> assertThat(call).containsEntry("call", "stop"));
    }

    @Test
    @DisplayName("A resume that hangs while its measurement still runs aborts the launch, bounded from its own start")
    void resumeHangsMidMeasurement() throws Exception {
        List<Integer> halts = new CopyOnWriteArrayList<>();
        Configured configured = Configured.load(ComparedRunTest.class.getClassLoader(), "frozen",
            CONFIGURATIONS + "HangingResume", halts::add, Duration.ofMillis(200));
        Measurements.Open open = configured.open();
        // the measurement never ends here, as a scenario waiting on a frozen service would not
        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (halts.isEmpty() && System.nanoTime() < deadline) {
            TimeUnit.MILLISECONDS.sleep(10);
        }

        assertThat(halts).containsExactly(RunnerFiles.EXIT_FAILURE);
        assertThat(configured.calls()).anySatisfy(call -> assertThat(call).containsEntry("call", "resume")
            .hasEntrySatisfying("error", error -> assertThat(error.toString()).contains("did not return within")));
        open.endQuietly();
    }

    @Test
    @DisplayName("A freeze interrupted on its thread still gives stop its whole window before the halt")
    void interruptedFreeze() throws Exception {
        List<Integer> halts = new CopyOnWriteArrayList<>();
        TestConfigurations.InterruptedFreeze.STOPPED.set(false);
        Configured configured = Configured.load(ComparedRunTest.class.getClassLoader(), "frozen",
            CONFIGURATIONS + "InterruptedFreeze", status -> {
                // the halt comes only after stop has ended
                halts.add(TestConfigurations.InterruptedFreeze.STOPPED.get() ? status : -1);
            }, Duration.ofSeconds(5));
        Measurements.Open open = configured.open();
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (halts.isEmpty() && System.nanoTime() < deadline) {
            TimeUnit.MILLISECONDS.sleep(10);
        }

        assertThat(halts).containsExactly(RunnerFiles.EXIT_FAILURE);
        open.endQuietly();
    }

    @Test
    @DisplayName("The plan checks each configuration and writes its factors and times")
    void planChecks() throws IOException {
        request("ComparedBenchmarks\\.noop$", Map.of("frozen", CONFIGURATIONS + "Frozen", "quiet",
            CONFIGURATIONS + "Quiet"), TWO_FORKS);

        assertThat(Main.run(new String[] {"plan", raw.toString()})).as(error()).isEqualTo(RunnerFiles.EXIT_MEASURED);
        assertThat(Files.readString(raw.resolve(RunnerFiles.PLAN))).contains("\"configurations\":[{\"id\":\"frozen\","
            + "\"class\":\"" + CONFIGURATIONS + "Frozen\",\"hostFactors\":{\"freeze\":\"on\"},\"freezeAtMillis\":5,"
            + "\"resumeAtMillis\":15}");
    }

    @Test
    @DisplayName("The plan refuses a class that is not a configuration, times out of order, a freeze never resumed, "
        + "a factor with an =, and an id that is not a name")
    void planRefuses() throws IOException {
        for (final Map.Entry<String, String> refused : Map.of(
            "frozen=" + ComparedRunTest.class.getName(), "with a public no-argument constructor",
            "frozen=" + CONFIGURATIONS + "Backwards", "resumeAt after it",
            "quiet=" + CONFIGURATIONS + "Forever", "both within a day",
            "frozen=" + CONFIGURATIONS + "NoResume", "a freeze is always resumed",
            "frozen=" + CONFIGURATIONS + "BadFactor", "hold no = or line break",
            "two-words=" + CONFIGURATIONS + "Quiet", "does not match").entrySet()) {
            String[] named = refused.getKey().split("=", 2);
            request("ComparedBenchmarks\\.noop$", Map.of(named[0], named[1]), TWO_FORKS);
            assertThat(Main.run(new String[] {"plan", raw.toString()})).isEqualTo(RunnerFiles.EXIT_CONFIGURATION);
            assertThat(error()).contains(refused.getValue());
        }
    }

    /// Runs the runner in a JVM of its own, since an abort halts the runner's, and returns its exit.
    private int inItsOwnJvm() throws IOException, InterruptedException {
        return new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp",
            System.getProperty("java.class.path"), Main.class.getName(), raw.toString()).redirectErrorStream(true)
            .redirectOutput(raw.resolve("runner.out").toFile()).start().waitFor();
    }

    private int run(final String include, final String id, final String configuration,
                    final Map<String, String> defaults) throws IOException {
        request(include, Map.of(id, CONFIGURATIONS + configuration), defaults);
        return Main.run(raw);
    }

    private void request(final String include, final Map<String, String> configurations,
                         final Map<String, String> defaults) throws IOException {
        new RunRequest(System.getProperty("java.class.path"), Optional.of(include), defaults, Map.of(), List.of(),
            List.of(TestOutputs.directory().toString()), configurations,
            Optional.of(raw.resolve("scratch-dir").toString())).store(raw.resolve(RunnerFiles.REQUEST));
    }

    /// The calls, each `name@measurement`, with `!` after one that threw.
    private String calls() throws IOException {
        String json = Files.readString(raw.resolve(RunnerFiles.CALLS));
        StringBuilder calls = new StringBuilder();
        Matcher entry = CALL.matcher(json);
        while (entry.find()) {
            calls.append(calls.isEmpty() ? "" : " ").append(entry.group(1))
                .append(entry.group(2) == null ? "" : "@" + entry.group(2)).append(entry.group(3) == null ? "" : "!");
        }
        return calls.toString();
    }

    private String error() throws IOException {
        Path error = raw.resolve(RunnerFiles.ERROR);
        return Files.exists(error) ? Files.readString(error) : "no error";
    }
}
