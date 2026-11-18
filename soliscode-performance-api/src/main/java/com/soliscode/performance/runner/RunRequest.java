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
public record RunRequest(String classpath, Optional<String> include, Map<String, String> defaults,
                         Map<String, String> overrides, List<String> jvmOptions, List<String> moduleOutputs) {

    /// The JMH settings a module's defaults and the command line's overrides may set.
    public static final Set<String> SETTINGS = Set.of(
        "mode", "forks", "warmupIterations", "measurementIterations", "time", "threads", "timeUnit");

    private static final String CLASSPATH = "classpath";
    private static final String INCLUDE = "include";
    private static final String DEFAULT = "default.";
    private static final String OVERRIDE = "override.";
    private static final String JVM_OPTION = "jvmOption.";
    private static final String MODULE_OUTPUT = "moduleOutput.";

    /// Copies the maps and the list, in a stable order.
    ///
    /// @param classpath the module's test class path
    /// @param include the include expression, or empty
    /// @param defaults the module's JMH settings
    /// @param overrides the command line's JMH settings
    /// @param jvmOptions the module's declared JVM options
    /// @param moduleOutputs the module's own output directories
    public RunRequest {
        defaults = Map.copyOf(new TreeMap<>(defaults));
        overrides = Map.copyOf(new TreeMap<>(overrides));
        jvmOptions = List.copyOf(jvmOptions);
        moduleOutputs = List.copyOf(moduleOutputs);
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
        for (final String name : properties.stringPropertyNames()) {
            String value = properties.getProperty(name, "");
            if (name.startsWith(MODULE_OUTPUT)) {
                outputs.put(Integer.valueOf(name.substring(MODULE_OUTPUT.length())), value);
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
            new ArrayList<>(options.values()), new ArrayList<>(outputs.values()));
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
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            properties.store(writer, "soliscode-performance runner request");
        }
    }
}
