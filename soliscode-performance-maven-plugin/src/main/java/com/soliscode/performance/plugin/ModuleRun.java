/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.soliscode.performance.plugin.fixture.FixtureSource;
import com.soliscode.performance.plugin.fixture.Fixtures;
import com.soliscode.performance.plugin.fixture.MachineReading;
import com.soliscode.performance.plugin.fixture.RawFixture;
import com.soliscode.performance.runner.Main;
import com.soliscode.performance.runner.RunRequest;
import com.soliscode.performance.runner.RunnerFiles;

/// One module's run of the gate: refuses an unknown switch, skips a module without `.performance`, starts the runner
/// on the module's test class path with its declared JVM options and no other (or reads the fixtures in its place),
/// re-measures each regressed case, compares every case with the module's limits and its baseline, decides the
/// outcome and writes the result (design.md, sections 3 to 7 and 12.3).
final class ModuleRun {

    /// The file that turns the gate on in a module (design.md, R-60).
    static final String MARKER = ".performance";

    /// The API jar, which the parent's performance profile puts on a module's test class path.
    static final String API = "soliscode-performance-api";

    /// The gate's directory in the module's build directory.
    static final String GATE = "soliscode-performance";

    /// The runner's own option, for its sampler's native calls (design.md, section 12.4).
    static final String NATIVE_ACCESS = "--enable-native-access=ALL-UNNAMED";

    private final Module module;
    private final LogSink log;
    private final Launcher launcher;
    private final Path java;
    private final List<FixtureSource> sources;
    private final Machine machine;

    ModuleRun(final Module target, final LogSink sink, final Launcher process, final Path javaExecutable,
              final List<FixtureSource> fixtureSources, final Machine host) {
        this.module = target;
        this.log = sink;
        this.launcher = process;
        this.java = javaExecutable;
        this.sources = List.copyOf(fixtureSources);
        this.machine = host;
    }

    /// Runs the module, and returns its outcome; empty for a module the gate does not run on.
    Optional<Outcome> run() throws GateException, RunFailureException {
        try {
            return measure();
        } catch (final GateException e) {
            String message = String.valueOf(e.getMessage());
            throw message.startsWith(prefix()) ? e
                : new GateException(prefix() + "configuration error: " + message);
        }
    }

    private Optional<Outcome> measure() throws GateException, RunFailureException {
        PerformanceProperties properties = PerformanceProperties.read(module.commandLine(), module.jvm());
        if (!Files.exists(module.basedir().resolve(MARKER))) {
            log.info(prefix() + "no " + MARKER + " file, so the gate does not run on this module");
            return Optional.empty();
        }
        refuseOldClasses(module);
        Tolerances tolerances = Tolerances.module(module.tolerances());
        Fixtures fixtures = fixtures(properties.fixtures());
        CpuSet cpuSet = CpuSet.of(module.cpuSet(), machine.host());
        cpuSet.why().ifPresent(why -> log.warn(prefix() + "the cpuSet " + cpuSet.configured().orElseThrow()
            + " is not applied: " + why + "; the run is keyed cpu.set=" + CpuSet.NONE));
        if (!properties.fixtures().isEmpty()) {
            log.warn(prefix() + "this run reads the fixtures " + properties.fixtures().keySet() + " in place of the "
                + "real host, machine, runner or clock, so it is not a real run, and its result says so");
        }
        for (final String stale : module.staleModules()) {
            log.warn(prefix() + "stale module " + stale + ": its classes are not this build's, so what is measured is "
                + "not the commit's code: run with -am");
        }
        Path gate = module.buildDirectory().resolve(GATE);
        Optional<HostKey> key = fixtures.hostFactors().map(HostKey::new);
        if (fixtures.raw().isEmpty()) {
            HostKey.RunnerJvm runner = plan(gate.resolve("raw-plan"), properties, cpuSet);
            if (key.isEmpty()) {
                key = Optional.of(HostKey.real(machine.host(), runner, module.jvmOptions(), module.hostFactors(),
                    cpuSet));
            }
        }
        RunRecords records = new RunRecords(module, properties, log, prefix());
        // before anything is measured, so that a run that ends early still voids an earlier record (design.md, 12.5)
        if (key.isPresent()) {
            records.begin(key.get());
        }
        try (Machine.Keeping awake = fixtures.machine().isPresent() ? Machine.Awake.NONE.start()
            : machine.awake().start()) {
            return Optional.of(measure(properties, tolerances, fixtures, cpuSet, gate, awake,
                new Keyed(key, records)));
        } catch (final GateException e) {
            records.abandon();
            throw e;
        } catch (final RunFailureException e) {
            records.fail();
            throw e;
        }
    }

    private Outcome measure(final PerformanceProperties properties, final Tolerances tolerances,
                            final Fixtures fixtures, final CpuSet cpuSet, final Path gate,
                            final Machine.Keeping awake, final Keyed keyed)
        throws GateException, RunFailureException {
        RunRecords records = keyed.records();
        int cores = HostKey.logicalCores(HostFactors.read(machine.host()).getOrDefault("cpu.logical",
            HostKey.UNKNOWN));
        QuietWait.Waited waited = QuietWait.run(() -> before(fixtures, cores),
            fixtures.machine().isPresent() || fixtures.simulatedClock() ? Machine.WaitClock.simulated()
                : machine.waitClock(), log, prefix());
        TreeState tree = TreeState.of(module.basedir());
        records.unchangedSince(tree);
        Instant start = Instant.now();
        Launches launches = new Launches(fixtures.machine().isEmpty(), cpuSet, waited.power());
        Launcher first = fixtures.raw().map(raw -> fixtureLauncher(raw, false)).orElse(launcher);
        RawOutput output = launch(first, gate.resolve("raw"), properties.include(), properties.overrides(), launches);
        report(gate.resolve("raw"), output);
        // computed once: from the fixture's host or the plan launch, else (the raw fixture alone) the first launch's
        HostKey host = keyed.key().orElseGet(() -> HostKey.real(machine.host(), output.runner(), module.jvmOptions(),
            module.hostFactors(), cpuSet));
        Map<String, String> recorded = recorded(fixtures, output, cpuSet);
        // a run whose only launch is the raw fixture's has its key only now
        records.begin(host);
        Path baselineFile = Baseline.file(module.basedir(), host.readableName());
        Optional<Baseline> baseline = Baseline.read(baselineFile);
        List<String> used = List.copyOf(properties.fixtures().keySet());
        refuseFixtureBaseline(baseline, module.basedir().relativize(baselineFile), used);
        refuseOtherHost(baseline, module.basedir().relativize(baselineFile), host);
        List<String> causes = causes(state(fixtures, waited, launches, cores, awake), tree, properties, output);
        boolean full = properties.include().isEmpty();
        Comparison comparison = comparison(output, baseline, baselineFile, tolerances, host, causes, full);
        Map<String, MeasuredCase> remeasured = remeasure(comparison.regressed(), gate, fixtures, properties,
            launches);
        if (!tree.sameCommitAndState(TreeState.of(module.basedir()))) {
            throw new RunFailureException(prefix() + "the working copy changed while the run measured it, so what was "
                + "measured is neither the tree it started on nor the one it ended on: run again on a tree left alone");
        }
        MachineState state = state(fixtures, waited, launches, cores, awake);
        List<String> after = causes(state, tree, properties, output);
        if (!after.equals(causes)) {
            // a re-measure's window was noisy or unmeasured, so the timings are not judged after all
            comparison = comparison(output, baseline, baselineFile, tolerances, host, after, full);
        }
        Comparison.Result result = comparison.compare(remeasured);
        Outcome outcome = Outcome.of(result, after, baseline.isPresent(), full);
        String id = records.id(start);
        RunSummary summary = new RunSummary(id, start, Instant.now(), module.name(), module.path(), module.plugin(),
            full, properties.include(), properties.overrides(), used, tree, host, recorded, state, output.jmh(),
            module.basedir().relativize(baselineFile), result, outcome);
        write(gate, summary, records);
        return outcome;
    }

    private Comparison comparison(final RawOutput output, final Optional<Baseline> baseline, final Path baselineFile,
                                  final Tolerances tolerances, final HostKey host, final List<String> causes,
                                  final boolean full) throws GateException {
        return new Comparison(new Comparison.Inputs(output.cases(), baseline,
            module.basedir().relativize(baselineFile), tolerances, Threshold.read(module.basedir()),
            host.readableName(), causes.isEmpty(), full, module.path()));
    }

    /// One read of the machine before measuring: the fixture's `before` reading, or the load average and the power.
    private QuietWait.Read before(final Fixtures fixtures, final int cores) {
        if (fixtures.machine().isPresent()) {
            List<MachineReading> readings = fixtures.machine().get();
            return new QuietWait.Read(readings.stream().filter(reading -> "before".equals(reading.when()))
                .findFirst().orElse(readings.getFirst()), Optional.empty());
        }
        double load = machine.loadAverage().getAsDouble();
        PowerReading power = PowerReading.read(machine.host(), Instant.ofEpochMilli(machine.clocks().wallMillis()));
        return new QuietWait.Read(new MachineReading("before", load, cores, power.onBattery(), power.inLowPower(),
            load >= 0), Optional.of(power));
    }

    /// The machine's state: the fixture's readings, or the wait's reading and each launch's windows.
    private static MachineState state(final Fixtures fixtures, final QuietWait.Waited waited,
                                      final Launches launches, final int cores, final Machine.Keeping awake) {
        if (fixtures.machine().isPresent()) {
            return MachineState.fixture(fixtures.machine().get(), waited.result());
        }
        List<MachineReading> readings = new ArrayList<>();
        readings.add(waited.before());
        List<Map<String, Object>> windows = new ArrayList<>();
        for (final Path raw : launches.raws()) {
            LoadWindows.Launch launch = LoadWindows.read(raw, launches.power(), cores);
            readings.addAll(launch.readings());
            windows.addAll(launch.windows());
        }
        MachineReading last = readings.removeLast();
        readings.add(new MachineReading("after", last.load(), last.logicalCores(), last.onBattery(), last.lowPower(),
            last.measured()));
        return new MachineState(readings, windows, launches.power(), waited.result(), Optional.of(awake.inPlace()),
            launches.slept());
    }

    /// What is recorded beside the key: the container or VM, the CPU limit, the runner's full version, the CPU set.
    private Map<String, String> recorded(final Fixtures fixtures, final RawOutput output, final CpuSet cpuSet) {
        Map<String, String> recorded = new LinkedHashMap<>();
        if (fixtures.hostFactors().isEmpty()) {
            recorded.putAll(HostFactors.recorded(machine.host()));
        }
        recorded.put("jvm.version", output.runner().version());
        recorded.put("cpuSet", cpuSet.recorded());
        return recorded;
    }

    /// Plans every case in the runner's plan mode, which refuses what a run would, and warns where the estimate is
    /// over 20 minutes (design.md, sections 8.3 and 12.4).
    private HostKey.RunnerJvm plan(final Path raw, final PerformanceProperties properties, final CpuSet cpuSet)
        throws GateException, RunFailureException {
        RunRequest request = new RunRequest(classpath(), properties.include(), module.defaults(),
            properties.overrides(), module.jvmOptions(), module.outputs());
        // pinned as the launches are, so a scenario plans the points the run will measure
        int exit = start(launcher, raw, request, List.of("plan"), cpuSet.prefix());
        exitStatus(exit, raw);
        Estimate.warning(raw, prefix()).forEach(log::warn);
        return HostKey.RunnerJvm.read(raw.resolve(RunnerFiles.RUNNER), prefix());
    }

    /// Refuses a skipped compile and classes older than their sources, which would measure an earlier build's code.
    static void refuseOldClasses(final Module module) throws GateException {
        if (module.compileSkipped()) {
            throw new GateException(prefix(module) + "a compile is skipped (maven.test.skip, maven.main.skip, or the "
                + "compiler's skip or skipMain), so the run would measure the classes an earlier build left: remove it "
                + "(-DskipTests, which compiles them, is fine)");
        }
        if (module.ownClassesStale()) {
            throw new GateException(prefix(module) + "the module's classes are older than its sources, so a compile "
                + "was skipped and the run would measure an earlier build's code: run without maven.main.skip or a "
                + "compile's <skip>");
        }
    }

    /// The fixtures the properties name, through the fixtures jar alone; none without a property.
    private Fixtures fixtures(final Map<String, String> named) throws GateException {
        if (named.isEmpty()) {
            return new Fixtures(Optional.empty(), Optional.empty(), Optional.empty(), false);
        }
        if (sources.isEmpty()) {
            throw new GateException(prefix() + "the fixture properties " + named.keySet().stream()
                .map(name -> PerformanceProperties.PREFIX + "fixture." + name).toList() + " need the fixtures jar, "
                + "soliscode-performance-fixtures, as the plugin's dependency, which only soliscode-parent's own "
                + "child projects have: a run of a module reads its real host, machine and runner");
        }
        try {
            return sources.getFirst().read(module.basedir(), named);
        } catch (final IOException e) {
            throw new GateException(prefix() + "a fixture cannot be read: " + e.getMessage());
        }
    }

    private static Launcher fixtureLauncher(final RawFixture raw, final boolean remeasure) {
        return (command, log) -> {
            raw.write(remeasure, Path.of(command.getLast()));
            return RunnerFiles.EXIT_MEASURED;
        };
    }

    /// A baseline recorded from fixtures is never compared with a real run (design.md, section 7.2).
    private void refuseFixtureBaseline(final Optional<Baseline> baseline, final Path file, final List<String> used)
        throws GateException {
        if (baseline.isPresent() && !baseline.get().fixtures().isEmpty() && used.isEmpty()) {
            throw new GateException(prefix() + "configuration error: the baseline " + file + " was recorded from "
                + "fixtures " + baseline.get().fixtures() + ", and this run used none: a baseline from fixtures is "
                + "never compared with a real run; remove it with the baseline goal");
        }
    }

    /// A baseline is this host key's only if the key and the factors it holds are this run's: a file copied from
    /// another host under this key's name is refused.
    private void refuseOtherHost(final Optional<Baseline> baseline, final Path file, final HostKey host)
        throws GateException {
        if (baseline.isPresent() && (!baseline.get().hostKey().equals(host.readableName())
            || !baseline.get().factors().equals(host.factors()))) {
            throw new GateException(prefix() + "configuration error: the baseline " + file + " holds the host key "
                + baseline.get().hostKey() + " and its factors, which are not this run's " + host.readableName()
                + ": a baseline is compared only on the host it was recorded on");
        }
    }

    /// The causes a run is not checked for, but too-noisy cases (design.md, sections 6.4 and 12.4).
    private List<String> causes(final MachineState state, final TreeState tree,
                                final PerformanceProperties properties, final RawOutput output) {
        List<String> causes = new ArrayList<>();
        if (state.noisy()) {
            causes.add("noisy machine");
        }
        if (state.unmeasured()) {
            causes.add("load not measured");
        }
        if (!state.unreadPower().isEmpty()) {
            causes.add("power not read: " + String.join(", ", state.unreadPower()));
        }
        if (state.slept()) {
            causes.add("machine slept");
        }
        if (!tree.inGit()) {
            causes.add("dirty tree (not a git working copy)");
        } else if (!tree.clean()) {
            causes.add("dirty tree");
        }
        module.staleModules().forEach(stale -> causes.add("stale module " + stale + ": run with -am"));
        if (!properties.overrides().isEmpty()) {
            causes.add("overrides");
        }
        if (output.coverageAgent()) {
            causes.add("coverage agent");
        }
        return causes;
    }

    /// Measures each benchmark or scenario with a regressed case once more, in a launch of its own, and returns the
    /// regressed cases' second measurements (design.md, sections 6.3 rule 3 and 12.3).
    private Map<String, MeasuredCase> remeasure(final List<MeasuredCase> regressed, final Path gate,
                                                final Fixtures fixtures, final PerformanceProperties properties,
                                                final Launches launches)
        throws GateException, RunFailureException {
        Map<String, MeasuredCase> again = new LinkedHashMap<>();
        Set<String> names = new LinkedHashSet<>();
        regressed.forEach(measured -> names.add(measured.name()));
        Set<String> ids = new LinkedHashSet<>();
        regressed.forEach(measured -> ids.add(measured.id()));
        int launch = 0;
        for (final String name : names) {
            log.info(prefix() + "re-measuring " + name + ", which regressed");
            Launcher remeasure = fixtures.raw().map(raw -> fixtureLauncher(raw, true)).orElse(launcher);
            RawOutput output = launch(remeasure, gate.resolve("raw-remeasure-" + launch++),
                Optional.of("^" + Pattern.quote(name) + "$"), properties.overrides(), launches);
            output.cases().stream().filter(measured -> ids.contains(measured.id()))
                .forEach(measured -> again.put(measured.id(), measured));
        }
        for (final MeasuredCase measured : regressed) {
            MeasuredCase second = again.get(measured.id());
            if (second == null || measured.metrics().stream().anyMatch(metric -> second.metric(metric.name())
                .map(other -> other.kind() != metric.kind()).orElse(true))) {
                throw new RunFailureException(prefix() + "the re-measure did not measure " + measured.id()
                    + ", which regressed, with every metric of its first measurement, each of its kind: a case is "
                    + "never decided without its second measurement");
            }
        }
        return again;
    }

    private RawOutput launch(final Launcher process, final Path raw, final Optional<String> include,
                             final Map<String, String> overrides, final Launches launches)
        throws GateException, RunFailureException {
        RunRequest request = new RunRequest(classpath(), include, module.defaults(), overrides, module.jvmOptions(),
            module.outputs());
        // keeping awake goes with the real machine; the pinning always, since the key names it
        List<String> prefix = new ArrayList<>(launches.polling() ? machine.awake().prefix(module.name()) : List.of());
        prefix.addAll(launches.cpuSet().prefix());
        long wall = machine.clocks().wallMillis();
        long monotonic = machine.clocks().nanoTime();
        int exit;
        try (PowerPoll poll = launches.polling() ? PowerPoll.start(machine, launches::add) : PowerPoll.NONE) {
            exit = start(process, raw, request, List.of(), prefix);
        }
        launches.ended(raw, Math.abs((machine.clocks().wallMillis() - wall)
            - (machine.clocks().nanoTime() - monotonic) / 1_000_000) > Machine.SLEPT.toMillis());
        exitStatus(exit, raw);
        return RawOutput.read(raw);
    }

    private void exitStatus(final int exit, final Path raw) throws GateException, RunFailureException {
        exitStatus(module, exit, raw);
    }

    /// Fails on a launch's exit: a configuration error, or a run that failed.
    static void exitStatus(final Module module, final int exit, final Path raw)
        throws GateException, RunFailureException {
        if (exit == RunnerFiles.EXIT_CONFIGURATION) {
            throw new GateException(prefix(module) + "configuration error: " + error(raw));
        }
        if (exit != RunnerFiles.EXIT_MEASURED) {
            throw new RunFailureException(prefix(module) + "the run failed (exit " + exit + "): " + error(raw)
                + "; the runner's output is in " + raw.resolve(RunnerFiles.RUNNER_LOG));
        }
    }

    private String classpath() throws GateException {
        return classpath(module);
    }

    /// The module's test class path, which must hold the API jar.
    static String classpath(final Module module) throws GateException {
        if (module.testClasspath().stream().noneMatch(ModuleRun::isApi)) {
            throw new GateException(prefix(module) + "the module's test class path has no " + API + ": the parent's "
                + "performance profile adds it to a module with " + MARKER + "; is the parent soliscode-parent?");
        }
        return String.join(File.pathSeparator, module.testClasspath());
    }

    /// The API jar, `soliscode-performance-api-<version>.jar`, or its classes in this repository's own build.
    static boolean isApi(final String element) {
        Path path = Path.of(element);
        Path name = path.getFileName();
        return name != null && ((name.toString().startsWith(API + "-") && name.toString().endsWith(".jar"))
            || path.endsWith(Path.of(API, "target", "classes")));
    }

    /// Starts the runner: under the prefix (`systemd-inhibit`, `taskset`), with the module's options and the native
    /// access the sampler needs, which no measured JVM gets (design.md, section 12.4).
    private int start(final Launcher process, final Path raw, final RunRequest request, final List<String> mode,
                      final List<String> prefix) throws RunFailureException {
        return start(module, java, process, raw, request, mode, prefix);
    }

    /// Starts the runner for the module, into the raw directory, which it clears first, and returns its exit.
    static int start(final Module module, final Path java, final Launcher process, final Path raw,
                     final RunRequest request, final List<String> mode, final List<String> prefix)
        throws RunFailureException {
        List<String> command = new ArrayList<>(prefix);
        command.add(java.toString());
        command.addAll(module.jvmOptions());
        command.add(NATIVE_ACCESS);
        command.add("-cp");
        command.add(request.classpath());
        command.add(Main.class.getName());
        command.addAll(mode);
        command.add(raw.toString());
        try {
            clear(raw);
            request.store(raw.resolve(RunnerFiles.REQUEST));
            return process.run(command, raw.resolve(RunnerFiles.RUNNER_LOG));
        } catch (final IOException e) {
            throw new RunFailureException(prefix(module) + "the runner could not be started: " + e, e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RunFailureException(prefix(module) + "the run was interrupted", e);
        }
    }

    private void report(final Path raw, final RawOutput output) {
        log.info(prefix() + "measured " + output.cases().size() + " cases; the runner's output is in " + raw);
        for (final MeasuredCase measured : output.cases()) {
            for (final MeasuredMetric metric : measured.metrics()) {
                log.info("  " + measured.id() + " " + metric.name() + " = " + Report.number(metric.value()) + " ± "
                    + Report.number(metric.error()) + " " + metric.unit() + " (" + metric.samples() + " samples)");
            }
        }
        if (output.coverageAgent()) {
            log.warn(prefix() + "the runner's JVM had JaCoCo's agent, which changes what is measured");
        }
    }

    /// Writes the result, then logs the checks, the baseline's coverage and the outcome, last.
    private void write(final Path gate, final RunSummary run, final RunRecords records) throws RunFailureException {
        Path directory;
        try {
            directory = Report.write(gate, run);
        } catch (final IOException e) {
            throw new RunFailureException(prefix() + "the result cannot be written: " + e, e);
        }
        Comparison.Result result = run.comparison();
        for (final Comparison.CaseResult measured : result.cases()) {
            measured.checks().stream().filter(check -> !check.verdict().equals(Comparison.FAILED))
                .forEach(check -> log.info(prefix() + measured.measured().id() + ": " + check.what() + ": "
                    + check.verdict()));
        }
        result.thresholds().stream().filter(check -> !check.verdict().equals(Comparison.FAILED))
            .forEach(check -> log.info(prefix() + check.caseId() + " " + check.metric() + ": " + check.what() + ": "
                + check.verdict()));
        result.tooNoisy().forEach(id -> log.warn(prefix() + "too noisy: " + id + ": its error is over its tolerance "
            + "or it has too few samples, so it was not compared"));
        coverage(run);
        result.failures().forEach(failure -> log.warn(prefix() + "failed (" + failure.type() + "): "
            + failure.message()));
        log.info(prefix() + "the result, report and CSV are in " + directory);
        records.finish(run);
        String line = prefix() + run.outcome().line();
        if (run.outcome().failed()) {
            log.warn(line);
        } else {
            log.info(line);
        }
    }

    private void coverage(final RunSummary run) {
        Comparison.Result result = run.comparison();
        String record = "mvn soliscode-performance:baseline -pl " + module.path()
            + " -Dsoliscode.performance.baseline=";
        if (!run.outcome().baselineFound()) {
            log.info(prefix() + "no baseline for host " + run.host().readableName() + ": no regression was checked; "
                + "record one from a passed full run on a clean tree with " + record + "record");
            return;
        }
        result.missing().forEach(id -> log.info(prefix() + "missing from the baseline: " + id + "; add it with "
            + record + "update"));
        result.stale().forEach(id -> log.info(prefix() + "stale in the baseline: " + id + "; remove it with "
            + record + "update"));
        result.changed().forEach(id -> log.info(prefix() + "changed from the baseline: " + id + " was measured under "
            + "other JVM options or another collector, so it was not compared; re-baseline it with " + record
            + "update"));
    }

    /// The runner's error message in the raw directory.
    static String error(final Path raw) {
        try {
            return Files.readString(raw.resolve(RunnerFiles.ERROR)).strip();
        } catch (final IOException e) {
            return "the runner wrote no error";
        }
    }

    private static void clear(final Path directory) throws IOException {
        if (Files.exists(directory)) {
            try (Stream<Path> files = Files.walk(directory)) {
                for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(file);
                }
            }
        }
        Files.createDirectories(directory);
    }

    private String prefix() {
        return prefix(module);
    }

    /// The prefix of every line the gate logs for the module.
    static String prefix(final Module module) {
        return "soliscode-performance: " + module.name() + ": ";
    }

    /// The run's key, where it is known before measuring, and its records.
    private record Keyed(Optional<HostKey> key, RunRecords records) {
    }

    /// The run's launches: their raw directories, the power read around them, whether the machine slept in one, and
    /// the CPU set they are pinned to.
    private static final class Launches {

        private final boolean polling;
        private final CpuSet cpuSet;
        private final List<Path> raws = new ArrayList<>();
        private final List<PowerReading> power = new ArrayList<>();
        private boolean slept;

        Launches(final boolean pollPower, final CpuSet set, final List<PowerReading> before) {
            this.polling = pollPower;
            this.cpuSet = set;
            power.addAll(before);
        }

        boolean polling() {
            return polling;
        }

        CpuSet cpuSet() {
            return cpuSet;
        }

        synchronized void add(final PowerReading reading) {
            power.add(reading);
        }

        synchronized void ended(final Path raw, final boolean sleptThrough) {
            raws.add(raw);
            slept |= sleptThrough;
        }

        synchronized List<Path> raws() {
            return List.copyOf(raws);
        }

        synchronized List<PowerReading> power() {
            return power.stream().sorted(Comparator.comparing(PowerReading::time)).toList();
        }

        synchronized boolean slept() {
            return slept;
        }
    }
}
