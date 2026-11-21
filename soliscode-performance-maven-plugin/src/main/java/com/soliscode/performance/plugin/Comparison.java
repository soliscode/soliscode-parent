/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.TreeSet;

import com.soliscode.performance.MetricKind;

/// Compares a run's cases with the module's limits and its baseline, by the rules of design.md, section 6.3: too
/// noisy, regression (with its re-measure), factor, bound, threshold; and finds the cases and metrics the baseline does
/// not cover (section 6.4).
final class Comparison {

    /// A verdict.
    static final String PASSED = "passed";
    static final String FAILED = "failed";
    static final String TOO_NOISY = "too noisy";
    static final String NOT_JUDGED = "not judged";
    static final String NO_BASELINE = "no baseline";
    static final String MISSING = "missing from baseline";
    static final String CHANGED = "changed";
    static final String RECORDED = "recorded";
    static final String NOT_EVALUATED = "not evaluated";
    static final String NOT_APPLIED = "not applied on this host";

    /// The minimum of samples a metric's error needs (design.md, section 4.1).
    static final int MINIMUM_SAMPLES = 5;

    private final Inputs inputs;
    private final Map<String, MeasuredCase> byId = new LinkedHashMap<>();
    private final Map<String, Tolerances> tolerances = new LinkedHashMap<>();
    private final Set<String> tooNoisy = new TreeSet<>();
    private final Map<String, MeasuredCase> remeasures = new LinkedHashMap<>();

    /// Prepares the comparison, refusing a case's tolerance past its ceiling.
    Comparison(final Inputs given) throws GateException {
        this.inputs = given;
        for (final MeasuredCase measured : given.cases()) {
            byId.put(measured.id(), measured);
            Limits limits = measured.limits();
            Tolerances own = given.module().over(limits.time(), limits.allocation(), limits.loss(),
                "the case " + measured.id() + "'s @Tolerance");
            tolerances.put(measured.id(), own);
            if (measured.metrics().stream().anyMatch(metric -> noisy(metric, own))) {
                tooNoisy.add(measured.id());
            }
        }
    }

    /// The cases whose first measurement regressed, which are measured again (design.md, section 6.3 rule 3).
    List<MeasuredCase> regressed() {
        List<MeasuredCase> regressed = new ArrayList<>();
        for (final MeasuredCase measured : inputs.cases()) {
            if (comparable(measured) && measured.metrics().stream().anyMatch(metric -> regresses(measured, metric))) {
                regressed.add(measured);
            }
        }
        return regressed;
    }

    /// Compares every case, with the re-measures of the regressed ones.
    Result compare(final Map<String, MeasuredCase> remeasured) throws GateException {
        this.remeasures.putAll(remeasured);
        for (final MeasuredCase measured : inputs.cases()) {
            Optional.ofNullable(remeasured.get(measured.id())).ifPresent(again -> noisyAgain(measured, again));
        }
        List<CaseResult> results = new ArrayList<>();
        for (final MeasuredCase measured : inputs.cases()) {
            results.add(compare(measured, Optional.ofNullable(remeasured.get(measured.id()))));
        }
        List<Check> thresholds = new ArrayList<>();
        for (final Threshold threshold : inputs.thresholds()) {
            thresholds.add(threshold(threshold));
        }
        Coverage coverage = coverage();
        return new Result(results, thresholds, coverage.missing(), coverage.stale(), coverage.changed(),
            List.copyOf(tooNoisy));
    }

    /// A regressed case whose second measurement has any metric too noisy is too noisy, as rule 1 is case-wide, decided
    /// before any factor is judged.
    private void noisyAgain(final MeasuredCase measured, final MeasuredCase again) {
        Tolerances own = tolerances.getOrDefault(measured.id(), inputs.module());
        if (comparable(measured) && measured.metrics().stream().anyMatch(metric -> regresses(measured, metric))
            && again.metrics().stream().anyMatch(other -> noisy(other, own))) {
            tooNoisy.add(measured.id());
        }
    }

    private CaseResult compare(final MeasuredCase measured, final Optional<MeasuredCase> again)
        throws GateException {
        List<MetricResult> metrics = new ArrayList<>();
        for (final MeasuredMetric metric : measured.metrics()) {
            metrics.add(metric(measured, metric, again));
        }
        List<Check> checks = new ArrayList<>();
        for (final Limits.Factor factor : measured.limits().factors()) {
            checks.add(factor(measured, factor));
        }
        for (final Limits.Bound bound : measured.limits().bounds()) {
            checks.add(bound(measured, bound, ""));
            // the second measurement is what a baseline records, so its bounds hold too
            if (again.isPresent()) {
                checks.add(bound(again.get(), bound, ", re-measured"));
            }
        }
        boolean failed = metrics.stream().anyMatch(metric -> FAILED.equals(metric.verdict()))
            || checks.stream().anyMatch(check -> FAILED.equals(check.verdict()));
        String verdict = failed ? FAILED : tooNoisy.contains(measured.id()) ? TOO_NOISY : PASSED;
        return new CaseResult(measured, again, metrics, checks, verdict);
    }

    private MetricResult metric(final MeasuredCase measured, final MeasuredMetric metric,
                                final Optional<MeasuredCase> again) {
        Optional<Baseline.Value> base = baseValue(measured, metric);
        OptionalDouble baseValue = base.map(value -> OptionalDouble.of(value.value())).orElse(OptionalDouble.empty());
        String verdict = verdict(measured, metric, base);
        if (!PASSED.equals(verdict)) {
            return new MetricResult(metric, baseValue, OptionalDouble.empty(), "", verdict, "");
        }
        double limit = limit(metric.kind(), base.orElseThrow().value(), tolerance(measured, metric));
        boolean first = regresses(measured, metric);
        // a second measurement too noisy made the case too noisy already (noisyAgain), so verdict() returned that
        Optional<MeasuredMetric> second = first ? again.flatMap(other -> other.metric(metric.name()))
            : Optional.empty();
        boolean regressedAgain = second.map(other -> regresses(measured, other)).orElse(first);
        String failed = first && regressedAgain ? FAILED : PASSED;
        String message = FAILED.equals(failed) ? failure(measured, again.flatMap(other -> other.metric(metric.name()))
            .orElse(metric), limit, "its baseline " + inputs.baselineFile()) : "";
        return new MetricResult(metric, baseValue, OptionalDouble.of(limit), inputs.baselineFile().toString(), failed,
            message);
    }

    /// The verdict before any regression is judged: passed means the metric is compared.
    private String verdict(final MeasuredCase measured, final MeasuredMetric metric,
                           final Optional<Baseline.Value> base) {
        if (metric.kind() == MetricKind.COUNT) {
            return RECORDED;
        }
        if (tooNoisy.contains(measured.id())) {
            return TOO_NOISY;
        }
        if (!inputs.judged()) {
            return NOT_JUDGED;
        }
        return comparedVerdict(measured, base);
    }

    private String comparedVerdict(final MeasuredCase measured, final Optional<Baseline.Value> base) {
        if (inputs.baseline().isEmpty()) {
            return NO_BASELINE;
        }
        if (changed(measured)) {
            return CHANGED;
        }
        return base.isPresent() ? PASSED : MISSING;
    }

    private Optional<Baseline.Value> baseValue(final MeasuredCase measured, final MeasuredMetric metric) {
        return inputs.baseline().map(baseline -> baseline.cases().get(measured.id()))
            .map(entry -> entry.metrics().get(metric.name()));
    }

    /// Whether the case is compared at all: judged, not too noisy, with an entry measured under its options.
    private boolean comparable(final MeasuredCase measured) {
        return inputs.judged() && !tooNoisy.contains(measured.id()) && inputs.baseline().isPresent()
            && !changed(measured);
    }

    /// Whether the case's entry was measured under other options or another collector, or a metric of it as another
    /// kind.
    private boolean changed(final MeasuredCase measured) {
        Baseline.Entry entry = inputs.baseline().map(baseline -> baseline.cases().get(measured.id())).orElse(null);
        if (entry == null) {
            return false;
        }
        return !entry.jvmOptions().equals(measured.jvmOptions()) || !entry.gc().equals(measured.gc())
            || measured.metrics().stream()
            .anyMatch(metric -> entry.metrics().containsKey(metric.name())
                && entry.metrics().get(metric.name()).kind() != metric.kind());
    }

    /// Rule 2: worse past the tolerance, and the two error intervals apart.
    private boolean regresses(final MeasuredCase measured, final MeasuredMetric metric) {
        Optional<Baseline.Value> base = baseValue(measured, metric);
        if (base.isEmpty() || metric.kind() == MetricKind.COUNT) {
            return false;
        }
        double v = metric.value();
        double e = metric.error();
        double b = base.get().value();
        double eb = Double.isFinite(base.get().error()) ? base.get().error() : 0;
        double limit = limit(metric.kind(), b, tolerance(measured, metric));
        return metric.kind() == MetricKind.RATE ? v < limit && v + e < b - eb : v > limit && v - e > b + eb;
    }

    private double tolerance(final MeasuredCase measured, final MeasuredMetric metric) {
        return tolerances.getOrDefault(measured.id(), inputs.module()).of(metric.kind());
    }

    /// The limit a metric is judged against: relative on time and rate, absolute on allocation and loss.
    static double limit(final MetricKind kind, final double base, final double tolerance) {
        return switch (kind) {
            case TIME -> base * (1 + tolerance);
            case RATE -> base * (1 - tolerance);
            case ALLOCATION, LOSS, COUNT -> base + tolerance;
        };
    }

    /// Rule 1: too few samples, an error that is not finite, or one wider than the tolerance.
    static boolean noisy(final MeasuredMetric metric, final Tolerances tolerances) {
        if (metric.kind() == MetricKind.COUNT) {
            return false;
        }
        if (metric.samples() < MINIMUM_SAMPLES || !Double.isFinite(metric.error())) {
            return true;
        }
        double t = tolerances.of(metric.kind());
        if (metric.kind() == MetricKind.TIME || metric.kind() == MetricKind.RATE) {
            return metric.value() == 0 ? metric.error() > 0 : metric.error() / Math.abs(metric.value()) > t;
        }
        return metric.error() > t;
    }

    /// Rule 4: a factor against another case of the same run, judged where timings are.
    private Check factor(final MeasuredCase measured, final Limits.Factor factor) throws GateException {
        MeasuredCase reference = byId.get(factor.reference());
        String what = "factor " + factor.source();
        if (reference == null) {
            if (inputs.full()) {
                throw new GateException("the case " + measured.id() + " declares " + factor.source() + ", but "
                    + factor.reference() + " is not a case of this run: a misspelt, renamed or removed reference "
                    + "would drop the factor silently");
            }
            return Check.of("factor", measured, factor.metric(), what, NOT_EVALUATED);
        }
        refuseKinds(measured, reference, factor);
        if (!inputs.judged()) {
            return Check.of("factor", measured, factor.metric(), what, NOT_JUDGED);
        }
        if (tooNoisy.contains(measured.id()) || tooNoisy.contains(reference.id())) {
            return Check.of("factor", measured, factor.metric(), what, TOO_NOISY);
        }
        return judgeFactor(measured, reference, factor, what);
    }

    /// A factor between metrics of two kinds is refused on every run, as a missing reference is.
    private static void refuseKinds(final MeasuredCase measured, final MeasuredCase reference,
                                    final Limits.Factor factor) throws GateException {
        Optional<MeasuredMetric> own = measured.metric(factor.metric());
        Optional<MeasuredMetric> theirs = reference.metric(factor.metric());
        if (own.isPresent() && theirs.isPresent() && own.get().kind() != theirs.get().kind()) {
            throw new GateException("the case " + measured.id() + " declares " + factor.source() + " on its metric "
                + factor.metric() + ", a " + Units.name(own.get().kind()) + " metric, but " + reference.id()
                + "'s is a " + Units.name(theirs.get().kind()) + " metric: a factor compares one kind with itself");
        }
    }

    private Check judgeFactor(final MeasuredCase measured, final MeasuredCase reference, final Limits.Factor factor,
                              final String what) {
        Optional<MeasuredMetric> own = measured.metric(factor.metric());
        Optional<MeasuredMetric> theirs = reference.metric(factor.metric());
        if (own.isEmpty() || theirs.isEmpty()) {
            return missing("factor", measured, factor.metric(), what);
        }
        double v = own.get().value();
        double ref = theirs.get().value();
        boolean rate = own.get().kind() == MetricKind.RATE;
        double limit = rate ? ref / factor.max() : factor.max() * ref;
        boolean met = rate ? v >= limit : v <= limit;
        String source = factor.source() + " against " + reference.id();
        return new Check("factor", measured.id(), factor.metric(), what, ref == 0 ? Double.NaN : v / ref, limit,
            source, met ? PASSED : FAILED, met ? "" : failure(measured, own.get(), limit, source));
    }

    /// Rule 5: a bound; an allocation bound is checked on every run, another where timings are judged; a bound's metric
    /// that is missing fails on every run, since its kind, and so whether it is an allocation, cannot be known.
    private Check bound(final MeasuredCase measured, final Limits.Bound bound, final String which) {
        String what = "bound " + bound.source() + which;
        Optional<MeasuredMetric> metric = measured.metric(bound.metric());
        if (metric.isEmpty()) {
            return missing("bound", measured, bound.metric(), what);
        }
        if (metric.get().kind() != MetricKind.ALLOCATION && !inputs.judged()) {
            return Check.of("bound", measured, bound.metric(), what, NOT_JUDGED);
        }
        boolean met = metric.get().value() < bound.limit();
        return new Check("bound", measured.id(), bound.metric(), what, metric.get().value(), bound.limit(),
            bound.source() + which, met ? PASSED : FAILED, met ? "" : failure(measured, metric.get(), bound.limit(),
            bound.source() + which));
    }

    /// Rule 6: an absolute threshold, on the host keys it names.
    private Check threshold(final Threshold threshold) throws GateException {
        MeasuredCase measured = byId.get(threshold.caseId());
        String what = "threshold " + Threshold.FILE;
        if (measured == null || measured.metric(threshold.metric()).isEmpty()) {
            if (inputs.full()) {
                throw new GateException(Threshold.FILE + " has a threshold on " + threshold.caseId() + " "
                    + threshold.metric() + ", which this run did not measure: a threshold on a case or metric that "
                    + "is gone would be dropped silently");
            }
            return new Check("threshold", threshold.caseId(), threshold.metric(), what, Double.NaN, threshold.limit(),
                Threshold.FILE.toString(), NOT_EVALUATED, "");
        }
        return judgeThreshold(threshold, measured, measured.metric(threshold.metric()).orElseThrow(), what);
    }

    private Check judgeThreshold(final Threshold threshold, final MeasuredCase measured, final MeasuredMetric metric,
                                 final String what) {
        String verdict = !threshold.hostKeys().contains(inputs.hostKey()) ? NOT_APPLIED
            : !inputs.judged() ? NOT_JUDGED : tooNoisy.contains(measured.id()) ? TOO_NOISY : "";
        if (!verdict.isEmpty()) {
            return new Check("threshold", measured.id(), metric.name(), what, metric.value(), threshold.limit(),
                Threshold.FILE.toString(), verdict, "");
        }
        // the second measurement of a re-measured case is what a baseline records, so it holds the threshold too
        MeasuredMetric judged = Optional.ofNullable(remeasures.get(measured.id())).flatMap(second -> second
            .metric(metric.name())).filter(second -> !within(threshold, second)).orElse(metric);
        boolean met = within(threshold, judged);
        return new Check("threshold", measured.id(), metric.name(), what, judged.value(), threshold.limit(),
            Threshold.FILE.toString(), met ? PASSED : FAILED,
            met ? "" : failure(measured, judged, threshold.limit(), "the threshold in " + Threshold.FILE));
    }

    private static boolean within(final Threshold threshold, final MeasuredMetric metric) {
        return metric.kind() == MetricKind.RATE ? metric.value() >= threshold.limit()
            : metric.value() <= threshold.limit();
    }

    private Check missing(final String type, final MeasuredCase measured, final String metric, final String what) {
        return new Check(type, measured.id(), metric, what, Double.NaN, Double.NaN, what, FAILED,
            "the case " + measured.id() + " has no metric " + metric + ", which its " + what + " needs: a missing "
                + "metric fails; " + rerun(measured));
    }

    /// A failed check's message: the case, the metric, its value, the limit and its source, and the re-run command
    /// (design.md, section 6.3).
    private String failure(final MeasuredCase measured, final MeasuredMetric metric, final double limit,
                           final String source) {
        return measured.id() + " " + metric.name() + " = " + Report.number(metric.value()) + " " + metric.unit()
            + ", limit " + Report.number(limit) + " " + metric.unit() + " from " + source + "; " + rerun(measured);
    }

    private String rerun(final MeasuredCase measured) {
        return "re-run it alone: mvn soliscode-performance:run -pl " + inputs.modulePath() + " -am "
            + "-Dsoliscode.performance.include='^" + measured.name().replaceAll("([\\\\.$^*+?()\\[\\]{}|])", "\\\\$1")
            + "$'";
    }

    private Coverage coverage() {
        List<String> missing = new ArrayList<>();
        List<String> stale = new ArrayList<>();
        List<String> changed = new ArrayList<>();
        if (inputs.baseline().isEmpty()) {
            return new Coverage(missing, stale, changed);
        }
        Map<String, Baseline.Entry> entries = inputs.baseline().get().cases();
        for (final MeasuredCase measured : inputs.cases()) {
            Baseline.Entry entry = entries.get(measured.id());
            if (entry == null) {
                missing.add(measured.id());
            } else {
                covered(measured, entry, missing, stale, changed);
            }
        }
        if (inputs.full()) {
            entries.keySet().stream().filter(id -> !byId.containsKey(id)).forEach(stale::add);
        }
        return new Coverage(missing, stale, changed);
    }

    private void covered(final MeasuredCase measured, final Baseline.Entry entry, final List<String> missing,
                         final List<String> stale, final List<String> changed) {
        if (changed(measured)) {
            changed.add(measured.id());
        }
        for (final MeasuredMetric metric : measured.metrics()) {
            if (metric.kind() != MetricKind.COUNT && !entry.metrics().containsKey(metric.name())) {
                missing.add(measured.id() + " " + metric.name());
            }
        }
        if (inputs.full()) {
            entry.metrics().keySet().stream().filter(name -> measured.metric(name).isEmpty())
                .forEach(name -> stale.add(measured.id() + " " + name));
        }
    }

    /// What the comparison is given.
    ///
    /// @param cases the run's cases
    /// @param baseline the baseline for the run's host key, if one exists
    /// @param baselineFile the baseline's file, for messages
    /// @param module the module's tolerances
    /// @param thresholds the module's thresholds
    /// @param hostKey the run's host key's readable name
    /// @param judged whether timings are judged (design.md, section 6.4)
    /// @param full whether the run was full: no include
    /// @param modulePath the module's path for `-pl`, in the re-run command
    record Inputs(List<MeasuredCase> cases, Optional<Baseline> baseline, java.nio.file.Path baselineFile,
                  Tolerances module, List<Threshold> thresholds, String hostKey, boolean judged, boolean full,
                  String modulePath) {

        Inputs {
            cases = List.copyOf(cases);
            thresholds = List.copyOf(thresholds);
        }
    }

    /// The comparison's result.
    ///
    /// @param cases each case's result
    /// @param thresholds each threshold's check
    /// @param missing the cases, and `case metric`s, with no entry in the baseline
    /// @param stale the baseline's cases, and `case metric`s, this full run did not measure
    /// @param changed the cases whose entry was measured under other options
    /// @param tooNoisy the cases too noisy to compare
    record Result(List<CaseResult> cases, List<Check> thresholds, List<String> missing, List<String> stale,
                  List<String> changed, List<String> tooNoisy) {

        Result {
            cases = List.copyOf(cases);
            thresholds = List.copyOf(thresholds);
            missing = List.copyOf(missing);
            stale = List.copyOf(stale);
            changed = List.copyOf(changed);
            tooNoisy = List.copyOf(tooNoisy);
        }

        /// Every failed check: each regressed metric, then each case's failed checks, then the thresholds'.
        List<Failure> failures() {
            List<Failure> failures = new ArrayList<>();
            for (final CaseResult result : cases) {
                result.metrics().stream().filter(metric -> FAILED.equals(metric.verdict()))
                    .forEach(metric -> failures.add(new Failure("regression", metric.message())));
                result.checks().stream().filter(check -> FAILED.equals(check.verdict()))
                    .forEach(check -> failures.add(new Failure(check.type(), check.message())));
            }
            thresholds.stream().filter(check -> FAILED.equals(check.verdict()))
                .forEach(check -> failures.add(new Failure(check.type(), check.message())));
            return failures;
        }
    }

    /// A failed check: its type (`regression`, `factor`, `bound`, `threshold`) and its message.
    ///
    /// @param type its type
    /// @param message its message
    record Failure(String type, String message) {
    }

    /// One case's result.
    ///
    /// @param measured its first measurement
    /// @param remeasured its second, if it regressed
    /// @param metrics each metric's result, from the first measurement
    /// @param checks its factors and bounds
    /// @param verdict `passed`, `failed` or `too noisy`
    record CaseResult(MeasuredCase measured, Optional<MeasuredCase> remeasured, List<MetricResult> metrics,
                      List<Check> checks, String verdict) {

        CaseResult {
            metrics = List.copyOf(metrics);
            checks = List.copyOf(checks);
        }
    }

    /// One metric's comparison with its baseline.
    ///
    /// @param metric the metric
    /// @param baseline its baseline value, if one exists
    /// @param limit the limit it was judged against, if it was
    /// @param limitSource the limit's source
    /// @param verdict its verdict
    /// @param message the failure's message, or empty
    record MetricResult(MeasuredMetric metric, OptionalDouble baseline, OptionalDouble limit, String limitSource,
                        String verdict, String message) {
    }

    /// A factor, bound or threshold, judged.
    ///
    /// @param type `factor`, `bound` or `threshold`
    /// @param caseId the case
    /// @param metric the metric
    /// @param what the check, for the report
    /// @param actual the value judged: the ratio of a factor, the metric's value of a bound or threshold
    /// @param limit the limit
    /// @param source the limit's source
    /// @param verdict its verdict
    /// @param message the failure's message, or empty
    record Check(String type, String caseId, String metric, String what, double actual, double limit, String source,
                 String verdict, String message) {

        static Check of(final String type, final MeasuredCase measured, final String metric, final String what,
                        final String verdict) {
            return new Check(type, measured.id(), metric, what, Double.NaN, Double.NaN, what, verdict, "");
        }
    }

    private record Coverage(List<String> missing, List<String> stale, List<String> changed) {
    }
}
