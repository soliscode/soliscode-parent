/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance;

import java.util.List;

/// What one run of a scenario's point measured, and the limits the scenario declares on it.
///
/// @param metrics the metrics measured, each named once
/// @param bounds the bounds on those metrics
/// @param factors the factors on those metrics
public record ScenarioResult(List<ScenarioMetric> metrics, List<ScenarioBound> bounds, List<ScenarioFactor> factors) {

    /// Copies the lists, and checks that each metric is named once.
    ///
    /// @param metrics the metrics measured
    /// @param bounds the bounds on them
    /// @param factors the factors on them
    public ScenarioResult {
        metrics = List.copyOf(metrics);
        bounds = List.copyOf(bounds);
        factors = List.copyOf(factors);
        if (metrics.stream().map(ScenarioMetric::name).distinct().count() != metrics.size()) {
            throw new IllegalArgumentException("a scenario result names a metric twice: " + metrics);
        }
    }

    /// Returns a result of metrics alone, with no bound or factor.
    ///
    /// @param metrics the metrics measured
    /// @return the result
    public static ScenarioResult of(final ScenarioMetric... metrics) {
        return new ScenarioResult(List.of(metrics), List.of(), List.of());
    }
}
