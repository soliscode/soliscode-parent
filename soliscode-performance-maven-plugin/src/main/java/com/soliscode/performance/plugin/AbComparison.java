/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;

import com.soliscode.performance.MetricKind;

/// The A/B comparison's judgement: each metric's median over each configuration's completed runs, B's judged against
/// A's by the rules per kind, `not measured` below the minimum of completed runs, and the verdict (design.md,
/// section 12.6).
final class AbComparison {

    /// The fewest completed runs, under each configuration, a metric is judged on: the least N.
    static final int MINIMUM_RUNS = 3;

    static final String PASSED = "PASSED";
    static final String FAILED = "FAILED";
    static final String NOT_MEASURED = "NOT MEASURED";

    static final String METRIC_PASSED = "passed";
    static final String METRIC_FAILED = "failed";
    static final String METRIC_NOT_MEASURED = "not measured";
    static final String METRIC_RECORDED = "recorded";

    private AbComparison() {
    }

    /// Compares B's completed runs with A's: one result per case and metric either measured, in A's order and then
    /// B's, and the verdict.
    ///
    /// @param a each completed run's cases under A
    /// @param b each completed run's cases under B
    static Result compare(final List<List<MeasuredCase>> a, final List<List<MeasuredCase>> b,
                          final ComparisonRules rules) {
        Set<Key> keys = new LinkedHashSet<>();
        a.forEach(run -> keys.addAll(keys(run)));
        b.forEach(run -> keys.addAll(keys(run)));
        List<MetricResult> metrics = new ArrayList<>();
        for (final Key key : keys) {
            metrics.add(metric(key, values(a, key), values(b, key), rules));
        }
        return new Result(metrics, verdict(metrics));
    }

    /// The median of the values: the middle one, or the mean of the two middle ones of an even count; `NaN` for none.
    static double median(final List<Double> values) {
        if (values.isEmpty()) {
            return Double.NaN;
        }
        List<Double> sorted = values.stream().sorted().toList();
        int middle = sorted.size() / 2;
        // halved before they are added, so that two finite values near the largest double never overflow
        return sorted.size() % 2 == 1 ? sorted.get(middle) : sorted.get(middle - 1) / 2 + sorted.get(middle) / 2;
    }

    private static String verdict(final List<MetricResult> metrics) {
        if (metrics.stream().anyMatch(metric -> metric.verdict().equals(METRIC_FAILED))) {
            return FAILED;
        }
        // a comparison that judged nothing, such as one whose launches measured nothing, never passes
        if (metrics.stream().anyMatch(metric -> metric.verdict().equals(METRIC_NOT_MEASURED))
            || metrics.stream().noneMatch(metric -> metric.verdict().equals(METRIC_PASSED))) {
            return NOT_MEASURED;
        }
        return PASSED;
    }

    private static MetricResult metric(final Key key, final List<MeasuredMetric> a, final List<MeasuredMetric> b,
                                       final ComparisonRules rules) {
        Optional<MeasuredMetric> first = a.isEmpty() ? b.stream().findFirst() : a.stream().findFirst();
        MetricKind kind = first.map(MeasuredMetric::kind).orElse(MetricKind.COUNT);
        String unit = first.map(MeasuredMetric::unit).orElse("");
        List<Double> valuesA = finite(a);
        List<Double> valuesB = finite(b);
        boolean alike = a.stream().allMatch(metric -> same(metric, kind, unit))
            && b.stream().allMatch(metric -> same(metric, kind, unit));
        if (kind == MetricKind.COUNT && alike) {
            return new MetricResult(key.caseKind(), key.caseId(), key.metric(), kind, unit, valuesA, valuesB,
                median(valuesA), median(valuesB), OptionalDouble.empty(), METRIC_RECORDED);
        }
        if (!alike || valuesA.size() < MINIMUM_RUNS || valuesB.size() < MINIMUM_RUNS) {
            return new MetricResult(key.caseKind(), key.caseId(), key.metric(), kind, unit, valuesA, valuesB,
                median(valuesA), median(valuesB), OptionalDouble.empty(), METRIC_NOT_MEASURED);
        }
        double medianA = median(valuesA);
        double medianB = median(valuesB);
        return new MetricResult(key.caseKind(), key.caseId(), key.metric(), kind, unit, valuesA, valuesB, medianA,
            medianB, rules.limit(kind, medianA), rules.worse(kind, medianA, medianB) ? METRIC_FAILED : METRIC_PASSED);
    }

    private static boolean same(final MeasuredMetric metric, final MetricKind kind, final String unit) {
        return metric.kind() == kind && metric.unit().equals(unit);
    }

    private static List<Key> keys(final List<MeasuredCase> run) {
        List<Key> keys = new ArrayList<>();
        for (final MeasuredCase measured : run) {
            measured.metrics().forEach(metric -> keys.add(new Key(measured.kind(), measured.id(), metric.name())));
        }
        return keys;
    }

    /// The metric's measurement in each run that measured it, a value that is not finite included: its kind and
    /// unit still say what it is, though the value is not measured (section 12.6).
    private static List<MeasuredMetric> values(final List<List<MeasuredCase>> runs, final Key key) {
        List<MeasuredMetric> values = new ArrayList<>();
        for (final List<MeasuredCase> run : runs) {
            run.stream()
                .filter(measured -> measured.kind().equals(key.caseKind()) && measured.id().equals(key.caseId()))
                .findFirst()
                .flatMap(measured -> measured.metric(key.metric())).ifPresent(values::add);
        }
        return values;
    }

    /// The finite values: one that is not (an overflow in its conversion to the canonical unit) is not measured in
    /// its run, so it never counts toward the minimum.
    private static List<Double> finite(final List<MeasuredMetric> metrics) {
        return metrics.stream().map(MeasuredMetric::value).filter(Double::isFinite).toList();
    }

    /// The counts of the metrics by verdict, for the outcome line.
    static Map<String, Integer> counts(final List<MetricResult> metrics) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        metrics.forEach(metric -> counts.merge(metric.verdict(), 1, Integer::sum));
        return counts;
    }

    /// A metric of a case, the case known by its kind too, so that a scenario whose id is a benchmark's is its own.
    private record Key(String caseKind, String caseId, String metric) {
    }

    /// One metric of one case, compared.
    ///
    /// @param caseKind its case's kind, `jmh` or `scenario`, which tells two cases of one id apart
    /// @param valuesA its values in A's completed runs that measured it, in round order
    /// @param valuesB the same under B
    /// @param medianA the median of A's values, `NaN` for none
    /// @param medianB the median of B's values, `NaN` for none
    /// @param limit the limit B's median was judged against, if it was judged
    /// @param verdict passed, failed, not measured, or recorded for a count
    record MetricResult(String caseKind, String caseId, String metric, MetricKind kind, String unit,
                        List<Double> valuesA, List<Double> valuesB, double medianA, double medianB,
                        OptionalDouble limit, String verdict) {

        MetricResult {
            valuesA = List.copyOf(valuesA);
            valuesB = List.copyOf(valuesB);
        }

        /// B's change from A, relative: `(b − a) / a`; `NaN` where either is not measured or A's is zero.
        double change() {
            return medianA == 0 ? Double.NaN : (medianB - medianA) / medianA;
        }
    }

    /// The comparison's metrics and verdict.
    record Result(List<MetricResult> metrics, String verdict) {

        Result {
            metrics = List.copyOf(metrics);
        }
    }
}
