/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/// An A/B comparison, for its report, its JSON and its last line (design.md, section 12.6).
///
/// @param id the comparison's id, `<a>-vs-<b>-<start>-<suffix>`
/// @param start when it started
/// @param end when it ended
/// @param module the module's name
/// @param plugin the plugin's version
/// @param properties the command line's: the configurations, the rounds, the include and the overrides
/// @param rules the rules each kind was judged by
/// @param configurations A and B, in that order, with their keys and launches
/// @param result each metric compared, and the verdict
/// @param endedEarly why the comparison ended before its last round, if it did
record CompareSummary(String id, Instant start, Instant end, String module, String plugin,
                      CompareProperties properties, ComparisonRules rules,
                      List<ModuleCompare.Configuration> configurations, AbComparison.Result result,
                      Optional<String> endedEarly) {

    CompareSummary {
        configurations = List.copyOf(configurations);
    }

    /// The comparison's last line: `compare <a> vs <b>: PASSED (<n> metrics)`, `FAILED (<n> metrics)` naming the
    /// failed ones' count, or `NOT MEASURED (<n> metrics)` naming the unmeasured ones' count.
    String line() {
        String verdict = result.verdict();
        String counted = switch (verdict) {
            case AbComparison.FAILED -> AbComparison.METRIC_FAILED;
            case AbComparison.NOT_MEASURED -> AbComparison.METRIC_NOT_MEASURED;
            default -> AbComparison.METRIC_PASSED;
        };
        int count = AbComparison.counts(result.metrics()).getOrDefault(counted, 0);
        if (verdict.equals(AbComparison.NOT_MEASURED) && count == 0) {
            return "compare " + properties.a() + " vs " + properties.b() + ": " + verdict + " (nothing measured)";
        }
        return "compare " + properties.a() + " vs " + properties.b() + ": " + verdict + " (" + count
            + (count == 1 ? " metric)" : " metrics)");
    }
}
