/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/// One case the runner measured: a JMH benchmark in one mode, thread count and parameter point, or a scenario at one
/// point (design.md, section 5.2).
///
/// @param id the case's id: its full name, then its mode and threads (a benchmark's) and its parameters, in name order
/// @param kind `jmh` or `scenario`
/// @param name the benchmark's full name, or the scenario's, which a re-run's include matches
/// @param metrics what was measured
/// @param limits what it declares
/// @param jvmOptions its effective options: those of its JVM's command line that affect performance, in order
/// @param gc the collector its JVM chose, as the host key names one, or `unknown`
record MeasuredCase(String id, String kind, String name, List<MeasuredMetric> metrics, Limits limits,
                    List<String> jvmOptions, String gc) {

    MeasuredCase {
        metrics = List.copyOf(metrics);
        jvmOptions = List.copyOf(jvmOptions);
    }

    /// Returns a case whose JVM's collector is not known.
    static MeasuredCase of(final String id, final String kind, final String name, final List<MeasuredMetric> metrics,
                           final Limits limits, final List<String> jvmOptions) {
        return new MeasuredCase(id, kind, name, metrics, limits, jvmOptions, HostKey.UNKNOWN);
    }

    /// Returns the metric of the name, if the case has it.
    Optional<MeasuredMetric> metric(final String metricName) {
        return metrics.stream().filter(metric -> metric.name().equals(metricName)).findFirst();
    }

    /// Returns a case's id from its name and its labels: `name[label=value,...]`, the parameters in name order after
    /// the leading labels, each label and value with `\`, `,`, `=`, `[` and `]` escaped by a `\`, so that two
    /// points never share an id.
    static String id(final String name, final Map<String, String> leading, final Map<String, String> parameters) {
        StringBuilder id = new StringBuilder(name).append('[');
        leading.forEach((label, value) -> id.append(escape(label)).append('=').append(escape(value)).append(','));
        new TreeMap<>(parameters).forEach((label, value) -> id.append(escape(label)).append('=')
            .append(escape(value)).append(','));
        if (id.charAt(id.length() - 1) == ',') {
            id.setLength(id.length() - 1);
        }
        return id.append(']').toString();
    }

    private static String escape(final String text) {
        return text.replaceAll("([\\\\,=\\[\\]])", "\\\\$1");
    }
}
