/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import com.soliscode.performance.runner.RunRequest;

/// The `compare` goal's properties: the two configurations, A first, the rounds, and the include expression and JMH
/// overrides `run` reads too; every other property under `soliscode.performance.`, a fixture's among them, is refused
/// (design.md, section 12.6).
///
/// @param a the configuration B is judged against
/// @param b the configuration judged
/// @param runs the rounds, each A's launch then B's
/// @param include the include expression, or empty for every case
/// @param overrides the JMH overrides, by the runner's setting names
record CompareProperties(String a, String b, int runs, Optional<String> include, Map<String, String> overrides) {

    /// What a configuration's id is: a path segment, a part of the comparison's id and a key of the runner's request.
    static final Pattern ID = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");

    private static final String CONFIGURATIONS = "configurations";
    private static final String RUNS = "runs";
    private static final String INCLUDE = "include";

    CompareProperties {
        overrides = Map.copyOf(new TreeMap<>(overrides));
    }

    /// Reads the goal's properties, the command line's over the JVM's.
    static CompareProperties read(final Map<String, String> commandLine, final Map<String, String> jvm)
        throws GateException {
        Set<String> known = new TreeSet<>(RunRequest.SETTINGS);
        known.add(INCLUDE);
        known.add(CONFIGURATIONS);
        known.add(RUNS);
        Map<String, String> values = PerformanceProperties.values(commandLine, jvm, known, "compare");
        String named = Optional.ofNullable(values.remove(CONFIGURATIONS)).orElseThrow(() -> new GateException(
            "soliscode-performance:compare needs -D" + PerformanceProperties.PREFIX + CONFIGURATIONS + "=<a>,<b>, two "
                + "of the module's <configurations>, B judged against A"));
        String[] ids = Arrays.stream(named.split(",", -1)).map(String::strip).toArray(String[]::new);
        if (ids.length != 2 || !ID.matcher(ids[0]).matches() || !ID.matcher(ids[1]).matches()
            || ids[0].equalsIgnoreCase(ids[1])) {
            throw new GateException(PerformanceProperties.PREFIX + CONFIGURATIONS + " is " + named + ", but it names "
                + "two distinct configurations of the module's <configurations>, A first, each matching " + ID);
        }
        String rounds = Optional.ofNullable(values.remove(RUNS)).orElseThrow(() -> new GateException(
            "soliscode-performance:compare needs -D" + PerformanceProperties.PREFIX + RUNS + "=<N>, at least "
                + AbComparison.MINIMUM_RUNS));
        int runs;
        try {
            runs = Integer.parseInt(rounds.strip());
        } catch (final NumberFormatException e) {
            runs = 0;
        }
        if (runs < AbComparison.MINIMUM_RUNS) {
            throw new GateException(PerformanceProperties.PREFIX + RUNS + " is " + rounds + ", but a comparison runs "
                + "each configuration at least " + AbComparison.MINIMUM_RUNS + " times");
        }
        Optional<String> include = Optional.ofNullable(values.remove(INCLUDE));
        return new CompareProperties(ids[0], ids[1], runs, include, values);
    }

    /// Whether the module declares neither configuration, so that, where no project is selected, it is skipped.
    boolean neitherIn(final Set<String> declared) {
        return !declared.contains(a) && !declared.contains(b);
    }

    /// Refuses a module that does not declare both configurations.
    void requireIn(final Set<String> declared) throws GateException {
        if (!declared.contains(a) || !declared.contains(b)) {
            throw new GateException(PerformanceProperties.PREFIX + CONFIGURATIONS + " names " + a + " and " + b
                + ", but the module's <configurations> are " + new TreeSet<>(declared));
        }
    }
}
