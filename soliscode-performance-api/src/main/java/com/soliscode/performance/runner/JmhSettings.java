/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.runner.options.TimeValue;

/// JMH settings from one source, each set or not: the plugin's defaults, a module's, or the command line's overrides
/// (design.md, sections 3 and 4.1). The setting `time` sets the length of each warmup and each measurement iteration.
///
/// @param mode the benchmark mode
/// @param forks the number of forks
/// @param warmupIterations the warmup iterations per fork
/// @param measurementIterations the measurement iterations per fork
/// @param warmupTime the length of each warmup iteration
/// @param time the length of each measurement iteration
/// @param threads the number of threads
/// @param timeUnit the unit scores are reported in
record JmhSettings(Optional<Mode> mode, Optional<Integer> forks, Optional<Integer> warmupIterations,
                   Optional<Integer> measurementIterations, Optional<TimeValue> warmupTime, Optional<TimeValue> time,
                   Optional<Integer> threads,
                   Optional<TimeUnit> timeUnit) {

    /// The plugin's defaults, where neither the benchmark nor the module sets one (design.md, section 4.1).
    static final JmhSettings PLUGIN = new JmhSettings(Optional.of(Mode.AverageTime), Optional.of(3), Optional.of(4),
        Optional.of(5), Optional.of(TimeValue.seconds(1)), Optional.of(TimeValue.seconds(1)), Optional.of(1),
        Optional.of(TimeUnit.NANOSECONDS));

    /// No setting.
    static final JmhSettings NONE = new JmhSettings(Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());

    static JmhSettings parse(final Map<String, String> settings, final String source) throws ConfigurationException {
        Map<String, String> values = new TreeMap<>(settings);
        for (final String name : values.keySet()) {
            if (!RunRequest.SETTINGS.contains(name)) {
                throw new ConfigurationException("unknown JMH setting " + name + " in " + source + "; the settings are "
                    + RunRequest.SETTINGS.stream().sorted().toList());
            }
        }
        Optional<TimeValue> time = parse(values, "time", source, TimeValue::fromString);
        return new JmhSettings(
            parse(values, "mode", source, Mode::deepValueOf),
            parse(values, "forks", source, JmhSettings::count),
            parse(values, "warmupIterations", source, JmhSettings::count),
            parse(values, "measurementIterations", source, JmhSettings::positive),
            time,
            time,
            parse(values, "threads", source, JmhSettings::positive),
            parse(values, "timeUnit", source, value -> TimeUnit.valueOf(value.toUpperCase(Locale.ROOT))));
    }

    /// Returns these settings, each one not set taken from the other.
    JmhSettings over(final JmhSettings other) {
        return new JmhSettings(mode.or(other::mode), forks.or(other::forks),
            warmupIterations.or(other::warmupIterations), measurementIterations.or(other::measurementIterations),
            warmupTime.or(other::warmupTime), time.or(other::time), threads.or(other::threads),
            timeUnit.or(other::timeUnit));
    }

    boolean isEmpty() {
        return equals(NONE);
    }

    private static <T> Optional<T> parse(final Map<String, String> values, final String name, final String source,
                                         final Parser<T> parser) throws ConfigurationException {
        String value = values.get(name);
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(parser.parse(value.trim()));
        } catch (final IllegalArgumentException | IllegalStateException e) {
            throw new ConfigurationException("the JMH setting " + name + " in " + source + " is " + value
                + ", which is not valid: " + e.getMessage());
        }
    }

    private static Integer count(final String value) {
        int count = Integer.parseInt(value);
        if (count < 0) {
            throw new IllegalArgumentException("it is negative");
        }
        return count;
    }

    private static Integer positive(final String value) {
        int count = count(value);
        if (count == 0) {
            throw new IllegalArgumentException("it must be at least 1");
        }
        return count;
    }

    /// Reads one setting's value.
    @FunctionalInterface
    private interface Parser<T> {
        T parse(String value);
    }
}
