/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.soliscode.performance.runner.RunRequest;
import com.soliscode.performance.runner.RunnerFiles;

/// One module's A/B comparison, the `compare` goal: plans the cases and checks both configurations, runs them
/// interleaved, A B A B, over N rounds, each launch under one configuration, tolerates and reports a launch that does
/// not complete, compares B's medians with A's by the rules per kind, and writes the report and its JSON under
/// `target/soliscode-performance/compare/<id>/` (design.md, sections 10 and 12.6). It writes no run record, no
/// baseline and no gate result, and waits for no quiet machine.
final class ModuleCompare {

    /// The comparisons' directory, in the gate's.
    static final String DIRECTORY = "compare";

    private static final SecureRandom RANDOM = new SecureRandom();

    private static final DateTimeFormatter START = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
        .withZone(ZoneOffset.UTC);

    private static final ObjectMapper JSON = new ObjectMapper();


    private final Module module;
    private final Map<String, String> configurations;
    private final Map<String, String> comparisonRules;
    private final LogSink log;
    private final Launcher launcher;
    private final Path java;
    private final Machine machine;
    private final Selection selection;

    ModuleCompare(final Module target, final Map<String, String> declared, final Map<String, String> rules,
                  final LogSink sink, final Launcher process, final Path javaExecutable, final Machine host,
                  final Selection selected) {
        this.selection = selected;
        this.module = target;
        // kept as Maven gives them, an empty element's null value included, for the checks to refuse by name
        this.configurations = Collections.unmodifiableMap(new HashMap<>(declared));
        this.comparisonRules = Collections.unmodifiableMap(new HashMap<>(rules));
        this.log = sink;
        this.launcher = process;
        this.java = javaExecutable;
        this.machine = host;
    }

    /// Runs the comparison, and returns it; empty for a module the gate does not run on.
    Optional<CompareSummary> run() throws GateException, RunFailureException {
        try {
            return compare();
        } catch (final GateException e) {
            String message = String.valueOf(e.getMessage());
            throw message.startsWith(prefix()) ? e : new GateException(prefix() + "configuration error: " + message);
        }
    }

    private Optional<CompareSummary> compare() throws GateException, RunFailureException {
        CompareProperties properties = CompareProperties.read(module.commandLine(), module.jvm());
        if (!Files.exists(module.basedir().resolve(ModuleRun.MARKER))) {
            log.info(prefix() + "no " + ModuleRun.MARKER + " file, so the gate does not run on this module");
            return Optional.empty();
        }
        if (selection == Selection.NOT_SELECTED) {
            log.info(prefix() + "not selected with -pl, so it is not compared");
            return Optional.empty();
        }
        if (selection == Selection.ALL && properties.neitherIn(configurations.keySet())) {
            log.info(prefix() + "its <configurations> declare neither " + properties.a() + " nor " + properties.b()
                + ", so it is not compared");
            return Optional.empty();
        }
        checkIds();
        properties.requireIn(configurations.keySet());
        ModuleRun.refuseOldClasses(module);
        ComparisonRules rules = ComparisonRules.of(comparisonRules, module.tolerances());
        CpuSet cpuSet = CpuSet.of(module.cpuSet(), machine.host());
        cpuSet.why().ifPresent(why -> log.warn(prefix() + "the cpuSet " + cpuSet.configured().orElseThrow()
            + " is not applied: " + why + "; the comparison is keyed cpu.set=" + CpuSet.NONE));
        for (final String stale : module.staleModules()) {
            log.warn(prefix() + "stale module " + stale + ": its classes are not this build's, so what is compared is "
                + "not the commit's code: run with -am");
        }
        Instant start = Instant.now();
        String id = properties.a() + "-vs-" + properties.b() + "-" + START.format(start) + "-"
            + HexFormat.of().toHexDigits((short) RANDOM.nextInt());
        Path directory = module.buildDirectory().resolve(ModuleRun.GATE).resolve(DIRECTORY).resolve(id);
        String classpath = ModuleRun.classpath(module);
        String classA = configurations.getOrDefault(properties.a(), "");
        String classB = configurations.getOrDefault(properties.b(), "");
        Map<String, String> named = new TreeMap<>(Map.of(properties.a(), classA, properties.b(), classB));
        Path plan = directory.resolve("raw-plan");
        RunRequest planned = new RunRequest(classpath, properties.include(), module.defaults(), properties.overrides(),
            module.jvmOptions(), module.outputs(), named, Optional.empty());
        ModuleRun.exitStatus(module, ModuleRun.start(module, java, launcher, plan, planned, List.of("plan"),
            cpuSet.prefix()), plan);
        HostKey.RunnerJvm runner = HostKey.RunnerJvm.read(plan.resolve(RunnerFiles.RUNNER), prefix());
        Map<String, Map<String, String>> factors = factors(plan.resolve(RunnerFiles.PLAN));
        Configuration a = configuration(properties.a(), classA, factors, runner, cpuSet);
        Configuration b = configuration(properties.b(), classB, factors, runner, cpuSet);
        List<Configuration> runs = List.of(a, b);
        log.info(prefix() + "comparing " + properties.b() + " with " + properties.a() + " over " + properties.runs()
            + " rounds, A B A B");
        Optional<String> ended = Optional.empty();
        try (Machine.Keeping awake = machine.awake().start()) {
            rounds:
            for (int round = 1; round <= properties.runs(); round++) {
                for (final Configuration configuration : runs) {
                    Launch launch = launch(directory, classpath, properties, configuration, round, cpuSet);
                    configuration.runs().add(launch);
                    if (!launch.stopped()) {
                        ended = Optional.of("round " + round + ": " + configuration.id() + " did not end cleanly ("
                            + launch.error().orElse("no stop that succeeded, or a freeze or resume that failed")
                            + "), so a later launch would run beside what it did not stop or left frozen, or fail "
                            + "the same way");
                        log.warn(prefix() + "the comparison ends early: " + ended.get());
                        break rounds;
                    }
                }
            }
        }
        AbComparison.Result result = AbComparison.compare(a.completed(), b.completed(), rules);
        CompareSummary summary = new CompareSummary(id, start, Instant.now(), module.name(), module.plugin(),
            properties, rules, runs, result, ended);
        write(directory, summary);
        return Optional.of(summary);
    }

    /// One configuration, keyed by the module's host factors with its own over them.
    private Configuration configuration(final String id, final String className,
                                        final Map<String, Map<String, String>> factors,
                                        final HostKey.RunnerJvm runner, final CpuSet cpuSet) {
        Map<String, String> project = new TreeMap<>(module.hostFactors());
        project.putAll(factors.getOrDefault(id, Map.of()));
        return new Configuration(id, className, HostKey.real(machine.host(), runner, module.jvmOptions(), project,
            cpuSet), new ArrayList<>());
    }

    /// Refuses an id that is not a name of `[A-Za-z][A-Za-z0-9_]*`, two that are equal ignoring case (their directories
    /// would be one on a case-insensitive file system), and one with no class.
    private void checkIds() throws GateException {
        Map<String, String> folded = new TreeMap<>();
        for (final Map.Entry<String, String> entry : new TreeMap<>(configurations).entrySet()) {
            String configuration = entry.getKey();
            if (!CompareProperties.ID.matcher(configuration).matches()) {
                throw new GateException("the module's <configurations> has the id " + configuration + ", which does "
                    + "not match " + CompareProperties.ID);
            }
            String other = folded.put(configuration.toLowerCase(Locale.ROOT), configuration);
            if (other != null) {
                throw new GateException("the module's <configurations> has the ids " + other + " and " + configuration
                    + ", equal ignoring case, whose directories would be one on a case-insensitive file system");
            }
            if (entry.getValue() == null || entry.getValue().isBlank()) {
                throw new GateException("the module's <configurations> gives " + configuration + " no class");
            }
        }
    }

    /// One launch under one configuration: its measured cases, or the error that kept it from completing.
    private Launch launch(final Path directory, final String classpath, final CompareProperties properties,
                          final Configuration configuration, final int round, final CpuSet cpuSet)
        throws GateException, RunFailureException {
        Path raw = directory.resolve("raw-" + configuration.id() + "-" + round);
        RunRequest request = new RunRequest(classpath, properties.include(), module.defaults(), properties.overrides(),
            module.jvmOptions(), module.outputs(), Map.of(configuration.id(), configuration.className()),
            Optional.of(directory.resolve("scratch").resolve(configuration.id()).toString()));
        List<String> prefix = new ArrayList<>(machine.awake().prefix(module.name()));
        prefix.addAll(cpuSet.prefix());
        log.info(prefix() + "round " + round + ": " + configuration.id());
        int exit;
        try {
            exit = ModuleRun.start(module, java, launcher, raw, request, List.of(), prefix);
        } catch (final RunFailureException e) {
            if (Thread.currentThread().isInterrupted()) {
                // the build was cancelled: the launcher killed the runner, and the goal ends as interrupted
                throw e;
            }
            // a runner that could not be started (a process limit): reported, and the comparison ends with the
            // rounds it has, since a later launch would most likely fail the same way
            return incomplete(configuration, round, String.valueOf(e.getMessage()), MissingNode.getInstance(), false);
        }
        if (exit == RunnerFiles.EXIT_CONFIGURATION) {
            ModuleRun.exitStatus(module, exit, raw);
        }
        JsonNode calls = calls(raw);
        boolean stopped = stopped(calls);
        if (exit != RunnerFiles.EXIT_MEASURED) {
            return incomplete(configuration, round, "exit " + exit + ": " + ModuleRun.error(raw) + "; the runner's "
                + "output is in " + raw.resolve(RunnerFiles.RUNNER_LOG), calls, stopped);
        }
        if (!stopped) {
            return incomplete(configuration, round, "its configuration's stop did not succeed, or a freeze or resume "
                + "failed",
                calls, false);
        }
        try {
            return new Launch(round, Optional.of(RawOutput.read(raw).cases()), Optional.empty(), calls, true);
        } catch (final RunFailureException | GateException e) {
            return incomplete(configuration, round, "its output cannot be read: " + e.getMessage(), calls, true);
        }
    }

    private Launch incomplete(final Configuration configuration, final int round, final String error,
                              final JsonNode calls, final boolean stopped) {
        log.warn(prefix() + "round " + round + ": " + configuration.id() + " did not complete, so it is left out of "
            + "the medians: " + error);
        return new Launch(round, Optional.empty(), Optional.of(error), calls, stopped);
    }

    /// The calls the launch's runner made to its configuration, from its `calls.json`; none where it wrote none (a
    /// crash, a kill).
    static JsonNode calls(final Path raw) {
        try {
            return JSON.readTree(raw.resolve(RunnerFiles.CALLS).toFile()).path("calls");
        } catch (final IOException e) {
            return MissingNode.getInstance();
        }
    }

    /// Whether the calls show a `stop` that succeeded, the last `stop` entry with no error, and no `freeze` or
    /// `resume` that failed, which may leave what it acts on changed in part, or frozen.
    static boolean stopped(final JsonNode calls) {
        boolean stopped = false;
        for (final JsonNode call : calls) {
            String name = call.path("call").asText();
            if ("stop".equals(name)) {
                stopped = !call.has("error");
            } else if (("freeze".equals(name) || "resume".equals(name)) && call.has("error")) {
                return false;
            }
        }
        return stopped;
    }

    /// Each configuration's host factors, from the plan.
    private Map<String, Map<String, String>> factors(final Path plan) throws RunFailureException {
        Map<String, Map<String, String>> factors = new TreeMap<>();
        try {
            for (final JsonNode configuration : JSON.readTree(plan.toFile()).path("configurations")) {
                Map<String, String> own = new TreeMap<>();
                configuration.path("hostFactors").properties().forEach(entry -> own.put(entry.getKey(),
                    entry.getValue().asText()));
                factors.put(configuration.path("id").asText(), own);
            }
        } catch (final IOException e) {
            throw new RunFailureException(prefix() + "the runner's plan cannot be read: " + e, e);
        }
        return factors;
    }

    /// Writes the report and its JSON, then logs each metric's verdict and the comparison's, last.
    private void write(final Path directory, final CompareSummary summary) throws RunFailureException {
        try {
            CompareReport.write(directory, summary);
        } catch (final IOException e) {
            throw new RunFailureException(prefix() + "the comparison's report cannot be written: " + e, e);
        }
        for (final Configuration configuration : summary.configurations()) {
            log.info(prefix() + configuration.id() + ": host key " + configuration.key().readableName() + ", "
                + configuration.completed().size() + " of " + configuration.runs().size() + " runs completed");
        }
        for (final AbComparison.MetricResult metric : summary.result().metrics()) {
            log.info(prefix() + metric.caseId() + " (" + metric.caseKind() + ") " + metric.metric() + ": "
                + summary.properties().a() + " "
                + Report.number(metric.medianA()) + ", " + summary.properties().b() + " "
                + Report.number(metric.medianB()) + " " + metric.unit()
                + (metric.limit().isPresent() ? ", limit " + Report.number(metric.limit().getAsDouble()) : "")
                + ": " + metric.verdict());
        }
        log.info(prefix() + "the comparison's report and JSON are in " + directory);
        String line = prefix() + summary.line();
        if (summary.result().verdict().equals(AbComparison.PASSED)) {
            log.info(line);
        } else {
            log.warn(line);
        }
    }

    private String prefix() {
        return ModuleRun.prefix(module);
    }

    /// One launch of a configuration.
    ///
    /// @param round its round, from 1
    /// @param cases what it measured, if it completed
    /// @param error why it did not, if it did not
    /// @param calls the calls its runner made to the configuration
    /// @param stopped whether they show a `stop` that succeeded
    record Launch(int round, Optional<List<MeasuredCase>> cases, Optional<String> error, JsonNode calls,
                  boolean stopped) {
    }

    /// One configuration of the comparison, and its launches.
    ///
    /// @param key its host key, the module's with the configuration's own factors
    record Configuration(String id, String className, HostKey key, List<Launch> runs) {

        /// The cases of each completed launch, in round order.
        List<List<MeasuredCase>> completed() {
            return runs.stream().flatMap(launch -> launch.cases().stream()).toList();
        }
    }
}
