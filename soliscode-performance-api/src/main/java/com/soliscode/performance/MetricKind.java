/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance;

/// What a metric measures, which decides how it is compared and the canonical unit it is recorded in.
public enum MetricKind {

    /// A time, lower is better, recorded in nanoseconds.
    TIME("ns"),

    /// A rate, higher is better, recorded in operations per second.
    RATE("ops/s"),

    /// An allocation, lower is better, recorded in bytes per operation.
    ALLOCATION("B/op"),

    /// A loss ratio, lower is better, recorded in percentage points.
    LOSS("points"),

    /// A count, recorded and never compared.
    COUNT("count");

    private final String canonicalUnit;

    MetricKind(final String unit) {
        this.canonicalUnit = unit;
    }

    /// Returns the unit a metric of this kind is recorded in.
    ///
    /// @return the unit's name
    public String canonicalUnit() {
        return canonicalUnit;
    }
}
