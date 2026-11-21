/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

/// What the plugin asks the runner to run, written to the raw directory's [RunnerFiles#REQUEST] as a properties
/// file: the module's test class path, the benchmarks to include, the module's JMH defaults, the command line's
/// overrides and the module's declared JVM options (design.md, sections 3, 4.1 and 4.4).
///
/// @param classpath the module's test class path, for the scenario JVMs
/// @param include a regular expression a case's name must contain a match of, or empty for every case
/// @param defaults the module's JMH settings, by the names of [#SETTINGS], used where a benchmark sets none
/// @param overrides the command line's JMH settings, by the same names, which replace a benchmark's own
/// @param jvmOptions the module's declared JVM options, in order
/// @param moduleOutputs the module's own output directories, test classes first: the runner measures only the
///                      benchmarks and scenarios found there, never a dependency's
/// @param configurations the A/B comparison's configurations, by id to class: in the plan mode each is checked, in
///                       the measure mode the one given runs around the cases (design.md, section 12.6); none for
///                       a gate run
/// @param scratch the configuration's scratch directory, for a comparison's launch
public record RunRequest(String classpath, Optional<String> include, Map<String, String> defaults,
                         Map<String, String> overrides, List<String> jvmOptions, List<String> moduleOutputs,
                         Map<String, String> configurations, Optional<String> scratch) {

    /// The JMH settings a module's defaults and the command line's overrides may set.
    public static final Set<String> SETTINGS = Set.of(
        "mode", "forks", "warmupIterations", "measurementIterations", "time", "threads", "timeUnit");

    private static final String CLASSPATH = "classpath";
    private static final String INCLUDE = "include";
    private static final String DEFAULT = "default.";
    private static final String OVERRIDE = "override.";
    private static final String JVM_OPTION = "jvmOption.";
    private static final String MODULE_OUTPUT = "moduleOutput.";
    private static final String CONFIGURATION = "configuration.";
    private static final String SCRATCH = "scratch";

    /// Copies the maps and the list, in a stable order.
    ///
    /// @param classpath the module's test class path
    /// @param include the include expression, or empty
    /// @param defaults the module's JMH settings
    /// @param overrides the command line's JMH settings
    /// @param jvmOptions the module's declared JVM options
    /// @param moduleOutputs the module's own output directories
    /// @param configurations the comparison's configurations, by id to class
    /// @param scratch the configuration's scratch directory, or empty
    public RunRequest {
        defaults = Map.copyOf(new TreeMap<>(defaults));
        overrides = Map.copyOf(new TreeMap<>(overrides));
        jvmOptions = List.copyOf(jvmOptions);
        moduleOutputs = List.copyOf(moduleOutputs);
        configurations = Map.copyOf(new TreeMap<>(configurations));
    }

    /// A gate run's request, with no configuration.
    ///
    /// @param testClasspath the module's test class path
    /// @param includeExpression the include expression, or empty
    /// @param moduleDefaults the module's JMH settings
    /// @param commandLineOverrides the command line's JMH settings
    /// @param declaredOptions the module's declared JVM options
    /// @param outputs the module's own output directories
    public RunRequest(final String testClasspath, final Optional<String> includeExpression,
                      final Map<String, String> moduleDefaults, final Map<String, String> commandLineOverrides,
                      final List<String> declaredOptions, final List<String> outputs) {
        this(testClasspath, includeExpression, moduleDefaults, commandLineOverrides, declaredOptions, outputs,
            Map.of(), Optional.empty());
    }

    /// Reads a request the plugin wrote.
    ///
    /// @param file the request file
    /// @return the request
    /// @throws IOException if the file cannot be read
    public static RunRequest load(final Path file) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        Map<String, String> defaults = new TreeMap<>();
        Map<String, String> overrides = new TreeMap<>();
        Map<Integer, String> options = new TreeMap<>();
        Map<Integer, String> outputs = new TreeMap<>();
        Map<String, String> configurations = new TreeMap<>();
        for (final String name : properties.stringPropertyNames()) {
            String value = properties.getProperty(name, "");
            if (name.startsWith(MODULE_OUTPUT)) {
                outputs.put(Integer.valueOf(name.substring(MODULE_OUTPUT.length())), value);
            } else if (name.startsWith(CONFIGURATION)) {
                configurations.put(name.substring(CONFIGURATION.length()), value);
            } else if (name.startsWith(DEFAULT)) {
                defaults.put(name.substring(DEFAULT.length()), value);
            } else if (name.startsWith(OVERRIDE)) {
                overrides.put(name.substring(OVERRIDE.length()), value);
            } else if (name.startsWith(JVM_OPTION)) {
                options.put(Integer.valueOf(name.substring(JVM_OPTION.length())), value);
            }
        }
        return new RunRequest(properties.getProperty(CLASSPATH, ""),
            Optional.ofNullable(properties.getProperty(INCLUDE)), defaults, overrides,
            new ArrayList<>(options.values()), new ArrayList<>(outputs.values()), configurations,
            Optional.ofNullable(properties.getProperty(SCRATCH)));
    }

    /// Writes the request, for the runner to read.
    ///
    /// @param file the request file
    /// @throws IOException if the file cannot be written
    public void store(final Path file) throws IOException {
        Properties properties = new Properties();
        properties.setProperty(CLASSPATH, classpath);
        include.ifPresent(expression -> properties.setProperty(INCLUDE, expression));
        defaults.forEach((name, value) -> properties.setProperty(DEFAULT + name, value));
        overrides.forEach((name, value) -> properties.setProperty(OVERRIDE + name, value));
        for (int i = 0; i < jvmOptions.size(); i++) {
            properties.setProperty(JVM_OPTION + i, jvmOptions.get(i));
        }
        for (int i = 0; i < moduleOutputs.size(); i++) {
            properties.setProperty(MODULE_OUTPUT + i, moduleOutputs.get(i));
        }
        configurations.forEach((id, className) -> properties.setProperty(CONFIGURATION + id, className));
        scratch.ifPresent(directory -> properties.setProperty(SCRATCH, directory));
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            properties.store(writer, "soliscode-performance runner request");
        }
    }
}
