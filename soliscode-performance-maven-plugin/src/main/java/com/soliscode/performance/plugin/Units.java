/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.soliscode.performance.MetricKind;

/// Converts a metric's value from the unit it was reported in to its kind's canonical unit, so that a benchmark whose
/// `@OutputTimeUnit` changes is compared like for like (design.md, sections 5.2 and 12.3).
final class Units {

    private static final Map<String, Double> TIME = Map.of("ns", 1.0, "us", 1e3, "µs", 1e3, "ms", 1e6, "s", 1e9,
        "min", 60e9, "hr", 3600e9, "day", 86_400e9);

    private static final Map<String, Double> RATE = Map.of("ops/ns", 1e9, "ops/us", 1e6, "ops/µs", 1e6,
        "ops/ms", 1e3, "ops/s", 1.0, "ops/min", 1.0 / 60, "ops/hr", 1.0 / 3600,
        "ops/day", 1.0 / 86_400);

    private static final Map<String, Double> ALLOCATION = Map.of("B/op", 1.0);

    private static final Map<String, Double> LOSS = Map.of("points", 1.0, "%", 1.0);

    private Units() {
    }

    /// Returns the factor that converts a value in the unit to the kind's canonical unit, or empty for a unit the
    /// kind does not have. A `count` keeps its unit.
    static Optional<Double> factor(final MetricKind kind, final String unit) {
        return switch (kind) {
            case TIME -> Optional.ofNullable(TIME.get(unit.endsWith("/op") ? unit.substring(0, unit.length() - 3)
                : unit));
            case RATE -> Optional.ofNullable(RATE.get(unit));
            case ALLOCATION -> Optional.ofNullable(ALLOCATION.get(unit));
            case LOSS -> Optional.ofNullable(LOSS.get(unit));
            case COUNT -> Optional.of(1.0);
        };
    }

    /// Returns the unit a metric of the kind is recorded in: the kind's, or a count's own.
    static String canonical(final MetricKind kind, final String unit) {
        return kind == MetricKind.COUNT ? unit : kind.canonicalUnit();
    }

    /// Returns the kind's name as the result and the baseline write it: `time`, `rate`, and so on.
    static String name(final MetricKind kind) {
        return kind.name().toLowerCase(Locale.ROOT);
    }
}
