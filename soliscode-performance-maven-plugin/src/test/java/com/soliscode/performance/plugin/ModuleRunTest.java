/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soliscode.performance.runner.RunRequest;
import com.soliscode.performance.runner.RunnerFiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ModuleRunTest {

    private static final Machine MACHINE = TestMachine.quiet();

    private static final Path JAVA = Path.of(System.getProperty("java.home"), "bin", "java");

    /// The tests' real class path: Surefire's java.class.path is a jar of its own whose manifest names it.
    private static final List<String> CLASSPATH = Arrays.asList(System.getProperty("surefire.test.class.path",
        System.getProperty("java.class.path")).split(File.pathSeparator));

    /// The plugin's own test classes, which stand for a module's: the benchmark the tests run is there.
    private static final String OUTPUT = Path.of(System.getProperty("user.dir"), "target", "test-classes").toString();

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
    @DisplayName("The runner runs the module's benchmark in a fork of its own, and the plugin reads what it measured")
    void runsTheRunner() throws Exception {
        Module module = module(Map.of("soliscode.performance.include", "SpinBenchmark"), List.of(), List.of(),
            Map.of("forks", "1", "warmupIterations", "0", "measurementIterations", "5", "time", "10ms"));

        Outcome outcome = new ModuleRun(module, log, Launcher.process(), JAVA, List.of(), MACHINE).run().orElseThrow();

        assertThat(outcome.value()).isEqualTo(Outcome.NOT_CHECKED);
        // the runner's sampler measured the load on this machine, so only the tree, outside git, is a cause
        assertThat(outcome.causes()).contains("dirty tree (not a git working copy)")
            .doesNotContain("load not measured");
        Path gate = basedir.resolve("target/soliscode-performance");
        String id = Files.readString(gate.resolve(Report.LATEST)).strip();
        assertThat(gate.resolve(id).resolve(Report.RESULT)).exists();
        assertThat(gate.resolve(id).resolve("report.md")).content().startsWith("# soliscode-performance: core");
        assertThat(gate.resolve(id).resolve("result.csv")).content()
            .startsWith("case,metric,kind,unit,value,error,baseline,limit,verdict\n");
        List<MeasuredCase> cases = RawOutput.read(gate.resolve("raw")).cases();
        assertThat(cases).singleElement().satisfies(measured -> {
            assertThat(measured.id()).isEqualTo("com.soliscode.performance.plugin.SpinBenchmark.spin"
                + "[mode=avgt,threads=1,tokens=10]");
            assertThat(measured.metrics()).extracting(MeasuredMetric::name)
                .containsExactly("score", RawOutput.ALLOCATION);
            assertThat(measured.metrics().getFirst().samples()).isEqualTo(5);
            assertThat(measured.metrics().getFirst().unit()).isEqualTo("ns");
            assertThat(measured.metrics().getFirst().sourceUnit()).isEqualTo("ns/op");
        });
        assertThat(lines).anyMatch(line -> line.startsWith("INFO soliscode-performance: core: measured 1 cases"));
        // outside git, no run record (design.md, section 12.5)
        assertThat(lines).contains("INFO soliscode-performance: core: no run record: core is not in a git working "
            + "copy");
        assertThat(lines).anyMatch(line -> line.contains("[mode=avgt,threads=1,tokens=10] score = "));
        assertThat(lines).noneMatch(line -> line.contains("JaCoCo's agent"));
        assertThat(cases.getFirst().gc()).isNotEqualTo(HostKey.UNKNOWN);
        JsonNode machine = new ObjectMapper().readTree(gate.resolve(id).resolve(Report.RESULT).toFile())
            .path("machine");
        assertThat(machine.path("windows")).isNotEmpty().allSatisfy(window -> assertThat(window.path("measured")
            .asBoolean()).isTrue());
        assertThat(machine.path("readings").get(0).path("when").asText()).isEqualTo("before");
        assertThat(machine.path("power")).hasSizeGreaterThanOrEqualTo(3);
    }

    @Test
    @DisplayName("The runner is started with the module's options, its test class path and the raw directory")
    void startsTheRunner() throws Exception {
        List<List<String>> commands = new ArrayList<>();
        Module module = module(Map.of("soliscode.performance.forks", "1"), List.of(), List.of("-Xmx256m"),
            Map.of("forks", "2"));

        Optional<Outcome> outcome = new ModuleRun(module, log, TestMachine.planned((command, out) -> {
            commands.add(command);
            Path raw = Path.of(command.getLast());
            assertThat(RunRequest.load(raw.resolve(RunnerFiles.REQUEST)))
                .isEqualTo(new RunRequest(String.join(File.pathSeparator, CLASSPATH),
                    Optional.empty(), Map.of("forks", "2"), Map.of("forks", "1"), List.of("-Xmx256m"),
                    List.of(OUTPUT)));
            Files.writeString(raw.resolve(RunnerFiles.DECLARATIONS), "{\"benchmarks\":[],\"scenarios\":[]}");
            return RunnerFiles.EXIT_MEASURED;
        }), JAVA, List.of(), MACHINE).run();

        assertThat(outcome).isPresent();
        assertThat(commands).singleElement().satisfies(command -> {
            assertThat(command.subList(0, 4)).containsExactly(JAVA.toString(), "-Xmx256m", ModuleRun.NATIVE_ACCESS,
                "-cp");
            assertThat(command.get(5)).isEqualTo("com.soliscode.performance.runner.Main");
            assertThat(command.get(6)).endsWith("soliscode-performance/raw");
        });
    }

    @Test
    @DisplayName("The raw directory is emptied before each run")
    void rawCleared() throws Exception {
        Path stale = basedir.resolve("target/soliscode-performance/raw/old/jmh-9.json");
        Files.createDirectories(stale.getParent());
        Files.writeString(stale, "old");

        new ModuleRun(module(Map.of(), List.of(), List.of(), Map.of()), log, measuredNothing(),
            JAVA, List.of(), MACHINE).run();

        assertThat(stale).doesNotExist();
    }

    @Test
    @DisplayName("A module without .performance is skipped, saying so, and nothing is started")
    void skipsWithoutMarker() throws Exception {
        Files.delete(basedir.resolve(ModuleRun.MARKER));

        Optional<Outcome> outcome = new ModuleRun(module(Map.of(), List.of(), List.of(), Map.of()), log,
            TestMachine.planned((command, out) -> {
                throw new AssertionError("started");
            }), JAVA, List.of(), MACHINE).run();

        assertThat(outcome).isEmpty();
        assertThat(lines).containsExactly("INFO soliscode-performance: core: no .performance file, so the gate does "
            + "not run on this module");
    }

    @Test
    @DisplayName("An unknown soliscode.performance property fails the run, even in a module without .performance")
    void unknownPropertyRefused() throws IOException {
        Files.delete(basedir.resolve(ModuleRun.MARKER));
        Module module = module(Map.of("soliscode.performance.skip", "true"), List.of(), List.of(), Map.of());

        assertThatThrownBy(() -> new ModuleRun(module, log, measuredNothing(), JAVA, List.of(), MACHINE).run())
            .isInstanceOf(GateException.class)
            .hasMessageStartingWith("soliscode-performance: core: configuration error: "
                + "soliscode-performance:run has no property soliscode.performance.skip: the gate has no switch");
    }

    @Test
    @DisplayName("A skipped compile, which leaves an earlier build's classes, is refused")
    void testSkipRefused() {
        Module module = Module.of("core", basedir, basedir.resolve("target"), CLASSPATH, Map.of(), Map.of(),
            List.of(), List.of(), Map.of(), List.of(OUTPUT), true, false, Map.of(), Map.of(), "core", "0-test");

        assertThatThrownBy(() -> new ModuleRun(module, log, measuredNothing(), JAVA, List.of(), MACHINE).run())
            .isInstanceOf(GateException.class)
            .hasMessageContaining("a compile is skipped (maven.test.skip, maven.main.skip");
    }

    @Test
    @DisplayName("Classes older than the module's sources, a compile skipped, are refused")
    void ownStaleClassesRefused() {
        Module module = Module.of("core", basedir, basedir.resolve("target"), CLASSPATH, Map.of(), Map.of(),
            List.of(), List.of(), Map.of(), List.of(OUTPUT), false, true, Map.of(), Map.of(), "core", "0-test");

        assertThatThrownBy(() -> new ModuleRun(module, log, measuredNothing(), JAVA, List.of(), MACHINE).run())
            .isInstanceOf(GateException.class)
            .hasMessageContaining("the module's classes are older than its sources");
    }

    @Test
    @DisplayName("A stale module is named, with the way to run without it")
    void staleModuleNamed() throws Exception {
        Module module = module(Map.of(), List.of("com.soliscode.it:lib"), List.of(), Map.of());

        Outcome outcome = new ModuleRun(module, log, measuredNothing(), JAVA, List.of(), MACHINE).run().orElseThrow();

        assertThat(lines).contains("WARN soliscode-performance: core: stale module com.soliscode.it:lib: its classes "
            + "are not this build's, so what is measured is not the commit's code: run with -am");
        assertThat(outcome.causes()).contains("stale module com.soliscode.it:lib: run with -am");
    }

    @Test
    @DisplayName("A test class path without the API jar is refused")
    void apiRequired() {
        Module module = Module.of("core", basedir, basedir.resolve("target"), List.of("a.jar"), Map.of(), Map.of(),
            List.of(), List.of(), Map.of(), List.of(), false, false, Map.of(), Map.of(), "core", "0-test");

        assertThatThrownBy(() -> new ModuleRun(module, log, measuredNothing(), JAVA, List.of(), MACHINE).run())
            .isInstanceOf(GateException.class)
            .hasMessageContaining("the module's test class path has no soliscode-performance-api");
    }

    @Test
    @DisplayName("The API is its jar, or its classes in this repository's build; a look-alike name is not")
    void apiElements() {
        assertThat(ModuleRun.isApi("/r/soliscode-performance-api-0.1.11.jar")).isTrue();
        assertThat(ModuleRun.isApi("/w/soliscode-performance-api/target/classes")).isTrue();
        assertThat(ModuleRun.isApi("/w/soliscode-performance-api-examples/target/classes")).isFalse();
        assertThat(ModuleRun.isApi("/")).isFalse();
    }

    @Test
    @DisplayName("The runner's configuration error fails the run as the gate's, with the runner's message")
    void configurationErrorRefused() {
        assertThatThrownBy(() -> new ModuleRun(module(Map.of(), List.of(), List.of(), Map.of()), log,
            exits(RunnerFiles.EXIT_CONFIGURATION, "forks 0"), JAVA, List.of(), MACHINE).run())
            .isInstanceOf(GateException.class)
            .hasMessage("soliscode-performance: core: configuration error: forks 0");
    }

    @Test
    @DisplayName("A runner that fails fails the run, naming its log")
    void runnerFailure() {
        assertThatThrownBy(() -> new ModuleRun(module(Map.of(), List.of(), List.of(), Map.of()), log,
            exits(RunnerFiles.EXIT_FAILURE, "a benchmark failed"), JAVA, List.of(), MACHINE).run())
            .isInstanceOf(RunFailureException.class)
            .hasMessageContaining("the run failed (exit 1): a benchmark failed; the runner's output is in");
        assertThatThrownBy(() -> new ModuleRun(module(Map.of(), List.of(), List.of(), Map.of()), log,
            (command, out) -> 137, JAVA, List.of(), MACHINE).run())
            .hasMessageContaining("the run failed (exit 137): the runner wrote no error");
    }

    @Test
    @DisplayName("A runner that cannot start, or a run interrupted, fails the run")
    void launchFailure() {
        assertThatThrownBy(() -> new ModuleRun(module(Map.of(), List.of(), List.of(), Map.of()), log,
            TestMachine.planned((command, out) -> {
                throw new IOException("no java");
            }), JAVA, List.of(), MACHINE).run())
            .isInstanceOf(RunFailureException.class).hasMessageContaining("the runner could not be started");
        assertThatThrownBy(() -> new ModuleRun(module(Map.of(), List.of(), List.of(), Map.of()), log,
            TestMachine.planned((command, out) -> {
                throw new InterruptedException();
            }), JAVA, List.of(), MACHINE).run())
            .isInstanceOf(RunFailureException.class).hasMessageContaining("the run was interrupted");
        assertThat(Thread.interrupted()).isTrue();
    }

    private Module module(final Map<String, String> commandLine, final List<String> stale,
                          final List<String> jvmOptions, final Map<String, String> defaults) {
        return module(commandLine, stale, jvmOptions, defaults, Map.of());
    }

    private Module module(final Map<String, String> commandLine, final List<String> stale,
                          final List<String> jvmOptions, final Map<String, String> defaults,
                          final Map<String, String> tolerances) {
        return Module.of("core", basedir, basedir.resolve("target"), CLASSPATH, commandLine, Map.of(), stale,
            jvmOptions, defaults, List.of(OUTPUT), false, false, tolerances, Map.of(), "core", "0-test");
    }

    private static Launcher measuredNothing() {
        return TestMachine.planned((command, out) -> {
            Files.writeString(Path.of(command.getLast()).resolve(RunnerFiles.DECLARATIONS),
                "{\"benchmarks\":[],\"scenarios\":[]}");
            return RunnerFiles.EXIT_MEASURED;
        });
    }

    private static Launcher exits(final int exit, final String error) {
        return (command, out) -> {
            Files.writeString(Path.of(command.getLast()).resolve(RunnerFiles.ERROR), error + "\n");
            return exit;
        };
    }
}
