/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soliscode.performance.MetricKind;
import com.soliscode.performance.plugin.fixture.FixtureSource;
import com.soliscode.performance.plugin.fixture.Fixtures;
import com.soliscode.performance.plugin.fixture.MachineReading;
import com.soliscode.performance.runner.RunnerFiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/// Whole runs of the gate on fixtures and stand-in launchers: the outcome, the result files, the re-measure, the
/// refusals, and the baseline goal on their results.
class GateRunTest {

    private static final Machine MACHINE = TestMachine.quiet();

    private static final Path JAVA = Path.of(System.getProperty("java.home"), "bin", "java");

    private static final List<String> CLASSPATH = Arrays.asList(System.getProperty("surefire.test.class.path",
        System.getProperty("java.class.path")).split(File.pathSeparator));

    private static final Map<String, String> HOST = Map.of("cpu.arch", "arm64", "cpu.logical", "8", "jvm.feature",
        "25");

    private static final String HOST_KEY = new HostKey(HOST).readableName();

    private static final String CASE = "a.B.get[mode=avgt,threads=1]";

    private static final MachineReading QUIET = new MachineReading("before", 0.5, 8, false, false, true);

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

    /// The launches' raw outputs, in order: the first, then each re-measure.
    private final List<String> launches = new ArrayList<>();

    /// The windows each launch of a real run writes to its `load.json`, if any.
    private String windows = "";

    /// A directory the next launch makes read-only, if any.
    private Path lockDuringLaunch;

    @BeforeEach
    void turnOn() throws Exception {
        Files.createFile(basedir.resolve(ModuleRun.MARKER));
        // target/ ignored, as in a real module: committed, the runner's request (whose comment holds the time) would
        // dirty the tree whenever a run crossed a second
        Files.writeString(basedir.resolve(".gitignore"), "target/\n");
        git("init", "-q");
        commit();
    }

    @Test
    @DisplayName("A run within its baseline passes, compared for every metric, and writes its result")
    void passes() throws Exception {
        recordBaseline(100, 1);
        launches.add(jmh(102, 1));

        Outcome outcome = run(Map.of()).orElseThrow();

        assertThat(outcome.line()).isEqualTo("PASSED");
        assertThat(outcome.comparedForEveryMetric()).isTrue();
        assertThat(lines.getLast()).isEqualTo("INFO soliscode-performance: core: PASSED");
        assertThat(lines).anyMatch(line -> line.contains("this run reads the fixtures [host, machine, raw]"));
        JsonNode result = latest();
        assertThat(result.path("run").path("fixtures")).hasSize(3);
        assertThat(result.path("host").path("key").asText()).isEqualTo(HOST_KEY);
        assertThat(result.path("tree").path("clean").asBoolean()).isTrue();
        assertThat(result.path("cases").get(0).path("metrics").get(0).path("baseline").asDouble()).isEqualTo(100);
        assertThat(result.path("outcome").path("comparedWithBaseline").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("With no baseline for the host, the run passes and names the command that records one")
    void noBaseline() throws Exception {
        launches.add(jmh(102, 1));

        assertThat(run(Map.of()).orElseThrow().line()).isEqualTo("PASSED");
        Path gate = basedir.resolve("target/soliscode-performance");
        assertThat(gate.resolve(Files.readString(gate.resolve(Report.LATEST)).strip()).resolve("report.md"))
            .content().contains("baseline -pl core -Dsoliscode.performance.baseline=record`");
        assertThat(lines).anyMatch(line -> line.contains("no baseline for host " + HOST_KEY + ": no regression was "
            + "checked; record one from a passed full run on a clean tree with mvn soliscode-performance:baseline "
            + "-pl core -Dsoliscode.performance.baseline=record"));
    }

    @Test
    @DisplayName("A case that regresses is re-measured, and fails when it regresses again")
    void regressionFails() throws Exception {
        recordBaseline(100, 1);
        launches.add(jmh(130, 1));
        launches.add(jmh(131, 1));

        Outcome outcome = run(Map.of()).orElseThrow();

        assertThat(outcome.line()).isEqualTo("FAILED (regression)");
        assertThat(lines).anyMatch(line -> line.equals("INFO soliscode-performance: core: re-measuring a.B.get, "
            + "which regressed"));
        assertThat(lines).anyMatch(line -> line.startsWith("WARN soliscode-performance: core: failed (regression): "
            + CASE + " score = 131.0 ns, limit 110.0 ns from its baseline src/performance/baselines/" + HOST_KEY));
        assertThat(lines.getLast()).isEqualTo("WARN soliscode-performance: core: FAILED (regression)");
        assertThat(latest().path("cases").get(0).path("remeasured").get(0).path("value").asDouble()).isEqualTo(131);
    }

    @Test
    @DisplayName("A regressed case its re-measure did not measure fails the run")
    void remeasureMissing() throws Exception {
        recordBaseline(100, 1);
        launches.add(jmh(130, 1));
        launches.add("{\"benchmarks\":[],\"scenarios\":[]}");

        assertThatThrownBy(() -> run(Map.of())).isInstanceOf(RunFailureException.class)
            .hasMessageContaining("the re-measure did not measure " + CASE);
        launches.add(jmh(130, 1, "", ",\"secondaryMetrics\":{\"gc.alloc.rate.norm\":{\"score\":0.0,"
            + "\"scoreError\":0.0,\"scoreUnit\":\"B/op\",\"rawData\":[[0,0,0,0,0]]}}"));
        launches.add(jmh(131, 1));
        assertThatThrownBy(() -> run(Map.of())).isInstanceOf(RunFailureException.class)
            .hasMessageContaining("with every metric of its first measurement, each of its kind");
    }

    @Test
    @DisplayName("A run leaves its record in the git common directory, its pending one gone")
    void recordWritten() throws Exception {
        recordBaseline(100, 1);
        launches.add(jmh(102, 1));

        run(Map.of());

        List<RunRecord> records = records(basedir);
        assertThat(records).singleElement().satisfies(record -> {
            assertThat(record.path()).isEqualTo(".");
            assertThat(record.outcome()).isEqualTo("PASSED");
            assertThat(record.comparedForEveryMetric()).isTrue();
            assertThat(record.full()).isTrue();
            assertThat(record.clean()).isTrue();
            assertThat(record.plugin()).isEqualTo("0-test");
            assertThat(record.fixtures()).containsExactly("host", "machine", "raw");
            assertThat(record.matches(new HostKey(HOST))).isTrue();
            assertThat(record.id()).isEqualTo(latest().path("run").path("id").asText());
            // the pending record's start, taken when the run had its key, before the result's
            assertThat(record.start()).isBeforeOrEqualTo(Instant.parse(latest().path("run").path("start").asText()));
        });
        assertThat(lines.get(lines.size() - 2)).startsWith("INFO soliscode-performance: core: run record ");
    }

    @Test
    @DisplayName("A run that fails after it has its key leaves a FAILED record in place of its pending one")
    void failedRecord() throws Exception {
        recordBaseline(100, 1);
        launches.add(jmh(130, 1));
        launches.add("{\"benchmarks\":[],\"scenarios\":[]}");

        assertThatThrownBy(() -> run(Map.of())).isInstanceOf(RunFailureException.class);

        assertThat(records(basedir)).singleElement().satisfies(record -> {
            assertThat(record.outcome()).isEqualTo("FAILED");
            assertThat(record.comparedForEveryMetric()).isFalse();
        });
    }

    @Test
    @DisplayName("A first launch that fails after the plan leaves a FAILED record, from the plan's key")
    void firstLaunchFails() throws Exception {
        assertThatThrownBy(() -> new ModuleRun(module(Map.of(), Map.of()), log,
            TestMachine.planned((command, out) -> RunnerFiles.EXIT_FAILURE), JAVA, List.of(), MACHINE).run())
            .isInstanceOf(RunFailureException.class).hasMessageContaining("the run failed (exit 1)");

        assertThat(records(basedir)).singleElement().satisfies(record -> {
            assertThat(record.outcome()).isEqualTo("FAILED");
            assertThat(record.fixtures()).isEmpty();
        });
    }

    @Test
    @DisplayName("A record that cannot be written fails the run, and its pending record stays and voids")
    void recordUnwritable() throws Exception {
        recordBaseline(100, 1);
        launches.add(jmh(102, 1));
        run(Map.of());
        RunRecord passed = records(basedir).getFirst();
        Path runs = basedir.resolve(".git").resolve(RunRecord.RUNS);
        launches.add(jmh(102, 1));
        // once the pending record is written, before the first launch, the directory refuses the run's own; the run
        // is filtered, so the passed one stays the latest full run and the pending one voids it at step 4
        lockDuringLaunch = runs;

        try {
            assertThatThrownBy(() -> run(Map.of("soliscode.performance.include", "a\\.B")))
                .isInstanceOf(RunFailureException.class)
                .hasMessageContaining("the run record cannot be written into " + runs);
        } finally {
            Files.setPosixFilePermissions(runs, PosixFilePermissions.fromString("rwxr-xr-x"));
        }

        assertThat(records(basedir)).hasSize(2).last().satisfies(record ->
            assertThat(record.outcome()).isEqualTo(RunRecords.NOT_FINISHED));
        assertThat(lines).anyMatch(line -> line.contains("the pending record") && line.contains("stays"));
        // the passed record as a run without fixtures would leave it, so that the check reaches step 4
        new RunRecord(passed.id(), passed.start(), passed.end(), passed.path(), passed.hostKey(), passed.factors(),
            false, List.of(), passed.outcome(), true, passed.plugin(), passed.commit(), true, passed.tree(), List.of())
            .write(runs);
        ReleaseCheck check = new ReleaseCheck(basedir, List.of(candidate(basedir, ".")), Optional.empty(), "0-test",
            module -> new HostKey(HOST), log);
        assertThatThrownBy(check::check).isInstanceOf(GateException.class);
        assertThat(lines).anyMatch(line -> line.contains(": step 4: the run ")
            && line.contains(", after the record " + passed.id() + ", is NOT FINISHED"));
        assertThat(passed.outcome()).isEqualTo("PASSED");
    }

    @Test
    @DisplayName("The release check finds the record a run of a sub-module wrote, from the root")
    void recordFoundFromTheRoot() throws Exception {
        Path core = basedir.resolve("core");
        Files.createDirectories(core);
        Files.createFile(core.resolve(ModuleRun.MARKER));
        Files.writeString(core.resolve("pom.xml"), "<project/>\n");
        Files.writeString(basedir.resolve("pom.xml"), "<project/>\n");
        Files.delete(basedir.resolve(ModuleRun.MARKER));
        commit();
        launches.add(jmh(102, 1));
        Map<String, String> properties = new TreeMap<>(Map.of("soliscode.performance.fixture.host", "h",
            "soliscode.performance.fixture.machine", "m", "soliscode.performance.fixture.raw", "r"));
        FixtureSource source = (directory, named) -> Fixtures.of(Optional.of(HOST), Optional.of(List.of(QUIET)),
            Optional.of((remeasure, raw) -> writeLaunch(raw)));
        new ModuleRun(Module.of("core", core, core.resolve("target"), CLASSPATH, properties, Map.of(), List.of(),
            List.of(), Map.of(), List.of(), false, false, Map.of(), Map.of(), "core", "0-test"), log,
            launcher(), JAVA, List.of(source), MACHINE).run();
        assertThat(records(core)).singleElement().satisfies(record -> assertThat(record.path()).isEqualTo("core"));

        ReleaseCheck check = new ReleaseCheck(basedir, List.of(candidate(basedir, "."), candidate(core, "core")),
            Optional.empty(), "0-test", module -> new HostKey(HOST), log);

        assertThatThrownBy(check::check).isInstanceOf(GateException.class)
            .hasMessage("soliscode-performance: release-check: FAILED (1 of 1 modules)");
        assertThat(lines).anyMatch(line -> line.startsWith("WARN soliscode-performance: release-check: core: step 3: ")
            && line.contains("read the fixtures [host, machine, raw]"));
    }

    @Test
    @DisplayName("Then accept rewrites the baseline from the run that failed on it, printing old and new values")
    void accept() throws Exception {
        recordBaseline(100, 1);
        launches.add(jmh(130, 1));
        launches.add(jmh(131, 1));
        run(Map.of());

        Path file = new BaselineUpdate(basedir, basedir.resolve("target"), "core", log).apply("accept",
            Optional.empty());

        assertThat(Baseline.read(file).orElseThrow().cases().get(CASE).metrics().get("score").value())
            .isEqualTo(131);
        assertThat(lines).contains("INFO soliscode-performance: core: " + CASE + " score: 100.0 -> 131.0 ns");
        assertThatThrownBy(() -> new BaselineUpdate(basedir, basedir.resolve("target"), "core", log)
            .apply("update", Optional.empty())).isInstanceOf(GateException.class)
            .hasMessageContaining("update needs a passed run, and the latest was FAILED [regression]");
    }

    @Test
    @DisplayName("accept refuses a passed run, and a run that failed on another check")
    void acceptRefused() throws Exception {
        recordBaseline(100, 1);
        launches.add(jmh(101, 1));
        run(Map.of());
        BaselineUpdate baseline = new BaselineUpdate(basedir, basedir.resolve("target"), "core", log);
        assertThatThrownBy(() -> baseline.apply("accept", Optional.empty()))
            .hasMessageContaining("accept needs a run that failed on baseline comparisons alone, and the latest was "
                + "PASSED []");
        launches.add(jmh(101, 1, ",\"allocationBound\":1.0", ""));
        run(Map.of());
        assertThatThrownBy(() -> baseline.apply("accept", Optional.empty())).hasMessageContaining("FAILED [bound]");
    }

    @Test
    @DisplayName("record writes a baseline from a passed run, refuses when one exists; update rewrites it")
    void recordAndUpdate() throws Exception {
        launches.add(jmh(102, 1));
        run(Map.of());
        BaselineUpdate baseline = new BaselineUpdate(basedir, basedir.resolve("target"), "core", log);

        Path file = baseline.apply("record", Optional.empty());

        assertThat(file).isEqualTo(Baseline.file(basedir, HOST_KEY));
        assertThat(lines).contains("INFO soliscode-performance: core: " + CASE + " score: none -> 102.0 ns");
        // the stamp of the run's record, by its id, which keeps the record when the file is committed alone
        // (design.md, section 12.8)
        String id = RunRecord.read(RunRecord.place(basedir).orElseThrow().directory()).getLast().id();
        Path stamps = RunRecord.place(basedir, BaselineStamp.STAMPS).orElseThrow().directory();
        String path = "src/performance/baselines/" + HOST_KEY + ".json";
        assertThat(stamps.resolve(id + ".json")).isRegularFile();
        assertThat(BaselineStamp.read(stamps, id).orElseThrow().blobs()).containsExactly(Map.entry(path,
            TestGit.run(basedir, "hash-object", "--path=" + path, "--", file.toString()).strip()));
        assertThatThrownBy(() -> baseline.apply("record", Optional.empty())).hasMessageContaining("record found the "
            + "baseline src/performance/baselines/" + HOST_KEY + ".json for host " + HOST_KEY + ": use update");
        new Baseline(HOST_KEY, HOST, List.of("host", "machine", "raw"), Map.of(CASE, Baseline.Entry.of(List.of(),
            Map.of("score", ComparisonTest.value(MetricKind.TIME, 102, 1), "p99", ComparisonTest.value(MetricKind.TIME,
                9, 1))))).write(basedir);
        commit();
        launches.add(jmh(102, 1));
        run(Map.of());
        assertThat(baseline.apply("update", Optional.empty())).isEqualTo(file);
        assertThat(lines).contains("INFO soliscode-performance: core: " + CASE + " p99: 9.000 -> none, since the run "
            + "no longer has it");
        assertThatThrownBy(() -> baseline.apply("remove", Optional.empty())).hasMessageContaining("remove needs");
        assertThatThrownBy(() -> baseline.apply("remove", Optional.of("../thresholds")))
            .hasMessageContaining("is not a baseline file's name");
        assertThat(baseline.apply("remove", Optional.of(HOST_KEY))).doesNotExist();
        assertThatThrownBy(() -> baseline.apply("remove", Optional.of(HOST_KEY))).hasMessageContaining("no baseline");
        assertThatThrownBy(() -> baseline.apply("update", Optional.empty())).hasMessageContaining("use record");
        assertThatThrownBy(() -> baseline.apply("make", Optional.empty())).hasMessageContaining("is make; it is one");
    }

    @Test
    @DisplayName("No baseline is taken from a filtered run, a run on a dirty tree, or before any run")
    void baselineRefused() throws Exception {
        BaselineUpdate baseline = new BaselineUpdate(basedir, basedir.resolve("target"), "core", log);
        assertThatThrownBy(() -> baseline.apply("record", Optional.empty())).hasMessageContaining("there is no run");
        launches.add(jmh(102, 1));
        run(Map.of("soliscode.performance.include", "get"));
        assertThatThrownBy(() -> baseline.apply("record", Optional.empty())).hasMessageContaining("needs a full run");
        Files.writeString(basedir.resolve("dirt.txt"), "dirt");
        launches.add(jmh(102, 1));
        assertThat(run(Map.of()).orElseThrow().line()).isEqualTo("NOT CHECKED (dirty tree)");
        assertThatThrownBy(() -> baseline.apply("record", Optional.empty())).hasMessageContaining("on a clean tree");
    }

    @Test
    @DisplayName("A noisy machine makes the run not checked, and its allocation bound is still checked")
    void noisyMachine() throws Exception {
        launches.add(jmh(102, 1, ",\"allocationBound\":1.0", ",\"secondaryMetrics\":{\"gc.alloc.rate.norm\":"
            + "{\"score\":24.0,\"scoreError\":0.0,\"scoreUnit\":\"B/op\",\"rawData\":[[24,24,24,24,24]]}}"));

        Outcome outcome = run(Map.of(), new MachineReading("during", 6, 8, false, false, true)).orElseThrow();

        assertThat(outcome.line()).isEqualTo("FAILED (bound)");
        assertThat(outcome.notChecked()).containsExactly("noisy machine");
        assertThat(lines).anyMatch(line -> line.contains("failed (bound): " + CASE + " gc.alloc.rate.norm = 24.00 "
            + "B/op, limit 1.000 B/op from @AllocationBound(bytesPerOp = 1.0)"));
    }

    @Test
    @DisplayName("Each threshold's verdict is logged and in the report, one for another host as not applied")
    void thresholds() throws Exception {
        Files.createDirectories(basedir.resolve("src/performance"));
        Files.writeString(basedir.resolve(Threshold.FILE), "{\"thresholds\":[{\"case\":\"" + CASE + "\","
            + "\"metric\":\"score\",\"limit\":200,\"hostKeys\":[\"" + HOST_KEY + "\"]},{\"case\":\"" + CASE
            + "\",\"metric\":\"score\",\"limit\":1,\"hostKeys\":[\"elsewhere\"]}]}");
        commit();
        launches.add(jmh(102, 1));

        assertThat(run(Map.of()).orElseThrow().line()).isEqualTo("PASSED");
        assertThat(lines).contains("INFO soliscode-performance: core: " + CASE + " score: threshold "
            + "src/performance/thresholds.json: passed", "INFO soliscode-performance: core: " + CASE + " score: "
            + "threshold src/performance/thresholds.json: not applied on this host");
        Path gate = basedir.resolve("target/soliscode-performance");
        assertThat(gate.resolve(Files.readString(gate.resolve(Report.LATEST)).strip()).resolve("report.md"))
            .content().contains("## Thresholds", "| not applied on this host |");
    }

    @Test
    @DisplayName("A baseline found but not compared, on a dirty tree, says so; a re-measure is in the report")
    void foundNotCompared() throws Exception {
        recordBaseline(100, 1);
        launches.add(jmh(130, 1));
        launches.add(jmh(101, 1));
        Outcome passed = run(Map.of()).orElseThrow();
        assertThat(passed.comparedWithBaseline()).isTrue();
        Path gate = basedir.resolve("target/soliscode-performance");
        assertThat(gate.resolve(Files.readString(gate.resolve(Report.LATEST)).strip()).resolve("report.md"))
            .content().contains("| score, re-measured | 101.0 ± 1.000 ns |");

        Files.writeString(basedir.resolve("dirt.txt"), "dirt");
        launches.add(jmh(102, 1));
        Outcome dirty = run(Map.of()).orElseThrow();
        assertThat(dirty.baselineFound()).isTrue();
        assertThat(dirty.comparedWithBaseline()).isFalse();
        assertThat(gate.resolve(Files.readString(gate.resolve(Report.LATEST)).strip()).resolve("report.md"))
            .content().contains("no metric compared with");
    }

    @Test
    @DisplayName("The report names the cases missing from, stale in and changed from the baseline")
    void reportCoverage() throws Exception {
        new Baseline(HOST_KEY, HOST, List.of("host", "machine", "raw"), Map.of(
            CASE, Baseline.Entry.of(List.of("-XX:+UseSerialGC"), Map.of("score", ComparisonTest.value(MetricKind.TIME,
                100, 1))),
            "a.B.gone[]", Baseline.Entry.of(List.of(), Map.of()))).write(basedir);
        commit();
        launches.add(jmh(102, 1));

        Outcome outcome = run(Map.of()).orElseThrow();

        assertThat(outcome.comparedForEveryMetric()).isFalse();
        Path gate = basedir.resolve("target/soliscode-performance");
        assertThat(gate.resolve(Files.readString(gate.resolve(Report.LATEST)).strip()).resolve("report.md"))
            .content().contains("Stale in the baseline:\n- a.B.gone[]", "Changed from the baseline:\n- " + CASE,
                "baseline=update`");
    }

    @Test
    @DisplayName("A baseline whose stored host key is not this run's is refused")
    void otherHostRefused() throws Exception {
        new Baseline(HOST_KEY, Map.of("cpu.arch", "x86-64"), List.of("host"), Map.of()).write(basedir);
        launches.add(jmh(102, 1));

        assertThatThrownBy(() -> run(Map.of())).isInstanceOf(GateException.class)
            .hasMessageContaining("which are not this run's " + HOST_KEY);
    }

    @Test
    @DisplayName("A working copy changed while the run measured it fails the run")
    void treeChanged() throws Exception {
        FixtureSource source = (directory, named) -> Fixtures.of(Optional.of(HOST), Optional.of(List.of(QUIET)),
            Optional.of((remeasure, raw) -> {
                writeLaunch(raw);
                Files.writeString(basedir.resolve("edited.txt"), "an edit while it ran");
            }));
        launches.add(jmh(102, 1));
        Map<String, String> properties = Map.of("soliscode.performance.fixture.raw", "r",
            "soliscode.performance.fixture.host", "h", "soliscode.performance.fixture.machine", "m");

        assertThatThrownBy(() -> new ModuleRun(module(properties, Map.of()), log, launcher(),
            JAVA, List.of(source), MACHINE)
            .run()).isInstanceOf(RunFailureException.class)
            .hasMessageContaining("the working copy changed while the run measured it");
    }

    @Test
    @DisplayName("Overrides make the run not checked")
    void overrides() throws Exception {
        launches.add(jmh(102, 1));

        assertThat(run(Map.of("soliscode.performance.forks", "1")).orElseThrow().line())
            .isEqualTo("NOT CHECKED (overrides)");
    }

    @Test
    @DisplayName("A real run whose windows are measured and quiet is judged; a noisy or unmeasured one is not")
    void realWindows() throws Exception {
        long now = System.currentTimeMillis();
        windows = window(now - 1000, now, 0.1, true);
        launches.add(jmh(102, 1));
        assertThat(real(MACHINE, Optional.empty()).line()).isEqualTo("PASSED");
        JsonNode machine = latest().path("machine");
        assertThat(machine.path("windows")).singleElement().satisfies(window -> assertThat(window.path("launch")
            .asText()).isEqualTo("raw"));
        assertThat(machine.path("readings")).extracting(reading -> reading.path("when").asText())
            .containsExactly("before", "after");
        assertThat(machine.path("wait").path("quiet").asBoolean()).isTrue();
        assertThat(latest().path("host").path("factors").path("cpu.set").asText()).isEqualTo("none");
        assertThat(latest().path("host").path("recorded").path("container").asText()).isEqualTo("none");

        windows = window(now - 1000, now, TestMachine.CORES, true);
        launches.add(jmh(102, 1));
        assertThat(real(MACHINE, Optional.empty()).line()).isEqualTo("NOT CHECKED (noisy machine)");

        windows = window(now - 1000, now, 0, false);
        launches.add(jmh(102, 1));
        assertThat(real(MACHINE, Optional.empty()).line()).isEqualTo("NOT CHECKED (load not measured)");

        windows = "";
        launches.add(jmh(102, 1));
        assertThat(real(MACHINE, Optional.empty()).line()).isEqualTo("NOT CHECKED (load not measured)");
    }

    @Test
    @DisplayName("A machine on battery, one that slept, and power that cannot be read make a real run not checked")
    void realMachine() throws Exception {
        long now = System.currentTimeMillis();
        windows = window(now - 1000, now, 0.1, true);
        launches.add(jmh(102, 1));
        assertThat(real(TestMachine.machine(0, "'Battery Power'"), Optional.empty()).line())
            .isEqualTo("NOT CHECKED (noisy machine)");
        assertThat(lines).anyMatch(line -> line.contains("the machine stayed noisy for 30 minutes (load 0.000 of "));

        launches.add(jmh(102, 1));
        assertThat(real(TestMachine.machine(0, "nothing it knows"), Optional.empty()).line())
            .isEqualTo("NOT CHECKED (power not read: power source)");

        launches.add(jmh(102, 1));
        long[] wall = {0};
        Machine sleeping = new Machine(MACHINE.host(), () -> 0.0, new Machine.Clocks() {
            @Override
            public long wallMillis() {
                wall[0] += 10_000;
                return now + wall[0];
            }

            @Override
            public long nanoTime() {
                return 0;
            }
        }, Machine.Awake.NONE, Machine.WaitClock.simulated());
        windows = window(0, Long.MAX_VALUE, 0.1, true);
        assertThat(real(sleeping, Optional.empty()).line()).isEqualTo("NOT CHECKED (machine slept)");
    }

    @Test
    @DisplayName("The plan's estimate over 20 minutes warns, naming the longest; the run goes on")
    void estimate() throws Exception {
        long now = System.currentTimeMillis();
        windows = window(now - 1000, now, 0.1, true);
        launches.add(jmh(102, 1));
        Launcher planned = (command, out) -> {
            if ("plan".equals(command.get(command.size() - 2))) {
                Files.writeString(Path.of(command.getLast()).resolve(RunnerFiles.PLAN), "{\"estimates\":["
                    + "{\"name\":\"a.B.get\",\"cases\":4,\"seconds\":1500},"
                    + "{\"name\":\"s\",\"cases\":1,\"seconds\":3}]}");
                Files.writeString(Path.of(command.getLast()).resolve(RunnerFiles.RUNNER), "{\"vendor\":\"v\"}");
                return RunnerFiles.EXIT_MEASURED;
            }
            writeLaunch(Path.of(command.getLast()));
            return RunnerFiles.EXIT_MEASURED;
        };

        Outcome outcome = new ModuleRun(module(Map.of(), Map.of()), log, planned, JAVA, List.of(), MACHINE).run()
            .orElseThrow();

        assertThat(outcome.line()).isEqualTo("PASSED");
        assertThat(lines).anyMatch(line -> line.equals("WARN soliscode-performance: core: the run is estimated at "
            + "25.05 min, over the 20.00 min a module should take, the quiet wait apart; it goes on, and its outcome "
            + "is unchanged. The longest: a.B.get (4 cases, 25.00 min), s (1 cases, 0.05000 min). Fewer forks, "
            + "iterations "
            + "or points shorten it"));
    }

    @Test
    @DisplayName("A cpuSet the taskset probe narrows is refused before anything is launched")
    void cpuSetNarrowed() {
        HostSource linux = new TestMachine.Stub("linux", Map.of("taskset -c 2-5 grep Cpus_allowed_list "
            + "/proc/self/status", "Cpus_allowed_list:\t2-3\n"), Map.of());
        Machine machine = new Machine(linux, () -> 0.0, Machine.Clocks.REAL, Machine.Awake.NONE,
            Machine.WaitClock.simulated());
        Module base = module(Map.of(), Map.of());
        Module pinned = new Module(base.name(), base.basedir(), base.buildDirectory(), base.testClasspath(),
            base.commandLine(), base.jvm(), base.staleModules(), base.jvmOptions(), base.defaults(), base.outputs(),
            false, false, base.tolerances(), base.hostFactors(), base.path(), base.plugin(), Optional.of("2-5"));

        assertThatThrownBy(() -> new ModuleRun(pinned, log, (command, out) -> {
            throw new AssertionError("launched");
        }, JAVA, List.of(), machine).run()).isInstanceOf(GateException.class)
            .hasMessageContaining("the cpuSet 2-5 cannot be applied whole: a process pinned to it may run on 2-3 "
                + "alone");
    }

    private Outcome real(final Machine machine, final Optional<String> cpuSet) throws Exception {
        Module base = module(Map.of(), Map.of());
        Module module = new Module(base.name(), base.basedir(), base.buildDirectory(), base.testClasspath(),
            base.commandLine(), base.jvm(), base.staleModules(), base.jvmOptions(), base.defaults(), base.outputs(),
            false, false, base.tolerances(), base.hostFactors(), base.path(), base.plugin(), cpuSet);
        return new ModuleRun(module, log, launcher(), JAVA, List.of(), machine).run().orElseThrow();
    }

    private static String window(final long start, final long end, final double foreign, final boolean measured) {
        return String.format(Locale.ROOT, "{\"startMillis\":%d,\"endMillis\":%d,\"seconds\":1.0,"
            + "\"foreignCores\":%s,\"measured\":%s,\"cause\":null}", start, end, measured ? foreign : "null",
            measured);
    }

    @Test
    @DisplayName("A fixture property without the fixtures jar is refused")
    void fixturesNeedTheJar() {
        Module module = module(Map.of("soliscode.performance.fixture.raw", "raw"), Map.of());

        assertThatThrownBy(() -> new ModuleRun(module, log, launcher(), JAVA, List.of(), MACHINE).run())
            .isInstanceOf(GateException.class)
            .hasMessageContaining("the fixture properties [soliscode.performance.fixture.raw] need the fixtures jar");
    }

    @Test
    @DisplayName("A real run refuses a baseline recorded from fixtures")
    void fixtureBaselineRefused() throws Exception {
        HostKey real = HostKey.real(MACHINE.host(), new HostKey.RunnerJvm("v", "25.0.1", "25", List.of()),
            List.of(), Map.of(), CpuSet.UNPINNED);
        new Baseline(real.readableName(), real.factors(), List.of("raw"), Map.of()).write(basedir);
        launches.add(jmh(102, 1));

        assertThatThrownBy(() -> new ModuleRun(module(Map.of(), Map.of()), log, launcher(),
            JAVA, List.of(), MACHINE).run())
            .isInstanceOf(GateException.class)
            .hasMessageContaining("configuration error: the baseline src/performance/baselines/" + real.readableName()
                + ".json was recorded from fixtures [raw], and this run used none");
        // its pending record, written from the plan's key before the launch, is deleted: a configuration error
        // records nothing (design.md, section 12.5)
        assertThat(records(basedir)).isEmpty();
        assertThat(basedir.resolve(".git").resolve(RunRecord.RUNS)).isDirectory();
    }

    @Test
    @DisplayName("A module tolerance past its ceiling is refused before anything is measured")
    void toleranceRefused() {
        Module module = module(Map.of(), Map.of("time", "0.30"));

        assertThatThrownBy(() -> new ModuleRun(module, log, TestMachine.planned((command, out) -> {
            throw new AssertionError("started");
        }), JAVA, List.of(), MACHINE).run()).isInstanceOf(GateException.class)
            .hasMessage("soliscode-performance: core: configuration error: the module's <tolerances> sets the time "
                + "tolerance to 0.3, but the gate's ceiling for it is 0.25 and it cannot be below 0: the ceilings are "
                + "in the plugin's code, and no setting raises one");
    }

    private Optional<Outcome> run(final Map<String, String> commandLine, final MachineReading... machine)
        throws Exception {
        Map<String, String> properties = new TreeMap<>(commandLine);
        properties.put("soliscode.performance.fixture.host", "h");
        properties.put("soliscode.performance.fixture.machine", "m");
        properties.put("soliscode.performance.fixture.raw", "r");
        List<MachineReading> readings = machine.length == 0 ? List.of(QUIET) : List.of(machine);
        FixtureSource source = (directory, named) -> Fixtures.of(Optional.of(HOST), Optional.of(readings),
            Optional.of((remeasure, raw) -> writeLaunch(raw)));
        return new ModuleRun(module(properties, Map.of()), log, TestMachine.planned((command, out) -> {
            throw new AssertionError("the raw fixture stands for the runner");
        }), JAVA, List.of(source), MACHINE).run();
    }

    /// A launcher that writes the next launch's raw output, for a run without the raw fixture.
    private Launcher launcher() {
        return TestMachine.planned((command, out) -> {
            writeLaunch(Path.of(command.getLast()));
            return RunnerFiles.EXIT_MEASURED;
        });
    }

    private void writeLaunch(final Path raw) throws IOException {
        if (lockDuringLaunch != null) {
            Files.setPosixFilePermissions(lockDuringLaunch,
                PosixFilePermissions.fromString("r-xr-xr-x"));
            lockDuringLaunch = null;
        }
        if (!windows.isEmpty()) {
            Files.writeString(raw.resolve(RunnerFiles.LOAD), "{\"windows\":[" + windows + "]}");
        }
        String launch = launches.removeFirst();
        if (launch.startsWith("{")) {
            Files.writeString(raw.resolve(RunnerFiles.DECLARATIONS), launch);
            return;
        }
        String[] parts = launch.split("\n", 2);
        Files.writeString(raw.resolve(RunnerFiles.DECLARATIONS), "{\"runner\":{\"vendor\":\"v\",\"feature\":25},"
            + "\"benchmarks\":[{\"name\":\"a.B.get\",\"result\":\"jmh-0.json\"" + parts[0] + "}],\"scenarios\":[]}");
        Files.writeString(raw.resolve("jmh-0.json"), parts[1]);
    }

    private static String jmh(final double score, final double error) {
        return jmh(score, error, "", "");
    }

    private static String jmh(final double score, final double error, final String declared, final String extra) {
        return declared + "\n" + String.format(Locale.ROOT, "[{\"benchmark\":\"a.B.get\",\"mode\":\"avgt\","
            + "\"threads\":1,"
            + "\"jmhVersion\":\"1.37\",\"jvmArgs\":[],\"primaryMetric\":{\"score\":%s,\"scoreError\":%s,"
            + "\"scoreUnit\":\"ns/op\",\"rawData\":[[1,1,1,1,1]]}%s}]", score, error, extra);
    }

    private void recordBaseline(final double value, final double error) throws Exception {
        new Baseline(HOST_KEY, HOST, List.of("host", "machine", "raw"), Map.of(CASE, Baseline.Entry.of(List.of(),
            Map.of("score", ComparisonTest.value(MetricKind.TIME, value, error))))).write(basedir);
        commit();
    }

    private JsonNode latest() throws IOException {
        Path gate = basedir.resolve("target/soliscode-performance");
        return JSON.readTree(gate.resolve(Files.readString(gate.resolve(Report.LATEST)).strip())
            .resolve(Report.RESULT).toFile());
    }

    private Module module(final Map<String, String> commandLine, final Map<String, String> tolerances) {
        return Module.of("core", basedir, basedir.resolve("target"), CLASSPATH, commandLine, Map.of(), List.of(),
            List.of(), Map.of(), List.of(), false, false, tolerances, Map.of(), "core", "0-test");
    }

    private static List<RunRecord> records(final Path module) throws GateException {
        return RunRecord.read(RunRecord.place(module).orElseThrow().directory());
    }

    private static ReleaseCheck.Candidate candidate(final Path module, final String path) {
        return new ReleaseCheck.Candidate(module.getFileName().toString(), path, module, module.resolve("target"),
            List.of(), Map.of(), Optional.empty());
    }

    private void commit() throws Exception {
        git("add", "-A");
        git("commit", "-q", "--allow-empty", "-m", "c");
    }

    private void git(final String... arguments) throws Exception {
        List<String> command = new ArrayList<>(List.of("git", "-C", basedir.toString(), "-c", "user.name=t", "-c",
            "user.email=t@t", "-c", "commit.gpgsign=false", "-c", "core.hooksPath=/dev/null"));
        command.addAll(List.of(arguments));
        ProcessBuilder builder = new ProcessBuilder(command).inheritIO();
        Git.isolate(builder.environment());
        assertThat(builder.start().waitFor()).isZero();
    }
}
