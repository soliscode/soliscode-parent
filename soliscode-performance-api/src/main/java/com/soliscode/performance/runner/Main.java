/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.io.PrintStream;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.format.OutputFormatFactory;
import org.openjdk.jmh.runner.options.VerboseMode;

/// The runner's entry point, which the plugin starts in a JVM of its own on the module's test class path, with the
/// module's declared JVM options. Its one argument is the run's raw directory, which holds the plugin's
/// [RunnerFiles#REQUEST]. It plans every case first, so that a configuration error stops the run before anything is
/// measured; then runs each JMH benchmark with forks of its own and each scenario point in fresh JVMs, and writes
/// JMH's JSON, the scenarios' results and [RunnerFiles#DECLARATIONS] into the raw directory (design.md, sections 4
/// and 5.1), with the machine's load over the run, which its [Sampler] measures, in [RunnerFiles#LOAD] (8.2, 12.4).
/// With a first argument `plan`, before the raw directory, it plans every case and writes [RunnerFiles#PLAN], each
/// one's estimated time, and each comparison configuration the request names, checked (design.md, section 12.6),
/// measuring nothing; with `describe`, it writes its own JVM into [RunnerFiles#RUNNER] in the
/// directory and reads no request (section 12.4). It writes no standard stream: JMH's output and its own errors go
/// to files there. It exits with one of [RunnerFiles]' codes.
public final class Main {

    private Main() {
    }

    /// Runs the request in the given raw directory, plans it or describes the runner's JVM, and exits with the
    /// status.
    ///
    /// @param args the raw directory, after `plan` or `describe` for those
    public static void main(final String[] args) {
        System.exit(run(args));
    }

    static int run(final String[] args) {
        if (args.length == 1) {
            return run(Path.of(args[0]), Mode.MEASURE);
        }
        if (args.length == 2 && args[0].equals("plan")) {
            return run(Path.of(args[1]), Mode.PLAN);
        }
        if (args.length == 2 && args[0].equals("describe")) {
            return run(Path.of(args[1]), Mode.DESCRIBE);
        }
        return RunnerFiles.EXIT_CONFIGURATION;
    }

    static int run(final Path raw) {
        return run(raw, Mode.MEASURE);
    }

    private static int run(final Path raw, final Mode mode) {
        try {
            if (mode != Mode.MEASURE) {
                // the plan launch's JVM too, so that the plugin has the run's key before it measures anything, for
                // its pending run record (design.md, section 12.5)
                Files.writeString(raw.resolve(RunnerFiles.RUNNER), Json.write(runnerJvm()));
            }
            if (mode != Mode.DESCRIBE) {
                measure(raw, RunRequest.load(raw.resolve(RunnerFiles.REQUEST)), mode == Mode.PLAN);
            }
            return RunnerFiles.EXIT_MEASURED;
        } catch (final ConfigurationException e) {
            return error(raw, String.valueOf(e.getMessage()), RunnerFiles.EXIT_CONFIGURATION);
        } catch (final MeasurementException | IOException e) {
            return error(raw, String.valueOf(e.getMessage()), RunnerFiles.EXIT_FAILURE);
        } catch (final RuntimeException e) {
            // JMH's or a scenario's own failure, which would otherwise end the runner with no error written
            return error(raw, "the runner failed: " + e, RunnerFiles.EXIT_FAILURE);
        }
    }

    private static void measure(final Path raw, final RunRequest request, final boolean planOnly)
        throws ConfigurationException, MeasurementException, IOException {
        ClassLoader loader = Main.class.getClassLoader();
        Predicate<String> include = include(request);
        BenchmarkPlanner planner = new BenchmarkPlanner(JmhSettings.parse(request.defaults(), "the module's defaults"),
            JmhSettings.parse(request.overrides(), "the command line's overrides"), request.jvmOptions(), loader);
        List<Path> outputs = request.moduleOutputs().stream().map(Path::of).toList();
        List<PlannedBenchmark> benchmarks = planner.plan(BenchmarkPlanner.listed(outputs), include);
        List<PlannedScenario> scenarios = ScenarioRunner.plan(loader, include, outputs);
        if (benchmarks.isEmpty() && scenarios.isEmpty()) {
            throw new ConfigurationException("the module has .performance, but "
                + request.include().map(expression -> "no JMH benchmark or scenario matches " + expression)
                    .orElse("no JMH benchmark in its test sources and no scenario in its "
                        + "META-INF/services/com.soliscode.performance.PerformanceScenario"));
        }
        if (planOnly) {
            Files.writeString(raw.resolve(RunnerFiles.PLAN), Json.write(plan(benchmarks, scenarios,
                Configured.declarations(loader, request.configurations()))));
            return;
        }
        Optional<Configured> configured = Configured.single(loader, request.configurations());
        Measurements measurements = configured.map(Measurements.class::cast).orElse(Measurements.NONE);
        List<Map<String, Object>> benchmarkDeclarations = new ArrayList<>();
        List<Map<String, Object>> scenarioDeclarations = new ArrayList<>();
        Path scratch = request.scratch().map(Path::of).orElse(raw.resolve("scratch"));
        List<String> properties = configured.map(configuration -> configuration.systemProperties(scratch))
            .orElse(List.of());
        Measurements.Measurement cases = () -> {
            for (int i = 0; i < benchmarks.size(); i++) {
                benchmarkDeclarations.add(runBenchmark(raw, benchmarks.get(i), i, configured.isPresent(), measurements,
                    properties));
            }
            ScenarioRunner runner = new ScenarioRunner(request, raw, measurements, properties);
            for (int i = 0; i < scenarios.size(); i++) {
                scenarioDeclarations.add(scenarios.get(i).declaration(runner.run(scenarios.get(i), i)));
            }
        };
        if (configured.isPresent()) {
            // started before the cases and stopped after them, whatever happened; no sampler, whose samples a
            // comparison never reads, adds its load (design.md, section 12.6)
            configured.get().around(scratch, raw.resolve(RunnerFiles.CALLS), cases);
        } else {
            Sampler sampler = new Sampler(ProcessTable.forThisOs(), Sampler.INTERVAL);
            sampler.start();
            try {
                cases.run();
            } finally {
                // the last sample, after every fork and scenario JVM is reaped, then the windows (design.md, 12.4)
                sampler.stop();
                Files.writeString(raw.resolve(RunnerFiles.LOAD), Json.write(sampler.json()));
            }
        }
        Map<String, Object> declarations = new LinkedHashMap<>();
        declarations.put("format", 1);
        declarations.put("include", request.include());
        declarations.put("overrides", new TreeMap<>(request.overrides()));
        declarations.put("jvmOptions", request.jvmOptions());
        declarations.put("runner", runnerJvm());
        declarations.put("benchmarks", benchmarkDeclarations);
        declarations.put("scenarios", scenarioDeclarations);
        Files.writeString(raw.resolve(RunnerFiles.DECLARATIONS), Json.write(declarations));
    }

    /// Each benchmark's and scenario's estimated time, for the plugin's warning (design.md, sections 8.3 and 12.4).
    private static Map<String, Object> plan(final List<PlannedBenchmark> benchmarks,
                                            final List<PlannedScenario> scenarios,
                                            final List<Map<String, Object>> configurations) {
        List<Map<String, Object>> estimates = new ArrayList<>();
        for (final PlannedBenchmark benchmark : benchmarks) {
            estimates.add(estimate(benchmark.name(), benchmark.modes().size() * benchmark.points(),
                benchmark.estimateSeconds()));
        }
        for (final PlannedScenario scenario : scenarios) {
            estimates.add(estimate(scenario.name(), scenario.points().size(), scenario.estimateSeconds()));
        }
        Map<String, Object> plan = new LinkedHashMap<>();
        plan.put("format", 1);
        plan.put("estimates", estimates);
        plan.put("configurations", configurations);
        return plan;
    }

    private static Map<String, Object> estimate(final String name, final int cases, final double seconds) {
        Map<String, Object> estimate = new LinkedHashMap<>();
        estimate.put("name", name);
        estimate.put("cases", cases);
        estimate.put("seconds", seconds);
        return estimate;
    }

    private static Predicate<String> include(final RunRequest request) throws ConfigurationException {
        if (request.include().isEmpty()) {
            return name -> true;
        }
        try {
            Pattern pattern = Pattern.compile(request.include().get());
            return name -> pattern.matcher(name).find();
        } catch (final PatternSyntaxException e) {
            throw new ConfigurationException("soliscode.performance.include is not a regular expression: "
                + e.getMessage());
        }
    }

    private static Map<String, Object> runBenchmark(final Path raw, final PlannedBenchmark benchmark, final int index,
                                                    final boolean compared, final Measurements measurements,
                                                    final List<String> properties)
        throws MeasurementException {
        String result = "jmh-" + index + ".json";
        Path log = raw.resolve("jmh-" + index + ".log");
        try {
            if (!compared) {
                new Runner(benchmark.options(raw.resolve(result), log).build()).run();
            } else {
                // a comparison's launch: each fork's measurement phase under the freeze schedule (design.md, 12.6)
                try (PrintStream output = new PrintStream(Files.newOutputStream(log), true, StandardCharsets.UTF_8)) {
                    MeasuredFormat format = new MeasuredFormat(OutputFormatFactory.createFormatInstance(output,
                        VerboseMode.NORMAL), measurements);
                    try {
                        new Runner(benchmark.options(raw.resolve(result), log, properties).build(), format).run();
                    } finally {
                        // a failed fork ends Runner.run at its exit, before JMH starts another (shouldFailOnError):
                        // its open measurement is ended here, resumed if frozen, before anything else runs
                        format.endOpen();
                    }
                    try {
                        format.finish();
                    } catch (final MeasurementException e) {
                        throw new MeasurementException("the benchmark " + benchmark.name() + " failed: "
                            + e.getMessage() + "; JMH's output is in " + log, e);
                    }
                }
            }
        } catch (final RunnerException | IOException e) {
            throw new MeasurementException("the benchmark " + benchmark.name() + " failed: " + e.getMessage()
                + "; JMH's output is in " + log, e);
        }
        return benchmark.declaration(result);
    }

    /// The runner's own JVM: what the host key's JVM factors and the coverage agent's check read (design.md, 4.4).
    private static Map<String, Object> runnerJvm() {
        List<String> arguments = ManagementFactory.getRuntimeMXBean().getInputArguments();
        Map<String, Object> jvm = new LinkedHashMap<>();
        jvm.put("vendor", System.getProperty("java.vendor", "unknown"));
        jvm.put("version", System.getProperty("java.version", "unknown"));
        jvm.put("feature", Runtime.version().feature());
        jvm.put("inputArguments", arguments);
        jvm.put("coverageAgent", arguments.stream().anyMatch(Main::isCoverageAgent));
        jvm.put("garbageCollectors", ManagementFactory.getGarbageCollectorMXBeans().stream()
            .map(GarbageCollectorMXBean::getName).toList());
        return jvm;
    }

    /// Returns whether a JVM argument starts JaCoCo's agent, which changes what a run measures (design.md, 4.4).
    ///
    /// @param argument one JVM argument
    /// @return whether it is a `-javaagent` naming JaCoCo
    public static boolean isCoverageAgent(final String argument) {
        return argument.startsWith("-javaagent:") && argument.toLowerCase(Locale.ROOT).contains("jacoco");
    }

    private static int error(final Path raw, final String message, final int exit) {
        try {
            Files.writeString(raw.resolve(RunnerFiles.ERROR), message + "\n");
        } catch (final IOException e) {
            return RunnerFiles.EXIT_FAILURE;
        }
        return exit;
    }

    /// What the runner is asked to do.
    private enum Mode {
        MEASURE, PLAN, DESCRIBE
    }
}
