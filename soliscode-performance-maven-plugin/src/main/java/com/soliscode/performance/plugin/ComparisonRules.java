/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.TreeMap;

import com.soliscode.performance.MetricKind;

/// The rules an A/B comparison judges B's median against A's by, per metric kind: a relative and an absolute
/// allowance, D-5's tolerances by default or the module's `<comparisonRules>` (design.md, section 12.6). They are not
/// bounded by the gate's ceilings, since a comparison is a report, not a gate (D-14).
///
/// @param rules each comparable kind's rule
record ComparisonRules(Map<MetricKind, Rule> rules) {

    /// The kinds a comparison judges: every kind but a count, which is recorded.
    static final Set<MetricKind> JUDGED = Set.of(MetricKind.TIME, MetricKind.RATE, MetricKind.ALLOCATION,
        MetricKind.LOSS);

    /// The source of a kind's rule that the module did not declare.
    static final String DEFAULT = "default";

    /// The source of a kind's rule from the module's own tolerance.
    static final String TOLERANCES = "<tolerances>";

    /// The source of a kind's rule that the module declared.
    static final String DECLARED = "<comparisonRules>";

    private static final String RELATIVE = ".relative";
    private static final String ABSOLUTE = ".absolute";

    ComparisonRules {
        rules = Map.copyOf(rules);
    }

    /// Returns the rules: each kind's from the module's `<comparisonRules>` where it declares one, else from its
    /// `<tolerances>` (time and rate relative, allocation and loss absolute) under their ceilings, else D-5's
    /// defaults, refusing a name it does not know, a value that is not a finite number at least 0, and a
    /// `rate.relative` of 1 or more, at which no rate could fail.
    ///
    /// @param configured the module's `<comparisonRules>`
    /// @param moduleTolerances the module's `<tolerances>`
    static ComparisonRules of(final Map<String, String> configured, final Map<String, String> moduleTolerances)
        throws GateException {
        Tolerances tolerances = Tolerances.module(moduleTolerances);
        Map<MetricKind, double[]> declared = new EnumMap<>(MetricKind.class);
        for (final Map.Entry<String, String> entry : new TreeMap<>(configured).entrySet()) {
            String name = entry.getKey();
            Optional<MetricKind> kind = kind(name);
            if (kind.isEmpty()) {
                throw new GateException("the module's <comparisonRules> has " + name + ", which is not a rule: the "
                    + "rules are <kind>.relative and <kind>.absolute for time, rate, allocation and loss");
            }
            double[] allowance = declared.computeIfAbsent(kind.get(), ignored -> new double[2]);
            allowance[name.endsWith(RELATIVE) ? 0 : 1] = number(name, entry.getValue());
            if (kind.get() == MetricKind.RATE && allowance[0] >= 1) {
                throw new GateException("the module's <comparisonRules> sets rate.relative to " + entry.getValue()
                    + ", at which no rate could fail: it is below 1");
            }
        }
        Map<MetricKind, Rule> rules = new EnumMap<>(MetricKind.class);
        for (final MetricKind kind : JUDGED) {
            double[] allowance = declared.get(kind);
            if (allowance != null) {
                rules.put(kind, new Rule(allowance[0], allowance[1], DECLARED));
            } else if (kind == MetricKind.TIME || kind == MetricKind.RATE) {
                rules.put(kind, new Rule(tolerances.of(kind), 0, source(moduleTolerances, "time")));
            } else {
                rules.put(kind, new Rule(0, tolerances.of(kind), source(moduleTolerances,
                    kind.name().toLowerCase(Locale.ROOT))));
            }
        }
        return new ComparisonRules(rules);
    }

    /// Returns the limit B's median is judged against, from A's: on a higher-is-better kind (rate) the least B may be,
    /// on the others the most; empty for a count.
    OptionalDouble limit(final MetricKind kind, final double a) {
        Rule rule = rules.get(kind);
        if (rule == null) {
            return OptionalDouble.empty();
        }
        if (kind == MetricKind.RATE) {
            return OptionalDouble.of(Math.min(a * (1 - rule.relative()), a - rule.absolute()));
        }
        return OptionalDouble.of(Math.max(a * (1 + rule.relative()), a + rule.absolute()));
    }

    /// Returns whether B's median is worse than A's past the kind's rule; a count is never worse.
    boolean worse(final MetricKind kind, final double a, final double b) {
        OptionalDouble limit = limit(kind, a);
        if (limit.isEmpty()) {
            return false;
        }
        return kind == MetricKind.RATE ? b < limit.getAsDouble() : b > limit.getAsDouble();
    }

    private static String source(final Map<String, String> moduleTolerances, final String tolerance) {
        return moduleTolerances.containsKey(tolerance) ? TOLERANCES : DEFAULT;
    }

    private static Optional<MetricKind> kind(final String name) {
        for (final MetricKind kind : JUDGED) {
            String prefix = kind.name().toLowerCase(Locale.ROOT);
            if (name.equals(prefix + RELATIVE) || name.equals(prefix + ABSOLUTE)) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }

    private static double number(final String name, final String value) throws GateException {
        if (value == null) {
            throw new GateException("the module's <comparisonRules> gives " + name + " no value");
        }
        try {
            double parsed = Double.parseDouble(value.strip());
            if (Double.isFinite(parsed) && parsed >= 0) {
                return parsed;
            }
        } catch (final NumberFormatException e) {
            // refused below, as a value that is not a number
        }
        throw new GateException("the module's <comparisonRules> sets " + name + " to " + value + ", which is not a "
            + "finite number at least 0");
    }

    /// One kind's rule.
    ///
    /// @param relative the share of A's median B may be worse by
    /// @param absolute the amount, in the kind's canonical unit, B may be worse by
    /// @param source where the rule came from, [#DEFAULT], [#TOLERANCES] or [#DECLARED]
    record Rule(double relative, double absolute, String source) {
    }
}
