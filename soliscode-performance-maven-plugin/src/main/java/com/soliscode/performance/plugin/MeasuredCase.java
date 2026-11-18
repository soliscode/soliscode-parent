package com.soliscode.performance.plugin;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/// One case the runner measured: a JMH benchmark in one mode, thread count and parameter point, or a scenario at one
/// point (design.md, section 5.2).
///
/// @param id the case's id: its full name, then its mode and threads (a benchmark's) and its parameters, in name order
/// @param kind `jmh` or `scenario`
/// @param metrics what was measured
record MeasuredCase(String id, String kind, List<MeasuredMetric> metrics) {

    MeasuredCase {
        metrics = List.copyOf(metrics);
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
