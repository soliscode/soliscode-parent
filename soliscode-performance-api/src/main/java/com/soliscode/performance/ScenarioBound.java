/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance;

/// A bound a scenario declares on one of its metrics, held on every host: the metric's value is below the limit.
///
/// @param metric the metric's name
/// @param limit the limit, in the metric's unit
public record ScenarioBound(String metric, double limit) {

    /// Checks the bound.
    ///
    /// @param metric the metric's name
    /// @param limit the limit
    public ScenarioBound {
        Names.requireName(metric, "a scenario bound's metric");
    }
}
