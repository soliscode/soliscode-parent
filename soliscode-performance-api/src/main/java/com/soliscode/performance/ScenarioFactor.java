/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance;

import java.util.Map;

/// A factor a scenario declares on one of its metrics, against another point of the same scenario, measured in the
/// same run: at most [#max()] times the reference point's value of the same metric.
///
/// @param metric the metric's name
/// @param reference the reference point's parameters
/// @param max the largest ratio
public record ScenarioFactor(String metric, Map<String, String> reference, double max) {

    /// Checks the factor and copies the reference point.
    ///
    /// @param metric the metric's name
    /// @param reference the reference point's parameters
    /// @param max the largest ratio
    public ScenarioFactor {
        Names.requireName(metric, "a scenario factor's metric");
        reference = Map.copyOf(reference);
    }
}
