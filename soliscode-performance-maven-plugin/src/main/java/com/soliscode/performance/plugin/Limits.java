/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.List;

/// What a case declares about itself: its factors, its bounds and its own tolerances (design.md, sections 4.2 and
/// 4.3).
///
/// @param factors its factors, each against another case of the same run
/// @param bounds its bounds, each held on every host
/// @param time its own time tolerance, or not a number for the module's
/// @param allocation its own allocation tolerance, or not a number
/// @param loss its own loss tolerance, or not a number
record Limits(List<Factor> factors, List<Bound> bounds, double time, double allocation, double loss) {

    /// No limit.
    static final Limits NONE = new Limits(List.of(), List.of(), Double.NaN, Double.NaN, Double.NaN);

    Limits {
        factors = List.copyOf(factors);
        bounds = List.copyOf(bounds);
    }

    /// A factor: the case's metric is at most `max` times the reference case's, on a lower-is-better metric.
    ///
    /// @param metric the metric's name
    /// @param reference the reference case's id
    /// @param max the largest ratio
    /// @param source what declared it, for a message
    record Factor(String metric, String reference, double max, String source) {
    }

    /// A bound: the case's metric is below the limit, in its canonical unit.
    ///
    /// @param metric the metric's name
    /// @param limit the limit
    /// @param source what declared it, for a message
    record Bound(String metric, double limit, String source) {
    }
}
