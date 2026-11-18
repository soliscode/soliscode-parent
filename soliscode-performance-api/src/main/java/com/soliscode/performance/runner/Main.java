package com.soliscode.performance.runner;

import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;

/// The runner's entry point, which the plugin starts in a JVM of its own on the module's test class path, with the
/// module's declared JVM options. Its one argument is the run's raw directory, which holds the plugin's
/// [RunnerFiles#REQUEST]. It plans every case first, so that a configuration error stops the run before anything is
/// measured; then runs each JMH benchmark with forks of its own and each scenario point in fresh JVMs, and writes
/// JMH's JSON, the scenarios' results and [RunnerFiles#DECLARATIONS] into the raw directory (design.md, sections 4
/// and 5.1). It writes no standard stream: JMH's output and its own errors go to files there. It exits with one of
/// [RunnerFiles]' codes.
public final class Main {

    private Main() {
    }

    /// Runs the request in the given raw directory and exits with the run's status.
    ///
    /// @param args the raw directory
    public static void main(final String[] args) {
        System.exit(args.length == 1 ? run(Path.of(args[0])) : RunnerFiles.EXIT_CONFIGURATION);
    }

    static int run(final Path raw) {
        try {
            measure(raw, RunRequest.load(raw.resolve(RunnerFiles.REQUEST)));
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

    private static void measure(final Path raw, final RunRequest request)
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
        List<Map<String, Object>> benchmarkDeclarations = new ArrayList<>();
        for (int i = 0; i < benchmarks.size(); i++) {
            benchmarkDeclarations.add(runBenchmark(raw, benchmarks.get(i), i));
        }
        ScenarioRunner runner = new ScenarioRunner(request, raw);
        List<Map<String, Object>> scenarioDeclarations = new ArrayList<>();
        for (int i = 0; i < scenarios.size(); i++) {
            scenarioDeclarations.add(scenarios.get(i).declaration(runner.run(scenarios.get(i), i)));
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

    private static Map<String, Object> runBenchmark(final Path raw, final PlannedBenchmark benchmark, final int index)
        throws MeasurementException {
        String result = "jmh-" + index + ".json";
        try {
            new Runner(benchmark.options(raw.resolve(result), raw.resolve("jmh-" + index + ".log")).build()).run();
        } catch (final RunnerException e) {
            throw new MeasurementException("the benchmark " + benchmark.name() + " failed: " + e.getMessage()
                + "; JMH's output is in " + raw.resolve("jmh-" + index + ".log"), e);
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
}
