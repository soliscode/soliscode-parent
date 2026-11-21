/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/// The release check's steps, on records written into temporary git repositories (design.md, sections 9.2 and 12.5).
class ReleaseCheckTest {

    private static final HostKey KEY = new HostKey(Map.of("cpu.arch", "arm64", "jvm.feature", "25"));

    private static final String VERSION = "0-test";

    private static final Instant T0 = Instant.parse("2026-11-19T10:00:00Z");

    @TempDir
    private Path root;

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

    private Path core;

    @BeforeEach
    void repository() throws Exception {
        core = root.resolve("core");
        Files.createDirectories(core.resolve("src/main"));
        Files.writeString(root.resolve("pom.xml"), "<project/>\n");
        Files.writeString(core.resolve("pom.xml"), "<project/>\n");
        Files.createFile(core.resolve(ModuleRun.MARKER));
        Files.writeString(core.resolve("src/main/A.java"), "a\n");
        Files.writeString(root.resolve(".gitignore"), "target/\n");
        Files.writeString(root.resolve("README"), "r\n");
        TestGit.init(root);
        TestGit.commit(root);
    }

    @Test
    @DisplayName("A passed full record on HEAD holds, and the check names it")
    void passes() throws Exception {
        write(record("a", T0, Outcome.PASSED));

        check();

        assertThat(lines).contains("INFO soliscode-performance: release-check: core: record a (" + T0 + ", commit "
            + head().substring(0, 12) + ")", "INFO soliscode-performance: release-check: PASSED (1 modules)");
    }

    @Test
    @DisplayName("With no record, or only another key's, or a filtered or overridden one, step 2 fails")
    void noRecord() throws Exception {
        assertThat(failure()).isEqualTo("core: step 2: no full run on this host's key " + KEY.readableName()
            + "; make a record with: mvn soliscode-performance:run -pl core -am");
        write(new RunRecord("other", T0, T0, "core", "other-key", KEY.factors(), false, List.of(), Outcome.PASSED,
            true, VERSION, head(), true, Optional.empty(), List.of()));
        write(new RunRecord("factors", T0, T0, "core", KEY.readableName(), Map.of("cpu.arch", "x86-64"), false,
            List.of(), Outcome.PASSED, true, VERSION, head(), true, Optional.empty(), List.of()));
        write(new RunRecord("filtered", T0, T0, "core", KEY.readableName(), KEY.factors(), true, List.of(),
            Outcome.PASSED, true, VERSION, head(), true, Optional.empty(), List.of()));
        write(new RunRecord("overridden", T0, T0, "core", KEY.readableName(), KEY.factors(), false,
            List.of("forks"), Outcome.PASSED, true, VERSION, head(), true, Optional.empty(), List.of()));
        // a run of another POM in the same directory is another build
        write(new RunRecord("other-pom", T0, T0, "core", KEY.readableName(), KEY.factors(), false, List.of(),
            Outcome.PASSED, true, VERSION, head(), true, Optional.empty(), List.of(), "build.xml"));
        assertThat(failure()).startsWith("core: step 2: no full run on this host's key ");
    }

    @Test
    @DisplayName("The latest full run is the record: by start, then by id, a later not-checked one taking its place")
    void latest() throws Exception {
        write(record("a", T0, Outcome.PASSED));
        write(record("c", T0.plusSeconds(60), Outcome.PASSED));
        write(record("b", T0.plusSeconds(60), Outcome.PASSED));
        check();
        assertThat(lines).anyMatch(line -> line.contains("core: record c ("));
        write(new RunRecord("d", T0.plusSeconds(120), T0.plusSeconds(120), "core", KEY.readableName(),
            KEY.factors(), false, List.of(), Outcome.NOT_CHECKED, false, VERSION, head(), true, Optional.empty(),
            List.of()));
        assertThat(failure()).startsWith("core: step 3: the latest full run, d, is NOT CHECKED, not PASSED; was not "
            + "compared with a baseline for every case and metric");
    }

    @Test
    @DisplayName("Step 3 refuses a record not compared for every metric, on a dirty tree, of another version, or "
        + "from fixtures")
    void state() throws Exception {
        write(new RunRecord("a", T0, T0, "core", KEY.readableName(), KEY.factors(), false, List.of(), Outcome.PASSED,
            false, "0.0.0-other", head(), false, Optional.empty(), List.of("raw")));

        assertThat(failure()).isEqualTo("core: step 3: the latest full run, a, was not compared with a baseline for "
            + "every case and metric; ran on a dirty tree; was made by the plugin 0.0.0-other, not this one's 0-test: "
            + "after a new parent, each module is run again; read the fixtures [raw]; make a record with: mvn "
            + "soliscode-performance:run -pl core -am");
    }

    @Test
    @DisplayName("A later failed or unfinished run of this key, filtered or not, voids the record; another key's not")
    void voided() throws Exception {
        write(record("a", T0, Outcome.PASSED));
        write(new RunRecord("b", T0.plusSeconds(60), T0.plusSeconds(60), "core", "other-key", KEY.factors(), true,
            List.of(), Outcome.FAILED, false, VERSION, head(), true, Optional.empty(), List.of()));
        check();
        write(new RunRecord("c", T0.plusSeconds(60), T0.plusSeconds(60), "core", KEY.readableName(), KEY.factors(),
            true, List.of(), Outcome.FAILED, false, VERSION, head(), true, Optional.empty(), List.of(), "build.xml"));
        // a failure of another POM's build of the same module voids it too: they share its sources
        assertThat(failure()).startsWith("core: step 4: the run c, after the record a, is FAILED");
        Files.delete(runs().resolve("c.json"));
        write(new RunRecord("d", T0.plusSeconds(60), T0.plusSeconds(60), "core", KEY.readableName(), KEY.factors(),
            true, List.of(), RunRecords.NOT_FINISHED, false, VERSION, head(), true, Optional.empty(), List.of()));
        assertThat(failure()).startsWith("core: step 4: the run d, after the record a, is NOT FINISHED");
    }

    @Test
    @DisplayName("Step 5 passes a commit since which a README, test source, POM, .mvn/ or .performance file changed, "
        + "and fails one since which a main source changed, the module's or another's (D-23)")
    void tree() throws Exception {
        String first = head();
        write(record("a", T0, Outcome.PASSED, first));
        for (final String path : List.of("README", "core/src/test/java/ABench.java", "pom.xml", "core/pom.xml",
            "core/.mvn/maven.config", ".mvn/jvm.config", "core/.performance", "core/src/performance/thresholds.json",
            "other/src/performance/baselines/k.json")) {
            Files.createDirectories(root.resolve(path).getParent());
            Files.writeString(root.resolve(path), "changed " + path + "\n");
            TestGit.commit(root);
        }
        lines.clear();
        check();
        assertThat(lines).contains("INFO soliscode-performance: release-check: PASSED (1 modules)");
        for (final String path : List.of("core/src/main/A.java", "other/src/main/java/B.java",
            "core/src/main/resources/r.txt")) {
            Files.createDirectories(root.resolve(path).getParent());
            Files.writeString(root.resolve(path), "changed " + path + "\n");
            TestGit.commit(root);
            assertThat(failure()).isEqualTo("core: step 5: since the record's commit " + first.substring(0, 12)
                + ", " + path + " changed, so it is not the release's code; make a record with: mvn "
                + "soliscode-performance:run -pl core -am");
            TestGit.run(root, "reset", "-q", "--hard", "HEAD~1");
        }
    }

    @Test
    @DisplayName("Step 5 passes a change to a module's own POM whatever its name, as a build with -f has it (D-23)")
    void otherPom() throws Exception {
        Files.writeString(core.resolve("build.xml"), "<project/>\n");
        TestGit.commit(root);
        String first = head();
        write(new RunRecord("a", T0, T0, "core", KEY.readableName(), KEY.factors(), false, List.of(), Outcome.PASSED,
            true, VERSION, first, true, Optional.empty(), List.of(), "build.xml"));
        Files.writeString(core.resolve("build.xml"), "<project><!-- another dependency --></project>\n");
        TestGit.commit(root);
        ReleaseCheck.Candidate built = new ReleaseCheck.Candidate("m", "core", core, core.resolve("target"),
            List.of(), Map.of(), Optional.empty(), "build.xml");
        lines.clear();

        check(List.of(candidate(root, "."), built)).check();

        assertThat(lines).contains("INFO soliscode-performance: release-check: core: record a (" + T0 + ", commit "
            + first.substring(0, 12) + ")");
    }

    @Test
    @DisplayName("Step 5 sees a file moved out of src/main/ and a name that is not ASCII, whatever git's "
        + "configuration")
    void treePaths() throws Exception {
        String first = head();
        write(record("a", T0, Outcome.PASSED, first));
        TestGit.run(root, "config", "diff.renames", "true");
        TestGit.run(root, "mv", "core/src/main/A.java", "core/A.java");
        TestGit.commit(root);
        assertThat(failure()).contains("core/src/main/A.java changed");
        TestGit.run(root, "reset", "-q", "--hard", "HEAD~1");
        Files.writeString(core.resolve("src/main/Café.java"), "c\n");
        TestGit.commit(root);
        assertThat(failure()).contains("core/src/main/Café.java changed");
    }

    @Test
    @DisplayName("Step 5 counts src/main itself, as a symlink or submodule there changes it, not src/mainx or "
        + "src/main-old")
    void mainItself() throws Exception {
        TestGit.run(root, "rm", "-q", "-r", "core/src/main");
        Files.createDirectories(core.resolve("src"));
        Files.createDirectories(root.resolve("src"));
        Files.createSymbolicLink(core.resolve("src/main"), Path.of("../lib"));
        Files.createSymbolicLink(root.resolve("src/main"), Path.of("lib"));
        TestGit.commit(root);
        String first = head();
        write(record("a", T0, Outcome.PASSED, first));
        for (final String path : List.of("core/src/mainx/A.java", "core/src/main-old", "src/main-old")) {
            Files.createDirectories(root.resolve(path).getParent());
            Files.writeString(root.resolve(path), "changed " + path + "\n");
            TestGit.commit(root);
        }
        lines.clear();
        check();
        assertThat(lines).contains("INFO soliscode-performance: release-check: PASSED (1 modules)");
        for (final String path : List.of("core/src/main", "src/main")) {
            Files.delete(root.resolve(path));
            Files.createSymbolicLink(root.resolve(path), Path.of("elsewhere"));
            TestGit.commit(root);
            assertThat(failure()).isEqualTo("core: step 5: since the record's commit " + first.substring(0, 12)
                + ", " + path + " changed, so it is not the release's code; make a record with: mvn "
                + "soliscode-performance:run -pl core -am");
            TestGit.run(root, "reset", "-q", "--hard", "HEAD~1");
        }
    }

    @Test
    @DisplayName("Step 5 passes the module's baseline the baseline goal stamped from the record's run, as committed")
    void stampedBaseline() throws Exception {
        String first = head();
        write(record("a", T0, Outcome.PASSED, first));
        Path file = baseline("k", "from a\n");
        BaselineStamp.stamp(core, "a", file);
        TestGit.commit(root);
        lines.clear();

        check();

        assertThat(lines).contains("INFO soliscode-performance: release-check: PASSED (1 modules)");
    }

    @Test
    @DisplayName("Step 5 passes the baseline the baseline goal's update wrote from the record's run, committed alone")
    void updatedBaseline() throws Exception {
        new Baseline(KEY.readableName(), KEY.factors(), List.of(), Map.of()).write(core);
        TestGit.commit(root);
        String first = head();
        write(record("a", T0, Outcome.PASSED, first));
        Path gate = core.resolve("target").resolve(ModuleRun.GATE);
        Files.createDirectories(gate.resolve("a"));
        Files.writeString(gate.resolve(Report.LATEST), "a\n");
        Files.writeString(gate.resolve("a").resolve(Report.RESULT), """
            {"run": {"id": "a", "full": true, "start": "%s", "fixtures": []},
             "tree": {"clean": true, "commit": "%s"},
             "outcome": {"value": "PASSED", "causes": [], "notChecked": []},
             "host": {"key": "%s", "factors": {"cpu.arch": "arm64", "jvm.feature": "25"}},
             "cases": [{"id": "c", "verdict": "passed", "jvmOptions": [], "gc": "g1",
                        "metrics": [{"name": "score", "kind": "time", "value": 10.0, "error": 0.1, "samples": 5}]}]}
            """.formatted(T0, first, KEY.readableName()));

        Path file = new BaselineUpdate(core, core.resolve("target"), "core", log).apply("update", Optional.empty());
        TestGit.commit(root);
        lines.clear();
        check();

        assertThat(Baseline.read(file).orElseThrow().cases()).containsOnlyKeys("c");
        assertThat(lines).contains("INFO soliscode-performance: release-check: core: record a (" + T0 + ", commit "
            + first.substring(0, 12) + ")", "INFO soliscode-performance: release-check: PASSED (1 modules)");
    }

    @Test
    @DisplayName("Step 5 fails the module's baseline edited after its stamp, stamped from another run, unstamped, or "
        + "removed")
    void unstampedBaseline() throws Exception {
        Path file = baseline("k", "first\n");
        TestGit.commit(root);
        String first = head();
        write(record("a", T0, Outcome.PASSED, first));
        String expected = "core: step 5: since the record's commit " + first.substring(0, 12) + ", "
            + "core/src/performance/baselines/k.json changed, and the baseline goal did not write it from the run a: "
            + "run the module again, and update its baseline from that run; make a record with: mvn "
            + "soliscode-performance:run -pl core -am";

        Files.writeString(file, "unstamped\n");
        TestGit.commit(root);
        assertThat(failure()).isEqualTo(expected);

        BaselineStamp.stamp(core, "other", file);
        assertThat(failure()).isEqualTo(expected);

        BaselineStamp.stamp(core, "a", file);
        Files.writeString(file, "edited after the goal\n");
        TestGit.commit(root);
        assertThat(failure()).isEqualTo(expected);

        Files.delete(file);
        TestGit.commit(root);
        assertThat(failure()).isEqualTo(expected);
    }

    @Test
    @DisplayName("Step 5 fails the module's baselines directory itself retargeted, as a symlink, and not a sibling "
        + "of it")
    void baselinesItself() throws Exception {
        Path directory = core.resolve(Baseline.DIRECTORY);
        Files.createDirectories(directory.getParent());
        Files.createSymbolicLink(directory, Path.of("../../baselines-a"));
        TestGit.commit(root);
        String first = head();
        write(record("a", T0, Outcome.PASSED, first));
        Path sibling = core.resolve("src/performance/baselines-old/k.json");
        Files.createDirectories(sibling.getParent());
        Files.writeString(sibling, "old\n");
        TestGit.commit(root);
        lines.clear();
        check();
        assertThat(lines).contains("INFO soliscode-performance: release-check: PASSED (1 modules)");

        Files.delete(directory);
        Files.createSymbolicLink(directory, Path.of("../../baselines-b"));
        TestGit.commit(root);

        assertThat(failure()).isEqualTo("core: step 5: since the record's commit " + first.substring(0, 12) + ", "
            + "core/src/performance/baselines changed, and the baseline goal did not write it from the run a: run "
            + "the module again, and update its baseline from that run; make a record with: mvn "
            + "soliscode-performance:run -pl core -am");
    }

    @Test
    @DisplayName("Step 5 fails a stamp it cannot read, naming it")
    void brokenStamp() throws Exception {
        String first = head();
        write(record("a", T0, Outcome.PASSED, first));
        baseline("k", "b\n");
        TestGit.commit(root);
        Path stamps = RunRecord.place(core, BaselineStamp.STAMPS).orElseThrow().directory();
        Files.createDirectories(stamps);
        Files.writeString(stamps.resolve("a.json"), "{\"format\": 1, \"run\": \"b\", \"blobs\": {}}\n");

        assertThat(failure()).startsWith("core: step 5: the baseline stamp ").contains("is not a stamp of format 1 "
            + "of the run a");
    }

    @Test
    @DisplayName("Step 5 fails an unknown commit, one that is not a commit, and a dirty release tree")
    void treeRefused() throws Exception {
        write(record("a", T0, Outcome.PASSED, "0".repeat(40)));
        assertThat(failure()).startsWith("core: step 5: the record's commit " + "0".repeat(40)
            + " is not in this repository");
        write(record("a", T0, Outcome.PASSED, "--output=x"));
        assertThat(failure()).startsWith("core: step 5: the record's commit --output=x is not a commit");
        write(record("a", T0, Outcome.PASSED));
        Files.writeString(root.resolve("README"), "dirty\n");
        assertThat(failure()).isEqualTo("core: step 5: the release's tree is not clean: README; commit or remove "
            + "them");
    }

    @Test
    @DisplayName("A record that is not one fails step 2, naming it; a sub-module's directory is not the root's")
    void records() throws Exception {
        Files.writeString(root.resolve("README"), "r\n");
        Files.createFile(root.resolve(ModuleRun.MARKER));
        TestGit.commit(root);
        write(record("a", T0, Outcome.PASSED));
        Path rootRuns = runs().getParent();
        Files.writeString(rootRuns.resolve("x.tmp"), "half");
        new RunRecord("r", T0, T0, ".", KEY.readableName(), KEY.factors(), false, List.of(), Outcome.PASSED, true,
            VERSION, head(), true, Optional.empty(), List.of()).write(rootRuns);
        ReleaseCheck check = check(List.of(candidate(root, "."), candidate(core, "core")));
        check.check();
        assertThat(lines).anyMatch(line -> line.contains(": .: record r (")).anyMatch(line -> line.contains(
            ": core: record a ("));
        Files.writeString(runs().resolve("bad.json"), "{\"format\":1,\"id\":\"bad\"}");
        assertThat(failure()).startsWith("core: step 2: the run record ")
            .contains("bad.json has no factors of its type");
        Files.writeString(runs().resolve("bad.json"), "{\"format\":2}");
        assertThat(failure()).contains("is not a record of format 1");
        // a record without its factors would match no key, and so never void: it is refused
        Files.writeString(runs().resolve("bad.json"), Files.readString(runs().resolve("a.json"))
            .replaceFirst("(?s)\"factors\" : \\{[^}]*}", "\"factors\" : {}"));
        assertThat(failure()).contains("bad.json has no factors of its type");
    }

    @Test
    @DisplayName("Step 1's failure, a cpuSet or a runner that cannot describe its JVM, fails the module at step 1")
    void key() {
        ReleaseCheck check = new ReleaseCheck(root, List.of(candidate(core, "core")), Optional.empty(), VERSION,
            module -> {
                throw new GateException("the cpuSet x is not a CPU list");
            }, log);

        assertThatThrownBy(check::check).isInstanceOf(GateException.class);
        assertThat(lines).contains("WARN soliscode-performance: release-check: core: step 1: the cpuSet x is not a "
            + "CPU list; make a record with: mvn soliscode-performance:run -pl core -am");
    }

    @Test
    @DisplayName("A narrowed build, or a tracked module with .performance outside it, is refused")
    void wholeBuild() throws Exception {
        assertThatThrownBy(() -> new ReleaseCheck(root, List.of(), Optional.of("-pl (selected or excluded "
            + "modules)"), VERSION, module -> KEY, log).check()).isInstanceOf(GateException.class)
            .hasMessage("soliscode-performance: release-check: configuration error: -pl (selected or excluded "
                + "modules) narrows the build, so the check would see only some of its modules: run it from the "
                + "root, with the whole reactor");
        // a run from the root's sibling module alone: core has .performance and a POM, and is not in the build
        Path other = root.resolve("other");
        Files.createDirectories(other);
        Files.writeString(other.resolve("pom.xml"), "<project/>\n");
        Files.createDirectories(root.resolve("data/src/test/resources"));
        Files.createFile(root.resolve("data/src/test/resources/.performance"));
        TestGit.commit(root);
        assertThatThrownBy(() -> check(List.of(candidate(other, "."))).check()).isInstanceOf(GateException.class)
            .hasMessage("soliscode-performance: release-check: configuration error: core has .performance but is not "
                + "a module of this build: run the check from the root, with every module in the reactor");
    }

    @Test
    @DisplayName("A tree that changes while the check runs fails it, though every module held")
    void treeChanged() throws Exception {
        write(record("a", T0, Outcome.PASSED));
        ReleaseCheck check = new ReleaseCheck(root, List.of(candidate(root, "."), candidate(core, "core")),
            Optional.empty(), VERSION, module -> {
                try {
                    Files.writeString(root.resolve("README"), "edited while the keys were computed\n");
                } catch (final java.io.IOException e) {
                    throw new RunFailureException("cannot edit", e);
                }
                return KEY;
            }, log);

        assertThatThrownBy(check::check).isInstanceOf(GateException.class)
            .hasMessage("soliscode-performance: release-check: FAILED (the release's tree changed)");
        assertThat(lines).contains("WARN soliscode-performance: release-check: the release's tree changed while the "
            + "check ran: run the check again on a tree left alone, with no run going");
    }

    @Test
    @DisplayName("A run record written while the check runs fails it, though every module held")
    void recordsChanged() throws Exception {
        Path other = root.resolve("other");
        Files.createDirectories(other);
        Files.writeString(other.resolve("pom.xml"), "<project/>\n");
        Files.createFile(other.resolve(ModuleRun.MARKER));
        TestGit.commit(root);
        write(record("a", T0, Outcome.PASSED));
        RunRecord passed = new RunRecord("o", T0, T0, "other", KEY.readableName(), KEY.factors(), false, List.of(),
            Outcome.PASSED, true, VERSION, head(), true, Optional.empty(), List.of());
        passed.write(RunRecord.place(other).orElseThrow().directory());
        ReleaseCheck check = new ReleaseCheck(root, List.of(candidate(root, "."), candidate(core, "core"),
            candidate(other, "other")), Optional.empty(), VERSION, module -> {
                if (!"other".equals(module.path())) {
                    return KEY;
                }
                try {
                    // a run of core started while the check computed other's key, after it read core's records
                    write(new RunRecord("b", T0.plusSeconds(60), T0.plusSeconds(60), "core", KEY.readableName(),
                        KEY.factors(), true, List.of(), RunRecords.NOT_FINISHED, false, VERSION, head(), true,
                        Optional.empty(), List.of()));
                } catch (final Exception e) {
                    throw new RunFailureException("cannot write", e);
                }
                return KEY;
            }, log);

        assertThatThrownBy(check::check).isInstanceOf(GateException.class)
            .hasMessage("soliscode-performance: release-check: FAILED (the run records of core changed)");
    }

    @Test
    @DisplayName("A configuration value Maven resolves only for a goal, an expression, fails step 1")
    void expression() {
        ReleaseCheck check = new ReleaseCheck(root, List.of(new ReleaseCheck.Candidate("m", "core", core,
            core.resolve("target"), List.of("-Droot=${session.executionRootDirectory}"), Map.of(), Optional.empty())),
            Optional.empty(), VERSION, module -> KEY, log);

        assertThatThrownBy(check::check).isInstanceOf(GateException.class);
        assertThat(lines).anyMatch(line -> line.startsWith("WARN soliscode-performance: release-check: core: step 1: "
            + "the plugin's configuration holds -Droot=${session.executionRootDirectory}, an expression"));
    }

    @Test
    @DisplayName("A tracked .performance deleted, from the working tree or with git rm, keeps its module gated")
    void deletedMarker() throws Exception {
        write(record("a", T0, Outcome.PASSED));
        Files.delete(core.resolve(ModuleRun.MARKER));
        assertThat(failure()).isEqualTo("core: step 5: the release's tree is not clean: core/.performance; commit or "
            + "remove them");
        TestGit.run(root, "rm", "-q", "--cached", "core/.performance");
        assertThat(failure()).isEqualTo("core: step 5: the release's tree is not clean: core/.performance; commit or "
            + "remove them");
        assertThat(lines).noneMatch(line -> line.contains("nothing to check"));
    }

    @Test
    @DisplayName("With no module with .performance the check passes, in git or not; outside git with one it fails")
    void nothingToCheck() throws Exception {
        Files.delete(core.resolve(ModuleRun.MARKER));
        TestGit.commit(root);
        check(List.of(candidate(root, "."), candidate(core, "core"))).check();
        assertThat(lines).containsExactly("INFO soliscode-performance: release-check: no module has .performance, so "
            + "there is nothing to check");
        Path outside = Files.createTempDirectory("soliscode-outside");
        try {
            check(List.of(candidate(outside, "."))).check();
            Files.createFile(outside.resolve(ModuleRun.MARKER));
            assertThatThrownBy(() -> check(List.of(candidate(outside, "."))).check())
                .isInstanceOf(GateException.class).hasMessageContaining("is not in a git working copy");
        } finally {
            Files.deleteIfExists(outside.resolve(ModuleRun.MARKER));
            Files.delete(outside);
        }
    }

    private void check() throws GateException {
        check(List.of(candidate(root, "."), candidate(core, "core"))).check();
    }

    private ReleaseCheck check(final List<ReleaseCheck.Candidate> candidates) {
        return new ReleaseCheck(candidates.getFirst().basedir(), candidates, Optional.empty(), VERSION,
            module -> KEY, log);
    }

    /// The single line of the failed module, with the check's summary checked.
    private String failure() {
        lines.clear();
        assertThatThrownBy(this::check).isInstanceOf(GateException.class)
            .hasMessageStartingWith("soliscode-performance: release-check: FAILED (1 of ");
        return lines.stream().filter(line -> line.startsWith("WARN ")).findFirst().orElseThrow()
            .substring("WARN soliscode-performance: release-check: ".length());
    }

    private RunRecord record(final String id, final Instant start, final String outcome) throws Exception {
        return record(id, start, outcome, head());
    }

    private static RunRecord record(final String id, final Instant start, final String outcome,
                                    final String commit) {
        return new RunRecord(id, start, start, "core", KEY.readableName(), KEY.factors(), false, List.of(), outcome,
            Outcome.PASSED.equals(outcome), VERSION, commit, true, Optional.empty(), List.of());
    }

    /// Writes the module's baseline file for the key, uncommitted.
    private Path baseline(final String key, final String content) throws Exception {
        Path file = Baseline.file(core, key);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }

    private void write(final RunRecord record) throws Exception {
        record.write(runs());
    }

    private Path runs() {
        return RunRecord.place(core).orElseThrow().directory();
    }

    private String head() throws Exception {
        return TestGit.run(root, "rev-parse", "HEAD").strip();
    }

    private static ReleaseCheck.Candidate candidate(final Path module, final String path) {
        return new ReleaseCheck.Candidate("m", path, module, module.resolve("target"), List.of(), Map.of(),
            Optional.empty());
    }
}
