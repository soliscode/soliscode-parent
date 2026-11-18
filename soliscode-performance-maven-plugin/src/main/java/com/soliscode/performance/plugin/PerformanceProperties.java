package com.soliscode.performance.plugin;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.soliscode.performance.runner.RunRequest;

/// The `soliscode.performance.` properties a run reads from the command line (`-D`) and the JVM's properties: the
/// include expression and the JMH overrides (design.md, section 3). The gate has no switch that turns a check off,
/// so a property under the prefix that it does not know fails the run, and a misspelt switch cannot pass silently
/// (design.md, section 6.2).
///
/// @param include the include expression, or empty for a full run
/// @param overrides the JMH overrides, by the runner's setting names
record PerformanceProperties(Optional<String> include, Map<String, String> overrides) {

    /// The prefix of every property the gate reads.
    static final String PREFIX = "soliscode.performance.";

    private static final String INCLUDE = "include";

    PerformanceProperties {
        overrides = Map.copyOf(new TreeMap<>(overrides));
    }

    /// Reads the properties, the command line's over the JVM's, and refuses one the gate does not know.
    static PerformanceProperties read(final Map<String, String> commandLine, final Map<String, String> jvm)
        throws GateException {
        Map<String, String> values = new TreeMap<>();
        collect(jvm, values);
        collect(commandLine, values);
        Set<String> known = new TreeSet<>(RunRequest.SETTINGS);
        known.add(INCLUDE);
        for (final String name : values.keySet()) {
            if (!known.contains(name)) {
                throw new GateException("soliscode-performance has no property " + PREFIX + name
                    + ": the gate has no switch that turns a check off, and a misspelt one would pass silently. The "
                    + "properties it reads are " + known.stream().map(PREFIX::concat).toList());
            }
        }
        Optional<String> include = Optional.ofNullable(values.remove(INCLUDE));
        return new PerformanceProperties(include, values);
    }

    private static void collect(final Map<String, String> properties, final Map<String, String> values) {
        properties.forEach((name, value) -> {
            if (name.startsWith(PREFIX)) {
                values.put(name.substring(PREFIX.length()), value);
            }
        });
    }
}
