/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.Map;
import java.util.TreeMap;

import com.soliscode.performance.MetricKind;

/// The tolerances of the comparison with a baseline: `time`, relative, for time and rate metrics; `allocation`, in
/// B/op; `loss`, in percentage points. The defaults and the ceilings are constants here, not parameters, so that no
/// POM, property or annotation can raise one past its ceiling (design.md, sections 6.1 and 6.2).
///
/// @param time the relative tolerance on a time or rate metric
/// @param allocation the absolute tolerance on an allocation metric
/// @param loss the absolute tolerance on a loss metric
record Tolerances(double time, double allocation, double loss) {

    /// The defaults (D-5).
    static final Tolerances DEFAULT = new Tolerances(0.10, 0.01, 0.5);

    /// The ceilings (D-5).
    static final Tolerances CEILING = new Tolerances(0.25, 0.1, 2.0);

    private static final String TIME = "time";
    private static final String ALLOCATION = "allocation";
    private static final String LOSS = "loss";

    /// Returns the module's tolerances from its `<tolerances>`, over the defaults, refusing a name it does not know
    /// and a value past its ceiling.
    static Tolerances module(final Map<String, String> configured) throws GateException {
        Map<String, Double> values = new TreeMap<>();
        for (final Map.Entry<String, String> entry : configured.entrySet()) {
            if (!Map.of(TIME, 0, ALLOCATION, 0, LOSS, 0).containsKey(entry.getKey())) {
                throw new GateException("the module's <tolerances> has " + entry.getKey()
                    + ", which is not a tolerance: the tolerances are time, allocation and loss");
            }
            values.put(entry.getKey(), number(entry.getKey(), entry.getValue()));
        }
        return DEFAULT.over(values.getOrDefault(TIME, Double.NaN), values.getOrDefault(ALLOCATION, Double.NaN),
            values.getOrDefault(LOSS, Double.NaN), "the module's <tolerances>");
    }

    /// Returns these tolerances with each given value that is a number in place of this one's, refusing one past its
    /// ceiling or below zero.
    ///
    /// @param source what set them, for the message
    Tolerances over(final double newTime, final double newAllocation, final double newLoss, final String source)
        throws GateException {
        return new Tolerances(checked(TIME, newTime, time, CEILING.time, source),
            checked(ALLOCATION, newAllocation, allocation, CEILING.allocation, source),
            checked(LOSS, newLoss, loss, CEILING.loss, source));
    }

    /// Returns the tolerance for a metric of the kind; a count has none.
    double of(final MetricKind kind) {
        return switch (kind) {
            case TIME, RATE -> time;
            case ALLOCATION -> allocation;
            case LOSS -> loss;
            case COUNT -> Double.NaN;
        };
    }

    private static double checked(final String name, final double value, final double fallback,
                                  final double ceiling, final String source) throws GateException {
        if (Double.isNaN(value)) {
            return fallback;
        }
        if (value < 0 || value > ceiling || Double.isInfinite(value)) {
            throw new GateException(source + " sets the " + name + " tolerance to " + value + ", but the gate's "
                + "ceiling for it is " + ceiling + " and it cannot be below 0: the ceilings are in the plugin's code, "
                + "and no setting raises one");
        }
        return value;
    }

    private static double number(final String name, final String value) throws GateException {
        try {
            double parsed = Double.parseDouble(value.strip());
            if (!Double.isFinite(parsed)) {
                throw new GateException("the module's <tolerances> sets " + name + " to " + value
                    + ", not a finite number");
            }
            return parsed;
        } catch (final NumberFormatException e) {
            throw new GateException("the module's <tolerances> sets " + name + " to " + value + ", not a number");
        }
    }
}
