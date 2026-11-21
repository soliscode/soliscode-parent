/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soliscode.performance.runner.RunnerFiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/// The `compare` goal's module comparison: with the real runner on the plugin's own test classes, and with a
/// simulated launcher for the paths a real runner rarely takes (design.md, section 12.6).
class ModuleCompareTest {

    private static final Path JAVA = Path.of(System.getProperty("java.home"), "bin", "java");

    private static final List<String> CLASSPATH = Arrays.asList(System.getProperty("surefire.test.class.path",
        System.getProperty("java.class.path")).split(File.pathSeparator));

    private static final String OUTPUT = Path.of(System.getProperty("user.dir"), "target", "test-classes").toString();

    /// One fork, no warmup, five iterations of 10 ms.
    private static final Map<String, String> QUICK = Map.of("forks", "1", "warmupIterations", "0",
        "measurementIterations", "5", "time", "10ms");

    private static final Map<String, String> DECLARED = Map.of("quiet", CallLog.Quiet.class.getName(), "frozen",
        CallLog.Frozen.class.getName(), "flaky", CallLog.Flaky.class.getName());

    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir
    private Path basedir;

    private final List<String> lines = new ArrayList<>();

    private final LogSink log = new LogSink() {
        @Override
        public void info(final String line) {
            lines.add("INFO " + line);
        }

        @Override
        public void warn(final String line) {
            lines.add("WARN " + line);
        }
    };

    @BeforeEach
    void turnOn() throws IOException {
        Files.createFile(basedir.resolve(ModuleRun.MARKER));
    }

    @Test
    @DisplayName("Two configurations run interleaved, A B A B, with the freeze in each measurement, both keys, the "
        + "report and its JSON, and nothing written outside compare/")
    void interleaved() throws Exception {
        CompareSummary summary = compare("quiet,frozen", Launcher.process(), Selection.ALL);

        assertThat(lines.stream().filter(line -> line.contains(": round ")).map(line -> line.replaceAll(".*round ",
            ""))).containsExactly("1: quiet", "1: frozen", "2: quiet", "2: frozen", "3: quiet", "3: frozen");
        Path directory = basedir.resolve("target/soliscode-performance/compare").resolve(summary.id());
        assertThat(summary.id()).matches("quiet-vs-frozen-\\d{8}T\\d{6}Z-[0-9a-f]{4}");
        assertThat(Files.readAllLines(directory.resolve("scratch/frozen/calls.log")))
            .containsExactly("start", "freeze", "resume", "stop", "start", "freeze", "resume", "stop", "start",
                "freeze", "resume", "stop");
        JsonNode json = JSON.readTree(directory.resolve(CompareReport.JSON_FILE).toFile());
        assertThat(json.path("configurations").get(0).path("factors").has("project.freeze")).isFalse();
        assertThat(json.path("configurations").get(1).path("factors").path("project.freeze").asText()).isEqualTo("on");
        assertThat(json.path("configurations").get(0).path("hostKey").asText())
            .isNotEqualTo(json.path("configurations").get(1).path("hostKey").asText());
        assertThat(json.path("configurations").get(1).path("launches").get(0).path("calls")).hasSize(4);
        assertThat(json.path("metrics")).isNotEmpty().allSatisfy(metric -> {
            assertThat(metric.path("a")).hasSize(3);
            assertThat(metric.path("caseKind").asText()).isEqualTo("jmh");
        });
        assertThat(json.path("verdict").asText()).isIn(AbComparison.PASSED, AbComparison.FAILED);
        assertThat(json.path("rules").path("time").path("source").asText()).isEqualTo(ComparisonRules.DEFAULT);
        String report = Files.readString(directory.resolve(CompareReport.REPORT));
        assertThat(report).startsWith("# soliscode-performance: core: compare quiet vs frozen")
            .contains("The keys differ in `project.freeze`: none in A, on in B")
            .contains("[mode=avgt,threads=1,tokens=10] (jmh)\n")
            .endsWith("**Verdict: " + summary.line() + "**\n");
        assertThat(lines.getLast()).endsWith(summary.line());
        // no run record, no latest, no gate result
        try (Stream<Path> gate = Files.list(basedir.resolve("target/soliscode-performance"))) {
            assertThat(gate.map(path -> path.getFileName().toString())).containsExactly("compare");
        }
    }

    @Test
    @DisplayName("A launch whose start fails is incomplete, reported, and the comparison goes on to NOT MEASURED")
    void incomplete() throws Exception {
        CompareSummary summary = compare("quiet,flaky", Launcher.process(), Selection.ALL);

        assertThat(summary.result().verdict()).isEqualTo(AbComparison.NOT_MEASURED);
        assertThat(summary.endedEarly()).isEmpty();
        ModuleCompare.Configuration flaky = summary.configurations().getLast();
        assertThat(flaky.runs()).hasSize(3);
        assertThat(flaky.runs().get(1).error()).hasValueSatisfying(error -> assertThat(error)
            .contains("the second start fails"));
        assertThat(flaky.completed()).hasSize(2);
        assertThat(lines).anyMatch(line -> line.startsWith("WARN") && line.contains("round 2: flaky did not complete"));
        String report = Files.readString(basedir.resolve("target/soliscode-performance/compare").resolve(summary.id())
            .resolve(CompareReport.REPORT));
        assertThat(report).contains("- Incomplete: flaky, round 2:");
    }

    @Test
    @DisplayName("A launch with no stop that succeeded ends the comparison, a stop failure behind a case's error too, "
        + "and one with no calls at A's first launch is NOT MEASURED (nothing measured)")
    void endsWithoutStop() throws Exception {
        String caseThenStop = "{\"calls\":[{\"call\":\"start\",\"atMillis\":0},{\"call\":\"stop\",\"atMillis\":1,"
            + "\"error\":\"cannot stop\"}],\"error\":\"the benchmark failed\"}";
        CompareSummary hidden = compare("quiet,frozen", simulated(caseThenStop, RunnerFiles.EXIT_FAILURE),
            Selection.ALL);
        assertThat(hidden.endedEarly()).hasValueSatisfying(why -> assertThat(why).contains("round 1: quiet"));
        assertThat(hidden.configurations().getLast().runs()).isEmpty();

        String resumeFailed = "{\"calls\":[{\"call\":\"start\",\"atMillis\":0},{\"call\":\"freeze\","
            + "\"atMillis\":1,\"measurement\":1},{\"call\":\"resume\",\"atMillis\":2,\"measurement\":1,"
            + "\"error\":\"cannot resume\"},{\"call\":\"stop\",\"atMillis\":3}]}";
        assertThat(ModuleCompare.stopped(new ObjectMapper().readTree(resumeFailed).path("calls"))).isFalse();
        // a failed freeze too, though its stop succeeded: what it froze in part may still be frozen
        String freezeFailed = "{\"calls\":[{\"call\":\"start\",\"atMillis\":0},{\"call\":\"freeze\","
            + "\"atMillis\":1,\"measurement\":1,\"error\":\"cannot freeze\"},{\"call\":\"stop\",\"atMillis\":2}]}";
        assertThat(ModuleCompare.stopped(new ObjectMapper().readTree(freezeFailed).path("calls"))).isFalse();
        assertThat(compare("quiet,frozen", simulated(freezeFailed, RunnerFiles.EXIT_FAILURE), Selection.ALL)
            .endedEarly()).isPresent();
        assertThat(compare("quiet,frozen", simulated(resumeFailed, RunnerFiles.EXIT_FAILURE), Selection.ALL)
            .endedEarly()).isPresent();

        // a runner that cannot be started at all ends the comparison, its report written
        Launcher unstartable = TestMachine.planned((command, out) -> {
            throw new IOException("Cannot run program: error=35, Resource temporarily unavailable");
        });
        CompareSummary spawned = compare("quiet,frozen", unstartable, Selection.ALL);
        assertThat(spawned.endedEarly()).hasValueSatisfying(why -> assertThat(why).contains("could not be started"));
        assertThat(basedir.resolve("target/soliscode-performance/compare").resolve(spawned.id())
            .resolve(CompareReport.REPORT)).exists();

        lines.clear();
        CompareSummary crashed = compare("quiet,frozen", simulated("", 137), Selection.ALL);
        assertThat(crashed.result().metrics()).isEmpty();
        assertThat(crashed.line()).isEqualTo("compare quiet vs frozen: NOT MEASURED (nothing measured)");
        assertThat(crashed.configurations().getFirst().runs().getFirst().error())
            .hasValueSatisfying(error -> assertThat(error).startsWith("exit 137"));
    }

    @Test
    @DisplayName("A launch refused for its configuration ends the comparison as a configuration error")
    void configurationErrorEnds() {
        assertThatThrownBy(() -> compare("quiet,frozen", simulated("", RunnerFiles.EXIT_CONFIGURATION),
            Selection.ALL)).isInstanceOf(GateException.class)
            .hasMessage("soliscode-performance: core: configuration error: simulated");
        assertThat(lines).anyMatch(line -> line.endsWith("round 1: quiet"))
            .noneMatch(line -> line.endsWith("round 1: frozen"));
    }

    @Test
    @DisplayName("A cancelled build ends the comparison as interrupted, not as an incomplete launch")
    void interrupted() {
        Launcher cancelled = TestMachine.planned((command, out) -> {
            Thread.currentThread().interrupt();
            throw new InterruptedException("cancelled");
        });
        try {
            assertThatThrownBy(() -> compare("quiet,frozen", cancelled, Selection.ALL))
                .isInstanceOf(RunFailureException.class).hasMessageContaining("interrupted");
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    @DisplayName("The real launcher kills its process when the wait for it is interrupted")
    void launcherKillsOnInterrupt() throws Exception {
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread waiting = new Thread(() -> {
            try {
                Launcher.process().run(List.of("sleep", "60"),
                    basedir.resolve("sleep.log"));
            } catch (final IOException | InterruptedException e) {
                thrown.set(e);
            }
        });
        waiting.start();
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (ProcessHandle.current().children().noneMatch(ModuleCompareTest::sleeper)
            && System.nanoTime() < deadline) {
            TimeUnit.MILLISECONDS.sleep(20);
        }
        Optional<ProcessHandle> child = ProcessHandle.current().children().filter(ModuleCompareTest::sleeper)
            .findFirst();
        assertThat(child).isPresent();

        waiting.interrupt();
        waiting.join(10_000);

        assertThat(thrown.get()).isInstanceOf(InterruptedException.class);
        assertThat(child.get().onExit().orTimeout(5, TimeUnit.SECONDS).join().isAlive())
            .isFalse();
    }

    /// The launcher's child, `sleep 60`.
    private static boolean sleeper(final ProcessHandle handle) {
        return handle.info().command().map(command -> command.endsWith("sleep")).orElse(false);
    }

    @Test
    @DisplayName("A module not selected with -pl, or declaring neither id, is skipped; one id alone is refused")
    void selection() throws Exception {
        assertThat(new ModuleCompare(module("quiet,frozen"), DECLARED, Map.of(), log, Launcher.process(), JAVA,
            TestMachine.quiet(), Selection.NOT_SELECTED).run()).isEmpty();
        assertThat(lines).contains("INFO soliscode-performance: core: not selected with -pl, so it is not compared");
        assertThat(new ModuleCompare(module("quiet,frozen"), Map.of("other", "x.Y"), Map.of(), log,
            Launcher.process(), JAVA, TestMachine.quiet(), Selection.ALL).run()).isEmpty();
        assertThatThrownBy(() -> new ModuleCompare(module("quiet,frozen"), Map.of("quiet", "x.Y"), Map.of(), log,
            Launcher.process(), JAVA, TestMachine.quiet(), Selection.ALL).run()).isInstanceOf(GateException.class)
            .hasMessageContaining("but the module's <configurations> are [quiet]");
        assertThatThrownBy(() -> new ModuleCompare(module("quiet,frozen"), Map.of("quiet", "x.Y"), Map.of(), log,
            Launcher.process(), JAVA, TestMachine.quiet(), Selection.SELECTED).run()).isInstanceOf(GateException.class);
    }

    @Test
    @DisplayName("Ids that are not names, equal ignoring case, or without a class are refused, and so are bad "
        + "properties")
    void refusals() {
        for (final Map.Entry<Map<String, String>, String> refused : Map.of(
            Map.of("quiet", "x.Y", "frozen", "x.Z", "Frozen", "x.W"), "equal ignoring case",
            Map.of("quiet", "x.Y", "frozen", " "), "gives frozen no class").entrySet()) {
            assertThatThrownBy(() -> new ModuleCompare(module("quiet,frozen"), refused.getKey(), Map.of(), log,
                Launcher.process(), JAVA, TestMachine.quiet(), Selection.ALL).run()).isInstanceOf(GateException.class)
                .hasMessageContaining(refused.getValue());
        }
        for (final Map.Entry<Map<String, String>, String> refused : Map.of(
            Map.of("soliscode.performance.configurations", "quiet"), "two distinct",
            Map.of("soliscode.performance.configurations", "quiet,QUIET", "soliscode.performance.runs", "3"),
            "two distinct",
            Map.of("soliscode.performance.configurations", "quiet,frozen", "soliscode.performance.runs", "2"),
            "at least 3",
            Map.of("soliscode.performance.configurations", "quiet,frozen"), "runs=<N>",
            Map.of("soliscode.performance.configurations", ",bad-id", "soliscode.performance.runs", "3"),
            "each matching",
            Map.of("soliscode.performance.runs", "3"), "configurations=<a>,<b>",
            Map.of("soliscode.performance.configurations", "quiet,frozen", "soliscode.performance.runs", "3",
                "soliscode.performance.fixture.host", "h.json"), "has no property").entrySet()) {
            assertThatThrownBy(() -> CompareProperties.read(refused.getKey(), Map.of()))
                .isInstanceOf(GateException.class).hasMessageContaining(refused.getValue());
        }
    }

    @Test
    @DisplayName("An empty <configurations> element, which Maven gives as null, is refused by name")
    void emptyElement() {
        Map<String, String> declared = new HashMap<>(Map.of("quiet", "x.Y"));
        declared.put("frozen", null);
        assertThatThrownBy(() -> new ModuleCompare(module("quiet,frozen"), declared, Map.of(), log,
            Launcher.process(), JAVA, TestMachine.quiet(), Selection.ALL).run()).isInstanceOf(GateException.class)
            .hasMessageContaining("gives frozen no class");
    }

    @Test
    @DisplayName("Selectors match as Maven's: [groupId]:artifactId or a path, an optional one too")
    void selectors() throws IOException {
        Path core = Files.createDirectories(basedir.resolve("core"));
        Path pom = Files.writeString(core.resolve("pom.xml"), "<project/>");
        Selection.Project module = new Selection.Project("g", "core", core, pom);
        List<Selection.Project> reactor = List.of(module);
        assertThat(Selection.of(List.of(), basedir, reactor, module)).isEqualTo(Selection.ALL);
        assertThat(Selection.of(List.of(":core"), basedir, reactor, module)).isEqualTo(Selection.SELECTED);
        assertThat(Selection.of(List.of("g:core"), basedir, reactor, module)).isEqualTo(Selection.SELECTED);
        assertThat(Selection.of(List.of("h:core"), basedir, reactor, module)).isEqualTo(Selection.NOT_SELECTED);
        assertThat(Selection.of(List.of("core"), basedir, reactor, module)).isEqualTo(Selection.SELECTED);
        assertThat(Selection.of(List.of("?core/pom.xml"), basedir, reactor, module)).isEqualTo(Selection.SELECTED);
        assertThat(Selection.of(List.of("feed"), basedir, reactor, module)).isEqualTo(Selection.NOT_SELECTED);
    }

    @Test
    @DisplayName("A selector is resolved to the first project it matches in the reactor's sorted order, as Maven "
        + "does: of two projects with the same artifact id, the one the other depends on")
    void firstMatch() {
        Selection.Project upstream = new Selection.Project("a", "bench", basedir.resolve("a"),
            basedir.resolve("a/pom.xml"));
        Selection.Project downstream = new Selection.Project("b", "bench", basedir.resolve("b"),
            basedir.resolve("b/pom.xml"));
        // the sorted order: a project ahead of those that depend on it
        List<Selection.Project> reactor = List.of(upstream, downstream);
        assertThat(Selection.of(List.of(":bench"), basedir, reactor, upstream)).isEqualTo(Selection.SELECTED);
        assertThat(Selection.of(List.of(":bench"), basedir, reactor, downstream)).isEqualTo(Selection.NOT_SELECTED);
        // a selector that matches one project alone selects it, wherever it is
        assertThat(Selection.of(List.of("b:bench"), basedir, reactor, downstream)).isEqualTo(Selection.SELECTED);
    }

    @Test
    @DisplayName("A build in which no module compared says so at its last module; one in which any did says nothing")
    void closingLine() {
        Map<String, Object> data = new HashMap<>();
        assertThat(CompareMojo.closing(data, false, false, Selection.ALL)).isEmpty();
        assertThat(CompareMojo.closing(data, false, true, Selection.ALL)).contains("soliscode-performance: compare: "
            + "no module of the build has .performance and both configurations, so nothing was compared");
        assertThat(CompareMojo.closing(data, false, true, Selection.SELECTED)).hasValueSatisfying(line ->
            assertThat(line).contains("no selected module"));
        assertThat(CompareMojo.closing(data, true, false, Selection.ALL)).isEmpty();
        assertThat(CompareMojo.closing(data, false, true, Selection.ALL)).isEmpty();
        File core = new File("core");
        File feed = new File("feed");
        assertThat(CompareMojo.last(List.of(core, feed), feed)).isTrue();
        assertThat(CompareMojo.last(List.of(core, feed), core)).isFalse();
        assertThat(CompareMojo.last(List.of(), core)).isFalse();
    }

    @Test
    @DisplayName("A parallel build is refused: two comparisons at once would load each other's measurements")
    void parallelRefused() throws GateException {
        CompareMojo.refuseParallel(false);
        assertThatThrownBy(() -> CompareMojo.refuseParallel(true)).isInstanceOf(GateException.class)
            .hasMessageContaining("run without -T");
    }

    private CompareSummary compare(final String configurations, final Launcher launcher, final Selection selection)
        throws GateException, RunFailureException {
        return new ModuleCompare(module(configurations), DECLARED, Map.of(), log, launcher, JAVA, TestMachine.quiet(),
            selection).run().orElseThrow();
    }

    private Module module(final String configurations) {
        return Module.of("core", basedir, basedir.resolve("target"), CLASSPATH, Map.of(
            "soliscode.performance.configurations", configurations, "soliscode.performance.runs", "3",
            "soliscode.performance.include", "SpinBenchmark"), Map.of(), List.of(), List.of(), QUICK, List.of(OUTPUT),
            false, false, Map.of(), Map.of(), "core", "0-test");
    }

    /// A runner that plans as the real one does, and whose every launch writes the given calls (none for empty)
    /// and exits as given.
    private static Launcher simulated(final String calls, final int exit) {
        return (command, out) -> {
            Path raw = Path.of(command.getLast());
            if ("plan".equals(command.get(command.size() - 2))) {
                Files.writeString(raw.resolve(RunnerFiles.PLAN), "{\"estimates\":[],\"configurations\":[]}");
                Files.writeString(raw.resolve(RunnerFiles.RUNNER),
                    "{\"vendor\":\"v\",\"version\":\"25.0.1\",\"feature\":25,\"garbageCollectors\":[]}");
                return RunnerFiles.EXIT_MEASURED;
            }
            if (!calls.isEmpty()) {
                Files.writeString(raw.resolve(RunnerFiles.CALLS), calls);
            }
            Files.writeString(raw.resolve(RunnerFiles.ERROR), "simulated\n");
            return exit;
        };
    }
}
