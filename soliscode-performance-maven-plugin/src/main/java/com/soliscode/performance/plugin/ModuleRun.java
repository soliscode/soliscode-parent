package com.soliscode.performance.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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

    private static final DateTimeFormatter RUN_ID = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT)
        .withZone(ZoneOffset.UTC);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Module module;
    private final LogSink log;
    private final Launcher launcher;
    private final Path java;
    private final List<FixtureSource> sources;

    ModuleRun(final Module target, final LogSink sink, final Launcher process, final Path javaExecutable,
              final List<FixtureSource> fixtureSources) {
        this.module = target;
        this.log = sink;
        this.launcher = process;
        this.java = javaExecutable;
        this.sources = List.copyOf(fixtureSources);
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
        refuseOldClasses();
        Tolerances tolerances = Tolerances.module(module.tolerances());
        Fixtures fixtures = fixtures(properties.fixtures());
        if (!properties.fixtures().isEmpty()) {
            log.warn(prefix() + "this run reads the fixtures " + properties.fixtures().keySet() + " in place of the "
                + "real host, machine or runner, so it is not a real run, and its result says so");
        }
        for (final String stale : module.staleModules()) {
            log.warn(prefix() + "stale module " + stale + ": its classes are not this build's, so what is measured is "
                + "not the commit's code: run with -am");
        }
        Optional<MachineReading> before = fixtures.machine().isPresent() ? Optional.empty()
            : Optional.of(MachineState.before());
        TreeState tree = TreeState.of(module.basedir());
        Instant start = Instant.now();
        Path gate = module.buildDirectory().resolve(GATE);
        Launcher first = fixtures.raw().map(raw -> fixtureLauncher(raw, false)).orElse(launcher);
        RawOutput output = launch(first, gate.resolve("raw"), properties.include(), properties.overrides());
        report(gate.resolve("raw"), output);
        HostKey host = fixtures.hostFactors().map(HostKey::new)
            .orElseGet(() -> HostKey.real(output.runner(), module.jvmOptions(), module.hostFactors()));
        Path baselineFile = Baseline.file(module.basedir(), host.readableName());
        Optional<Baseline> baseline = Baseline.read(baselineFile);
        List<String> used = List.copyOf(properties.fixtures().keySet());
        refuseFixtureBaseline(baseline, module.basedir().relativize(baselineFile), used);
        refuseOtherHost(baseline, module.basedir().relativize(baselineFile), host);
        MachineState machine = fixtures.machine().map(MachineState::new)
            .orElseGet(() -> MachineState.real(before.orElseThrow()));
        List<String> causes = causes(machine, tree, properties, output);
        boolean full = properties.include().isEmpty();
        Comparison comparison = new Comparison(new Comparison.Inputs(output.cases(), baseline,
            module.basedir().relativize(baselineFile), tolerances, Threshold.read(module.basedir()),
            host.readableName(), causes.isEmpty(), full, module.path()));
        Map<String, MeasuredCase> remeasured = remeasure(comparison.regressed(), gate, fixtures, properties);
        if (!tree.sameCommitAndState(TreeState.of(module.basedir()))) {
            throw new RunFailureException(prefix() + "the working copy changed while the run measured it, so what was "
                + "measured is neither the tree it started on nor the one it ended on: run again on a tree left alone");
        }
        Comparison.Result result = comparison.compare(remeasured);
        Outcome outcome = Outcome.of(result, causes, baseline.isPresent(), full);
        String id = RUN_ID.format(start) + "-" + HexFormat.of().toHexDigits((short) RANDOM.nextInt());
        RunSummary summary = new RunSummary(id, start, Instant.now(), module.name(), module.path(), module.plugin(),
            full, properties.include(), properties.overrides(), used, tree, host, machine, output.jmh(),
            module.basedir().relativize(baselineFile), result, outcome);
        write(gate, summary);
        return Optional.of(outcome);
    }

    private void refuseOldClasses() throws GateException {
        if (module.compileSkipped()) {
            throw new GateException(prefix() + "a compile is skipped (maven.test.skip, maven.main.skip, or the "
                + "compiler's skip or skipMain), so the run would measure the classes an earlier build left: remove it "
                + "(-DskipTests, which compiles them, is fine)");
        }
        if (module.ownClassesStale()) {
            throw new GateException(prefix() + "the module's classes are older than its sources, so a compile was "
                + "skipped and the run would measure an earlier build's code: run without maven.main.skip or a "
                + "compile's <skip>");
        }
    }

    /// The fixtures the properties name, through the fixtures jar alone; none without a property.
    private Fixtures fixtures(final Map<String, String> named) throws GateException {
        if (named.isEmpty()) {
            return new Fixtures(Optional.empty(), Optional.empty(), Optional.empty());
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

    /// The causes a run is not checked for, but too-noisy cases (design.md, section 6.4).
    private List<String> causes(final MachineState machine, final TreeState tree,
                                final PerformanceProperties properties, final RawOutput output) {
        List<String> causes = new ArrayList<>();
        if (machine.noisy()) {
            causes.add("noisy machine");
        }
        if (machine.unmeasured()) {
            causes.add("load not measured");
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
                                                final Fixtures fixtures, final PerformanceProperties properties)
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
                Optional.of("^" + Pattern.quote(name) + "$"), properties.overrides());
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
                             final Map<String, String> overrides) throws GateException, RunFailureException {
        RunRequest request = new RunRequest(classpath(), include, module.defaults(), overrides, module.jvmOptions(),
            module.outputs());
        int exit = start(process, raw, request);
        if (exit == RunnerFiles.EXIT_CONFIGURATION) {
            throw new GateException(prefix() + "configuration error: " + error(raw));
        }
        if (exit != RunnerFiles.EXIT_MEASURED) {
            throw new RunFailureException(prefix() + "the run failed (exit " + exit + "): " + error(raw)
                + "; the runner's output is in " + raw.resolve(RunnerFiles.RUNNER_LOG));
        }
        return RawOutput.read(raw);
    }

    private String classpath() throws GateException {
        if (module.testClasspath().stream().noneMatch(ModuleRun::isApi)) {
            throw new GateException(prefix() + "the module's test class path has no " + API + ": the parent's "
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

    private int start(final Launcher process, final Path raw, final RunRequest request) throws RunFailureException {
        List<String> command = new ArrayList<>();
        command.add(java.toString());
        command.addAll(module.jvmOptions());
        command.add("-cp");
        command.add(request.classpath());
        command.add(Main.class.getName());
        command.add(raw.toString());
        try {
            clear(raw);
            request.store(raw.resolve(RunnerFiles.REQUEST));
            return process.run(command, raw.resolve(RunnerFiles.RUNNER_LOG));
        } catch (final IOException e) {
            throw new RunFailureException(prefix() + "the runner could not be started: " + e, e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RunFailureException(prefix() + "the run was interrupted", e);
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
    private void write(final Path gate, final RunSummary run) throws RunFailureException {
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
            + "other JVM options, so it was not compared; re-baseline it with " + record + "update"));
    }

    private static String error(final Path raw) {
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
        return "soliscode-performance: " + module.name() + ": ";
    }
}
