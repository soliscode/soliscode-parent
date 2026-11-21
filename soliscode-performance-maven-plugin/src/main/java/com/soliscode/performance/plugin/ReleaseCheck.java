/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/// The release check, apart from Maven's model: for each module of the whole build with `.performance`, this host's
/// key, its latest full run on that key, that run's state, no failed run after it, and the release's tree since it
/// (design.md, sections 9.2 and 12.5). A child's `release.sh` calls it, from its root, after its verify.
final class ReleaseCheck {

    /// The prefix of every line the check logs.
    static final String PREFIX = "soliscode-performance: release-check: ";

    /// The paths whose change since a record makes it another tree's: any module's main sources (D-23, design.md,
    /// section 12.8), `src/main` itself included, which a submodule or a symlink mounted there changes. A module's own
    /// baselines count too, unless the baseline goal stamped them from the record's run.
    private static final Pattern MEASURED = Pattern.compile("(^|/)src/main(/|$)");

    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{40}([0-9a-f]{24})?");

    private static final int NAMED = 5;

    private static final int SHORT = 12;

    private final Path root;
    private final List<Candidate> modules;
    private final Optional<String> narrowed;
    private final String plugin;
    private final KeySource keys;
    private final LogSink log;

    /// Each module's records as the check read them, by its path, to be read again at its end.
    private final Map<String, List<RunRecord>> read = new LinkedHashMap<>();

    /// Creates the check of a build.
    ///
    /// @param buildRoot the build's root, where it runs
    /// @param reactor every module of the build, in the reactor's order
    /// @param narrowing the switch that narrows the build, if one does
    /// @param version this plugin's version
    /// @param source what computes a module's key on this host
    /// @param sink the log
    ReleaseCheck(final Path buildRoot, final List<Candidate> reactor, final Optional<String> narrowing,
                 final String version, final KeySource source, final LogSink sink) {
        this.root = buildRoot;
        this.modules = List.copyOf(reactor);
        this.narrowed = narrowing;
        this.plugin = version;
        this.keys = source;
        this.log = sink;
    }

    /// Runs the check: returns where every module holds, and fails naming each that does not.
    void check() throws GateException {
        if (narrowed.isPresent()) {
            throw new GateException(PREFIX + "configuration error: " + narrowed.get() + " narrows the build, so the "
                + "check would see only some of its modules: run it from the root, with the whole reactor");
        }
        Optional<Path> top = Git.run(root, "rev-parse", "--show-toplevel").map(String::strip).map(Path::of);
        Set<String> tracked = top.map(ReleaseCheck::tracked).orElse(Set.of());
        if (top.isPresent()) {
            refuseOutside(tracked);
        }
        // a module whose .performance HEAD or the index holds is gated even where the file was deleted since, so
        // that its release meets step 5's dirty tree, never "nothing to check"
        List<Candidate> gated = modules.stream().filter(module -> Files.exists(module.basedir()
            .resolve(ModuleRun.MARKER)) || prefix(module).map(path -> tracked.contains(path + ModuleRun.MARKER))
                .orElse(false)).toList();
        if (gated.isEmpty()) {
            log.info(PREFIX + "no module has " + ModuleRun.MARKER + ", so there is nothing to check");
            return;
        }
        if (top.isEmpty()) {
            throw new GateException(PREFIX + root + " is not in a git working copy, so no run record can be found "
                + "and no tree checked");
        }
        Release release = release(top.get());
        List<String> failures = new ArrayList<>();
        for (final Candidate module : gated) {
            Optional<String> failure = failure(module, release);
            if (failure.isPresent()) {
                failures.add(PREFIX + module.path() + ": " + failure.get());
            }
        }
        // the tree and the records read again, so that a change while the keys were computed (an edit, a commit, a
        // run started meanwhile) is never released unchecked
        Optional<String> changed = failures.size() < gated.size() ? changed(release, gated) : Optional.empty();
        failures.forEach(log::warn);
        changed.ifPresent(what -> log.warn(PREFIX + what + " changed while the check ran: run the check again on a "
            + "tree left alone, with no run going"));
        if (!failures.isEmpty() || changed.isPresent()) {
            throw new GateException(PREFIX + "FAILED (" + (failures.isEmpty() ? changed.orElseThrow()
                + " changed" : failures.size() + " of " + gated.size() + " modules") + ")");
        }
        log.info(PREFIX + "PASSED (" + gated.size() + " modules)");
    }

    /// Every `.performance` git tracks beside a tracked `pom.xml`, anywhere in the working copy, must be a module's of
    /// the build: else the build is not the whole one (a run from a module's directory, a module in an inactive
    /// profile).
    private void refuseOutside(final Set<String> tracked) throws GateException {
        Set<String> reactor = new HashSet<>();
        for (final Candidate module : modules) {
            prefix(module).ifPresent(reactor::add);
        }
        List<String> outside = new ArrayList<>();
        for (final String file : tracked.stream().sorted().toList()) {
            if (file.equals(ModuleRun.MARKER) || file.endsWith("/" + ModuleRun.MARKER)) {
                String directory = file.substring(0, file.length() - ModuleRun.MARKER.length());
                if (tracked.contains(directory + "pom.xml") && !reactor.contains(directory)) {
                    outside.add(directory.isEmpty() ? "." : directory.substring(0, directory.length() - 1));
                }
            }
        }
        if (!outside.isEmpty()) {
            throw new GateException(PREFIX + "configuration error: " + String.join(", ", outside)
                + (outside.size() == 1 ? " has " : " have ") + ModuleRun.MARKER + " but "
                + (outside.size() == 1 ? "is not a module" : "are not modules") + " of this build: run the check from "
                + "the root, with every module in the reactor");
        }
    }

    /// What changed since the check first read it: the release's tree, or a module's run records.
    private Optional<String> changed(final Release release, final List<Candidate> gated) {
        if (!release.equals(release(release.top()))) {
            return Optional.of("the release's tree");
        }
        for (final Candidate module : gated) {
            List<RunRecord> before = read.get(module.path());
            if (before == null) {
                continue;
            }
            try {
                Optional<RunRecord.Place> place = RunRecord.place(module.basedir());
                if (place.isEmpty() || !before.equals(RunRecord.read(place.get().directory()))) {
                    return Optional.of("the run records of " + module.path());
                }
            } catch (final GateException e) {
                return Optional.of("the run records of " + module.path());
            }
        }
        return Optional.empty();
    }

    /// The release's tree as it is now: its `HEAD`, and the paths that dirty it.
    private Release release(final Path top) {
        return new Release(top, Git.run(root, "rev-parse", "--verify", "-q", "HEAD").map(String::strip).orElse(""),
            TreeState.dirtying(root).map(entries -> entries.stream().map(entry -> entry.substring(3)).toList())
                .orElse(List.of("(git status failed)")));
    }

    /// Every file git tracks, in the index or in `HEAD`, by its path from the top.
    private static Set<String> tracked(final Path top) {
        Set<String> tracked = new HashSet<>(Git.run(top, "ls-files", "-z", "--full-name").map(Git::entries)
            .orElse(List.of()));
        Git.run(top, "ls-tree", "-r", "-z", "--full-name", "--name-only", "HEAD").map(Git::entries)
            .ifPresent(tracked::addAll);
        return tracked;
    }

    /// The module's path from the working copy's top, with its trailing `/`, empty at the top.
    private static Optional<String> prefix(final Candidate module) {
        return Git.run(module.basedir(), "rev-parse", "--show-prefix").map(String::strip);
    }

    /// The first step the module fails, with what to do; empty where it holds, which is logged with its record.
    private Optional<String> failure(final Candidate module, final Release release) {
        String make = "; make a record with: mvn soliscode-performance:run -pl " + module.path() + " -am";
        Optional<String> expression = expression(module);
        if (expression.isPresent()) {
            return Optional.of("step 1: the plugin's configuration holds " + expression.get() + ", an expression "
                + "Maven resolves only when it runs a goal on the module, so the check cannot compute the key run "
                + "computed: write the value out in the module's POM" + make);
        }
        HostKey key;
        try {
            key = keys.key(module);
        } catch (final GateException | RunFailureException e) {
            return Optional.of("step 1: " + e.getMessage() + make);
        }
        return records(module, key, release, make);
    }

    /// Steps 2 to 5, on the module's records with this host's key.
    private Optional<String> records(final Candidate module, final HostKey key, final Release release,
                                     final String make) {
        Optional<RunRecord.Place> place = RunRecord.place(module.basedir());
        List<RunRecord> records;
        try {
            records = place.isPresent() ? RunRecord.read(place.get().directory()) : List.of();
            read.put(module.path(), records);
        } catch (final GateException e) {
            return Optional.of("step 2: " + e.getMessage() + make);
        }
        // this host's key; the record itself of the module's POM, since a run of another POM in the same directory
        // is another build, while a failure of either voids it (step 4), since they share the module's sources
        List<RunRecord> ours = records.stream().filter(record -> record.matches(key)).toList();
        Optional<RunRecord> latest = ours.stream().filter(record -> record.pom().equals(module.pom()))
            .filter(RunRecord::full).reduce((first, second) -> second);
        if (latest.isEmpty()) {
            return Optional.of("step 2: no full run on this host's key " + key.readableName()
                + ("pom.xml".equals(module.pom()) ? "" : " with " + module.pom()) + make);
        }
        RunRecord record = latest.get();
        List<String> state = state(record);
        if (!state.isEmpty()) {
            return Optional.of("step 3: the latest full run, " + record.id() + ", " + String.join("; ", state)
                + make);
        }
        Optional<RunRecord> later = ours.stream().filter(other -> other.start().isAfter(record.start()))
            .filter(other -> other.failed() || RunRecords.NOT_FINISHED.equals(other.outcome())).findFirst();
        if (later.isPresent()) {
            return Optional.of("step 4: the run " + later.get().id() + ", after the record " + record.id() + ", is "
                + later.get().outcome() + make);
        }
        Optional<String> tree = tree(record, release, module);
        if (tree.isPresent()) {
            return Optional.of("step 5: " + tree.get() + (release.dirty().isEmpty() ? make : ""));
        }
        log.info(PREFIX + module.path() + ": record " + record.id() + " (" + record.start() + ", commit "
            + record.commit().substring(0, Math.min(SHORT, record.commit().length())) + ")");
        return Optional.empty();
    }

    /// The first value of the module's configuration that is still an expression (`${session.executionRootDirectory}`),
    /// which the model does not resolve; the key would be another one than `run`'s.
    private static Optional<String> expression(final Candidate module) {
        List<String> values = new ArrayList<>(module.jvmOptions());
        values.addAll(module.hostFactors().values());
        module.cpuSet().ifPresent(values::add);
        return values.stream().filter(value -> value.contains("${")).findFirst();
    }

    /// What step 3 refuses in the record: not passed, not compared for every case and metric, a dirty tree, another
    /// plugin's version (D-21), a fixture.
    private List<String> state(final RunRecord record) {
        List<String> state = new ArrayList<>();
        if (!Outcome.PASSED.equals(record.outcome())) {
            state.add("is " + record.outcome() + ", not PASSED");
        }
        if (!record.comparedForEveryMetric()) {
            state.add("was not compared with a baseline for every case and metric");
        }
        if (!record.clean()) {
            state.add("ran on a dirty tree");
        }
        if (!plugin.equals(record.plugin())) {
            state.add("was made by the plugin " + record.plugin() + ", not this one's " + plugin
                + ": after a new parent, each module is run again");
        }
        if (!record.fixtures().isEmpty()) {
            state.add("read the fixtures " + record.fixtures());
        }
        return state;
    }

    /// Step 5: the release's tree clean, no main source changed between the record's commit and `HEAD`, and each of
    /// the module's baselines that changed stamped by the baseline goal from the record's run as it is at `HEAD`.
    private static Optional<String> tree(final RunRecord record, final Release release, final Candidate module) {
        if (!release.dirty().isEmpty()) {
            return Optional.of("the release's tree is not clean: " + named(release.dirty())
                + "; commit or remove them");
        }
        if (record.commit().equals(release.head())) {
            return Optional.empty();
        }
        if (!COMMIT.matcher(record.commit()).matches()) {
            return Optional.of("the record's commit " + record.commit() + " is not a commit");
        }
        // every path, from the top, as it is: no rename shown as one path, no quoting, whatever the user's git
        Optional<List<String>> changed = Git.run(release.top(), "-c", "core.quotePath=false", "diff", "--no-renames",
            "--no-relative", "--no-ext-diff", "--ignore-submodules=none", "--name-only", "-z", record.commit(), "HEAD")
            .map(Git::entries);
        if (changed.isEmpty()) {
            return Optional.of("the record's commit " + record.commit() + " is not in this repository");
        }
        List<String> measured = changed.get().stream().filter(path -> MEASURED.matcher(path).find()).toList();
        if (!measured.isEmpty()) {
            return Optional.of("since the record's commit " + record.commit().substring(0, SHORT) + ", "
                + named(measured) + " changed, so it is not the release's code");
        }
        return baselines(record, release, module, changed.get());
    }

    /// The module's own baselines among the changed paths, the directory itself included, each of which the record's
    /// run's stamp must hold with its blob at `HEAD`; a removed one, or the directory, has none.
    private static Optional<String> baselines(final RunRecord record, final Release release, final Candidate module,
                                              final List<String> changed) {
        // the directory itself too: a symlink or submodule there, which no stamp can hold, so its change always counts
        String own = prefix(module).orElse("") + Baseline.DIRECTORY.toString().replace('\\', '/');
        List<String> baselines = changed.stream().filter(path -> path.equals(own) || path.startsWith(own + "/"))
            .toList();
        if (baselines.isEmpty()) {
            return Optional.empty();
        }
        Map<String, String> stamped;
        try {
            Optional<RunRecord.Place> place = RunRecord.place(module.basedir(), BaselineStamp.STAMPS);
            stamped = place.isEmpty() ? Map.of() : BaselineStamp.read(place.get().directory(), record.id())
                .map(BaselineStamp::blobs).orElse(Map.of());
        } catch (final GateException e) {
            return Optional.of(String.valueOf(e.getMessage()));
        }
        List<String> unstamped = baselines.stream().filter(path -> !stamped(release, path, stamped)).toList();
        if (!unstamped.isEmpty()) {
            return Optional.of("since the record's commit " + record.commit().substring(0, SHORT) + ", "
                + named(unstamped) + " changed, and the baseline goal did not write "
                + (unstamped.size() == 1 ? "it" : "them") + " from the run " + record.id() + ": run the module "
                + "again, and update its baseline from that run");
        }
        return Optional.empty();
    }

    /// Whether the stamp holds the path with its blob at `HEAD`: a path it lacks, or one removed at `HEAD`, is not.
    private static boolean stamped(final Release release, final String path, final Map<String, String> stamped) {
        Optional<String> blob = Optional.ofNullable(stamped.get(path));
        return blob.isPresent() && blob.equals(Git.run(release.top(), "rev-parse", "-q", "--verify", "HEAD:" + path)
            .map(String::strip));
    }

    private static String named(final List<String> paths) {
        String named = String.join(", ", paths.subList(0, Math.min(NAMED, paths.size())));
        return paths.size() > NAMED ? named + " and " + (paths.size() - NAMED) + " more" : named;
    }

    /// A module of the build.
    ///
    /// @param name its artifact id
    /// @param path its path from the build's root, as `-pl` takes it
    /// @param basedir its directory
    /// @param buildDirectory its build directory
    /// @param jvmOptions its declared JVM options
    /// @param hostFactors its own host-key factors
    /// @param cpuSet its `cpuSet`, if it sets one
    /// @param pom the file name of its POM, `pom.xml` unless the build names another (`-f build.xml`)
    record Candidate(String name, String path, Path basedir, Path buildDirectory, List<String> jvmOptions,
                     Map<String, String> hostFactors, Optional<String> cpuSet, String pom) {

        Candidate {
            jvmOptions = List.copyOf(jvmOptions);
            hostFactors = Map.copyOf(hostFactors);
        }

        /// A module whose POM is `pom.xml`.
        Candidate(final String artifactId, final String modulePath, final Path directory, final Path build,
                  final List<String> options, final Map<String, String> factors, final Optional<String> set) {
            this(artifactId, modulePath, directory, build, options, factors, set, "pom.xml");
        }
    }

    /// What computes a module's key on this host, as `host-key` does.
    @FunctionalInterface
    interface KeySource {

        /// The module's key.
        HostKey key(Candidate module) throws GateException, RunFailureException;
    }

    /// The release's tree: the working copy's top, `HEAD`, and the paths that dirty it.
    private record Release(Path top, String head, List<String> dirty) {
    }
}
