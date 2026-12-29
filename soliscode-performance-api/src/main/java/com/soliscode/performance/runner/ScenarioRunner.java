/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.Predicate;

import com.soliscode.performance.PerformanceScenario;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/// Finds a module's scenarios and runs each point of each, every repeat in a fresh JVM of its own, on the module's
/// test class path with its declared JVM options (design.md, section 4.3).
final class ScenarioRunner {

    private static final String SERVICES = "META-INF/services/" + PerformanceScenario.class.getName();

    private final RunRequest request;
    private final Path raw;
    private final Measurements measurements;
    private final List<String> properties;

    ScenarioRunner(final RunRequest runRequest, final Path rawDirectory) {
        this(runRequest, rawDirectory, Measurements.NONE, List.of());
    }

    /// A runner whose every repeat is one measurement under the given schedule, its JVM given the system properties
    /// after the module's options (design.md, section 12.6).
    ScenarioRunner(final RunRequest runRequest, final Path rawDirectory, final Measurements around,
                   final List<String> systemProperties) {
        this.request = runRequest;
        this.raw = rawDirectory;
        this.measurements = around;
        this.properties = List.copyOf(systemProperties);
    }

    /// Finds the scenarios the module lists in its own `META-INF/services` file, in its output directories, whose
    /// name the filter accepts, and refuses one that cannot be loaded or planned. A dependency's list is never read,
    /// so a scenario a dependency registers, or a provider of its that cannot be loaded, is not the module's concern.
    static List<PlannedScenario> plan(final ClassLoader loader, final Predicate<String> include,
                                      final List<Path> moduleOutputs) throws ConfigurationException {
        List<PlannedScenario> planned = new ArrayList<>();
        Map<String, String> names = new HashMap<>();
        for (final String className : listed(moduleOutputs)) {
            PerformanceScenario scenario = instantiate(loader, className);
            String earlier = names.putIfAbsent(scenario.name(), className);
            if (earlier != null) {
                throw new ConfigurationException("the scenarios " + earlier + " and " + className + " are both named "
                    + scenario.name() + ": a scenario's name is unique in the module, since its cases are named by it");
            }
            if (include.test(scenario.name())) {
                planned.add(plan(scenario));
            }
        }
        return planned;
    }

    private static List<String> listed(final List<Path> moduleOutputs) throws ConfigurationException {
        List<String> classes = new ArrayList<>();
        for (final Path output : moduleOutputs) {
            Path services = output.resolve(SERVICES);
            if (Files.isRegularFile(services)) {
                try {
                    for (final String line : Files.readAllLines(services, StandardCharsets.UTF_8)) {
                        String name = line.replaceFirst("#.*", "").strip();
                        if (!name.isEmpty() && !classes.contains(name)) {
                            classes.add(name);
                        }
                    }
                } catch (final IOException e) {
                    throw new ConfigurationException("the module's " + services + " cannot be read: " + e.getMessage());
                }
            }
        }
        return classes;
    }

    private static PerformanceScenario instantiate(final ClassLoader loader, final String className)
        throws ConfigurationException {
        try {
            return Class.forName(className, true, loader).asSubclass(PerformanceScenario.class).getConstructor()
                .newInstance();
        } catch (final ReflectiveOperationException | ClassCastException | LinkageError e) {
            throw new ConfigurationException("the scenario " + className + ", listed in the module's " + SERVICES
                + ", cannot be loaded: " + e);
        }
    }

    private static PlannedScenario plan(final PerformanceScenario scenario) throws ConfigurationException {
        String name = scenario.name();
        if (scenario.repeats() < PerformanceScenario.MINIMUM_REPEATS) {
            throw new ConfigurationException("the scenario " + name + " repeats each point " + scenario.repeats()
                + " times, fewer than the " + PerformanceScenario.MINIMUM_REPEATS + " its error needs");
        }
        List<Map<String, String>> points = scenario.points();
        if (points.isEmpty()) {
            throw new ConfigurationException("the scenario " + name + " has no point: a scenario without parameters "
                + "has one empty point");
        }
        if (Set.copyOf(points).size() != points.size()) {
            throw new ConfigurationException("the scenario " + name + " lists a point twice, " + points
                + ": each point is one case, named by its parameters");
        }
        List<Long> estimates = points.stream().map(point -> scenario.estimate(point).toMillis()).toList();
        return new PlannedScenario(scenario.getClass().getName(), name, scenario.repeats(), points, estimates);
    }

    /// Runs every repeat of every point, and returns each point's result files, by the scenario's index.
    List<List<String>> run(final PlannedScenario scenario, final int index) throws MeasurementException {
        List<List<String>> results = new ArrayList<>();
        for (int point = 0; point < scenario.points().size(); point++) {
            Path pointFile = raw.resolve("point-" + index + "-" + point + ".properties");
            writePoint(pointFile, scenario.points().get(point));
            List<String> files = new ArrayList<>();
            for (int repeat = 0; repeat < scenario.repeats(); repeat++) {
                String result = "scenario-" + index + "-" + point + "-" + repeat + ".json";
                runOnce(scenario, pointFile, result);
                files.add(result);
            }
            results.add(files);
        }
        return results;
    }

    @SuppressFBWarnings(value = "COMMAND_INJECTION",
        justification = "Starts this JVM's own java with a list of arguments, no shell")
    private void runOnce(final PlannedScenario scenario, final Path pointFile, final String result)
        throws MeasurementException {
        Path scratch = raw.resolve(result + ".scratch");
        Path log = raw.resolve(result + ".log");
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.addAll(request.jvmOptions());
        command.addAll(properties);
        command.add("-cp");
        command.add(request.classpath());
        command.add(ScenarioMain.class.getName());
        command.add(scenario.className());
        command.add(pointFile.toString());
        command.add(raw.resolve(result).toString());
        command.add(scratch.toString());
        command.add(raw.resolve(RunnerFiles.REQUEST).toString());
        try {
            Files.createDirectories(scratch);
            Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile())
                .start();
            int exit = waitUnderSchedule(process);
            if (exit != 0) {
                throw new MeasurementException("the scenario " + scenario.name() + " failed in " + result + " (exit "
                    + exit + "): " + ScenarioMain.error(raw.resolve(result)) + "; its output is in " + log);
            }
        } catch (final IOException e) {
            throw new MeasurementException("the scenario " + scenario.name() + " could not be started: " + e, e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MeasurementException("the run was interrupted during the scenario " + scenario.name(), e);
        }
    }

    /// Waits for one repeat's JVM as one measurement, opened once it has started and ended when it exits, so that
    /// nothing is frozen for a JVM that never ran (design.md, section 12.6).
    private int waitUnderSchedule(final Process process) throws MeasurementException, InterruptedException {
        Measurements.Open open = measurements.open();
        int exit;
        try {
            exit = process.waitFor();
        } catch (final InterruptedException e) {
            open.endQuietly();
            throw e;
        }
        open.end();
        return exit;
    }

    private static void writePoint(final Path file, final Map<String, String> point) throws MeasurementException {
        Properties properties = new Properties();
        properties.putAll(point);
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            properties.store(writer, "a scenario point");
        } catch (final IOException e) {
            throw new MeasurementException("the point file " + file + " cannot be written: " + e, e);
        }
    }
}
