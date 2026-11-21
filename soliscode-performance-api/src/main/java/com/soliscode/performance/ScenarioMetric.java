/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance;

import java.util.Objects;

/// One metric a scenario measured in one run of a point.
///
/// @param name the metric's name, such as `p99`, `rate` or `loss`
/// @param kind what it measures
/// @param unit the unit of [#value()], such as `ms` or `ops/s`
/// @param value the value measured, a finite number
public record ScenarioMetric(String name, MetricKind kind, String unit, double value) {

    /// Checks the metric.
    ///
    /// @param name the metric's name
    /// @param kind what it measures
    /// @param unit the unit of the value
    /// @param value the value measured
    public ScenarioMetric {
        Names.requireName(name, "a scenario metric's name");
        Objects.requireNonNull(kind, "kind");
        Names.requireName(unit, "a scenario metric's unit");
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("the scenario metric " + name + " is " + value
                + ", not a finite number");
        }
    }
}
