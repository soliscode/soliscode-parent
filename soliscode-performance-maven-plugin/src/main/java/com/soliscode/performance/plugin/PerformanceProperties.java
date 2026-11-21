/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.soliscode.performance.runner.RunRequest;

/// The `soliscode.performance.` properties a run reads from the command line (`-D`) and the JVM's properties: the
/// include expression, the JMH overrides and the fixtures (design.md, sections 3 and 12.3). The gate has no switch that
/// turns a check off, so a property under the prefix that the goal does not know fails it, and a misspelt switch
/// cannot pass silently (design.md, section 6.2).
///
/// @param include the include expression, or empty for a full run
/// @param overrides the JMH overrides, by the runner's setting names
/// @param fixtures the fixtures, by their names after `fixture.`
record PerformanceProperties(Optional<String> include, Map<String, String> overrides, Map<String, String> fixtures) {

    /// The prefix of every property the gate reads.
    static final String PREFIX = "soliscode.performance.";

    /// The fixtures a run may read, through the fixtures jar alone.
    static final Set<String> FIXTURES = Set.of("host", "machine", "raw", "clock");

    private static final String INCLUDE = "include";
    private static final String FIXTURE = "fixture.";

    PerformanceProperties {
        overrides = Collections.unmodifiableSortedMap(new TreeMap<>(overrides));
        fixtures = Collections.unmodifiableSortedMap(new TreeMap<>(fixtures));
    }

    /// Reads the run's properties, the command line's over the JVM's, and refuses one it does not know.
    static PerformanceProperties read(final Map<String, String> commandLine, final Map<String, String> jvm)
        throws GateException {
        Set<String> known = new TreeSet<>(RunRequest.SETTINGS);
        known.add(INCLUDE);
        FIXTURES.forEach(name -> known.add(FIXTURE + name));
        Map<String, String> values = values(commandLine, jvm, known, "run");
        Optional<String> include = Optional.ofNullable(values.remove(INCLUDE));
        Map<String, String> fixtures = new TreeMap<>();
        for (final String name : FIXTURES) {
            String value = values.remove(FIXTURE + name);
            if (value != null) {
                fixtures.put(name, value);
            }
        }
        return new PerformanceProperties(include, values, fixtures);
    }

    /// Returns a goal's properties, by their names after the prefix, the command line's over the JVM's, refusing one
    /// the goal does not know.
    static Map<String, String> values(final Map<String, String> commandLine, final Map<String, String> jvm,
                                      final Set<String> known, final String goal) throws GateException {
        Map<String, String> values = new TreeMap<>();
        collect(jvm, values);
        collect(commandLine, values);
        for (final String name : values.keySet()) {
            if (!known.contains(name)) {
                throw new GateException("soliscode-performance:" + goal + " has no property " + PREFIX + name
                    + ": the gate has no switch that turns a check off, and a misspelt one would pass silently. The "
                    + "properties it reads are " + new TreeSet<>(known).stream().map(PREFIX::concat).toList());
            }
        }
        return values;
    }

    private static void collect(final Map<String, String> properties, final Map<String, String> values) {
        properties.forEach((name, value) -> {
            if (name.startsWith(PREFIX)) {
                values.put(name.substring(PREFIX.length()), value);
            }
        });
    }
}
