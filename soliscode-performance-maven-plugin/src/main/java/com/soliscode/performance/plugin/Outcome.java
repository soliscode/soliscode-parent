/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.ArrayList;
import java.util.List;

/// A run's outcome: failed if a check that applies failed, else not checked if a cause applies, else passed
/// (design.md, sections 6.4 and 12.3).
///
/// @param value `PASSED`, `FAILED` or `NOT CHECKED`
/// @param causes the kinds of check that failed, or the causes it is not checked
/// @param baselineFound whether a baseline for the host key exists
/// @param comparedWithBaseline whether any metric was compared with it
/// @param comparedForEveryMetric whether the run passed, full, compared with a baseline for every case and metric:
///                               none missing from it, none stale in it, none changed, none too noisy
/// @param notChecked the causes it is not checked for but too-noisy cases, whatever its value, which `accept` reads
record Outcome(String value, List<String> causes, boolean baselineFound, boolean comparedWithBaseline,
               boolean comparedForEveryMetric, List<String> notChecked) {

    static final String PASSED = "PASSED";
    static final String FAILED = "FAILED";
    static final String NOT_CHECKED = "NOT CHECKED";

    Outcome {
        causes = List.copyOf(causes);
        notChecked = List.copyOf(notChecked);
    }

    /// Decides the outcome.
    ///
    /// @param result the comparison's result
    /// @param notChecked the run's causes but too-noisy cases: the machine, the tree, a stale module, overrides, the
    ///                   coverage agent
    /// @param baseline whether a baseline for the host key exists
    /// @param full whether the run was full
    static Outcome of(final Comparison.Result result, final List<String> notChecked, final boolean baseline,
                      final boolean full) {
        boolean compared = result.cases().stream().flatMap(measured -> measured.metrics().stream())
            .anyMatch(metric -> metric.limit().isPresent());
        List<String> failed = result.failures().stream().map(Comparison.Failure::type).distinct().toList();
        if (!failed.isEmpty()) {
            return new Outcome(FAILED, failed, baseline, compared, false, notChecked);
        }
        List<String> causes = new ArrayList<>(notChecked);
        if (!result.tooNoisy().isEmpty()) {
            causes.add("too noisy: " + result.tooNoisy().size() + (result.tooNoisy().size() == 1 ? " case" : " cases"));
        }
        if (!causes.isEmpty()) {
            return new Outcome(NOT_CHECKED, causes, baseline, compared, false, notChecked);
        }
        return new Outcome(PASSED, List.of(), baseline, compared,
            baseline && compared && full && result.missing().isEmpty() && result.stale().isEmpty()
                && result.changed().isEmpty(), notChecked);
    }

    /// The outcome as the build log's last line of the module gives it.
    String line() {
        return causes.isEmpty() ? value : value + " (" + String.join(", ", causes) + ")";
    }

    boolean failed() {
        return FAILED.equals(value);
    }
}
