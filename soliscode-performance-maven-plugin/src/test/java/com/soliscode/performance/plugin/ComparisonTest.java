/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.soliscode.performance.MetricKind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class ComparisonTest {

    private static final String GET = "a.B.get";
    private static final String GET_ID = "a.B.get[mode=avgt,threads=1]";
    private static final String REF_ID = "a.B.ref[mode=avgt,threads=1]";

    @Test
    @DisplayName("A time within its tolerance passes; past it, and with the error intervals apart, it regresses")
    void timeRegression() throws GateException {
        Baseline baseline = baseline(GET_ID, "score", MetricKind.TIME, 100, 1);

        Comparison passing = comparison(List.of(time(GET_ID, 109, 1)), baseline, true);
        assertThat(passing.regressed()).isEmpty();
        Comparison.Result result = passing.compare(Map.of());
        Comparison.MetricResult metric = result.cases().getFirst().metrics().getFirst();
        assertThat(metric.verdict()).isEqualTo(Comparison.PASSED);
        assertThat(metric.limit().getAsDouble()).isCloseTo(110, within(1e-9));
        assertThat(metric.baseline().getAsDouble()).isEqualTo(100);

        Comparison failing = comparison(List.of(time(GET_ID, 130, 1)), baseline, true);
        assertThat(failing.regressed()).extracting(MeasuredCase::id).containsExactly(GET_ID);
        Comparison.Result failed = failing.compare(Map.of());
        assertThat(failed.cases().getFirst().verdict()).isEqualTo(Comparison.FAILED);
        assertThat(failed.failures()).singleElement().satisfies(failure -> {
            assertThat(failure.type()).isEqualTo("regression");
            assertThat(failure.message()).isEqualTo(GET_ID + " score = 130.0 ns, limit 110.0 ns from its baseline "
                + "src/performance/baselines/k.json; re-run it alone: mvn soliscode-performance:run -pl core -am "
                + "-Dsoliscode.performance.include='^a\\.B\\.get$'");
        });
    }

    @Test
    @DisplayName("Past the tolerance but within the two errors, a time does not regress")
    void overlappingErrors() throws GateException {
        Baseline baseline = baseline(GET_ID, "score", MetricKind.TIME, 100, 5);

        assertThat(comparison(List.of(time(GET_ID, 112, 8)), baseline, true).regressed()).isEmpty();
    }

    @Test
    @DisplayName("A rate regresses downward, an allocation and a loss by an absolute tolerance")
    void otherKinds() throws GateException {
        assertThat(comparison(List.of(metric(GET_ID, "score", MetricKind.RATE, 85, 1)),
            baseline(GET_ID, "score", MetricKind.RATE, 100, 1), true).regressed()).hasSize(1);
        assertThat(comparison(List.of(metric(GET_ID, "score", MetricKind.RATE, 95, 1)),
            baseline(GET_ID, "score", MetricKind.RATE, 100, 1), true).regressed()).isEmpty();
        assertThat(comparison(List.of(metric(GET_ID, "a", MetricKind.ALLOCATION, 24.5, 0)),
            baseline(GET_ID, "a", MetricKind.ALLOCATION, 24, 0), true).regressed()).hasSize(1);
        assertThat(comparison(List.of(metric(GET_ID, "loss", MetricKind.LOSS, 1.2, 0.1)),
            baseline(GET_ID, "loss", MetricKind.LOSS, 1, 0), true).regressed()).isEmpty();
        assertThat(Comparison.limit(MetricKind.RATE, 100, 0.1)).isCloseTo(90, within(1e-9));
        assertThat(Comparison.limit(MetricKind.LOSS, 1, 0.5)).isEqualTo(1.5);
    }

    @Test
    @DisplayName("A rate within the errors does not regress; a baseline without an error counts it as none")
    void regressionEdges() throws GateException {
        assertThat(comparison(List.of(metric(GET_ID, "score", MetricKind.RATE, 85, 10)),
            baseline(GET_ID, "score", MetricKind.RATE, 100, 1), true).regressed()).isEmpty();
        assertThat(comparison(List.of(time(GET_ID, 130, 1)),
            baseline(GET_ID, "score", MetricKind.TIME, 100, Double.NaN), true).regressed()).hasSize(1);
        assertThat(comparison(List.of(metric(GET_ID, "score", MetricKind.COUNT, 300, 0)),
            baseline(GET_ID, "score", MetricKind.COUNT, 1, 0), true).regressed()).isEmpty();
    }

    @Test
    @DisplayName("A case that regresses fails only if its re-measure regresses too")
    void remeasure() throws GateException {
        Baseline baseline = baseline(GET_ID, "score", MetricKind.TIME, 100, 1);
        Comparison comparison = comparison(List.of(time(GET_ID, 130, 1)), baseline, true);

        Comparison.Result passed = comparison.compare(Map.of(GET_ID, time(GET_ID, 101, 1)));
        assertThat(passed.cases().getFirst().verdict()).isEqualTo(Comparison.PASSED);
        assertThat(passed.cases().getFirst().remeasured()).isPresent();
        Comparison.Result failed = comparison.compare(Map.of(GET_ID, time(GET_ID, 131, 1)));
        assertThat(failed.cases().getFirst().verdict()).isEqualTo(Comparison.FAILED);
        assertThat(failed.failures().getFirst().message()).startsWith(GET_ID + " score = 131.0 ns");
    }

    @Test
    @DisplayName("A re-measure that is too noisy makes the case too noisy, never passed")
    void noisyRemeasure() throws GateException {
        Comparison comparison = comparison(List.of(time(GET_ID, 130, 1)),
            baseline(GET_ID, "score", MetricKind.TIME, 100, 1), true);

        Comparison.Result result = comparison.compare(Map.of(GET_ID, time(GET_ID, 130, 40)));

        assertThat(result.cases().getFirst().verdict()).isEqualTo(Comparison.TOO_NOISY);
        assertThat(result.tooNoisy()).containsExactly(GET_ID);
        assertThat(result.failures()).isEmpty();
    }

    @Test
    @DisplayName("A factor on a case whose re-measure was too noisy is too noisy, whatever the cases' order")
    void noisyReferenceFirst() throws GateException {
        MeasuredCase get = withLimits(time(GET_ID, 1, 0), new Limits(List.of(new Limits.Factor("score", REF_ID, 1.2,
            "@Factor")), List.of(), Double.NaN, Double.NaN, Double.NaN));
        Comparison comparison = comparison(List.of(get, time(REF_ID, 130, 1)),
            baseline(REF_ID, "score", MetricKind.TIME, 100, 1), true);

        Comparison.Result result = comparison.compare(Map.of(REF_ID, time(REF_ID, 130, 40)));

        assertThat(result.cases().getFirst().checks().getFirst().verdict()).isEqualTo(Comparison.TOO_NOISY);
        assertThat(result.tooNoisy()).containsExactly(REF_ID);
    }

    @Test
    @DisplayName("A re-measure with any metric too noisy makes the case too noisy, even one that did not regress")
    void noisyOtherMetric() throws GateException {
        MeasuredCase first = MeasuredCase.of(GET_ID, "jmh", GET, List.of(time(GET_ID, 130, 1).metrics().getFirst(),
            new MeasuredMetric("loss", MetricKind.LOSS, "points", 1, 0, 10, "points")), Limits.NONE, List.of());
        MeasuredCase again = MeasuredCase.of(GET_ID, "jmh", GET, List.of(time(GET_ID, 101, 1).metrics().getFirst(),
            new MeasuredMetric("loss", MetricKind.LOSS, "points", 1, 3, 10, "points")), Limits.NONE, List.of());

        Comparison.Result result = comparison(List.of(first), baseline(GET_ID, "score", MetricKind.TIME, 100, 1), true)
            .compare(Map.of(GET_ID, again));

        assertThat(result.tooNoisy()).containsExactly(GET_ID);
    }

    @Test
    @DisplayName("A bound holds on the re-measure too; a bound goes by its metric's kind, not its name")
    void boundsOnRemeasure() throws GateException {
        Limits limits = new Limits(List.of(), List.of(new Limits.Bound(RawOutput.ALLOCATION, 1, "@AllocationBound")),
            Double.NaN, Double.NaN, Double.NaN);
        MeasuredCase first = MeasuredCase.of(GET_ID, "jmh", GET, List.of(time(GET_ID, 130, 1).metrics().getFirst(),
            new MeasuredMetric(RawOutput.ALLOCATION, MetricKind.ALLOCATION, "B/op", 0, 0, 10, "B/op")), limits,
            List.of());
        MeasuredCase again = MeasuredCase.of(GET_ID, "jmh", GET, List.of(time(GET_ID, 101, 1).metrics().getFirst(),
            new MeasuredMetric(RawOutput.ALLOCATION, MetricKind.ALLOCATION, "B/op", 24, 0, 10, "B/op")), limits,
            List.of());
        Comparison.Result result = comparison(List.of(first), baseline(GET_ID, "score", MetricKind.TIME, 100, 1), true)
            .compare(Map.of(GET_ID, again));
        assertThat(result.cases().getFirst().checks()).extracting(Comparison.Check::verdict)
            .containsExactly(Comparison.PASSED, Comparison.FAILED);

        MeasuredCase named = withLimits(metric(GET_ID, RawOutput.ALLOCATION, MetricKind.TIME, 50, 0), limits);
        assertThat(comparison(List.of(named), null, false).compare(Map.of()).cases().getFirst().checks().getFirst()
            .verdict()).isEqualTo(Comparison.NOT_JUDGED);
    }

    @Test
    @DisplayName("A threshold holds on a re-measure too")
    void thresholdOnRemeasure() throws GateException {
        Comparison comparison = new Comparison(new Comparison.Inputs(List.of(time(GET_ID, 130, 1)),
            Optional.of(baseline(GET_ID, "score", MetricKind.TIME, 100, 1)), Path.of("k.json"), Tolerances.DEFAULT,
            List.of(new Threshold(GET_ID, "score", 135, List.of("k"))), "k", true, true, "core"));

        Comparison.Result result = comparison.compare(Map.of(GET_ID, time(GET_ID, 140, 1)));

        assertThat(result.thresholds().getFirst().verdict()).isEqualTo(Comparison.FAILED);
        assertThat(result.thresholds().getFirst().actual()).isEqualTo(140);
    }

    @Test
    @DisplayName("A factor between metrics of two kinds is refused")
    void factorKinds() throws GateException {
        MeasuredCase get = withLimits(time(GET_ID, 1, 0), new Limits(List.of(new Limits.Factor("score", REF_ID, 2,
            "f")), List.of(), Double.NaN, Double.NaN, Double.NaN));

        assertThatThrownBy(() -> comparison(List.of(get, metric(REF_ID, "score", MetricKind.ALLOCATION, 1, 0)), null,
            true).compare(Map.of())).isInstanceOf(GateException.class)
            .hasMessageContaining("a factor compares one kind with itself");
    }

    @Test
    @DisplayName("A case too noisy is not compared, and neither is a factor on it; its bounds still are")
    void tooNoisy() throws GateException {
        MeasuredCase noisy = MeasuredCase.of(GET_ID, "jmh", GET, List.of(new MeasuredMetric("score",
            MetricKind.TIME, "ns", 100, 20, 5, "ns/op"), new MeasuredMetric(RawOutput.ALLOCATION,
            MetricKind.ALLOCATION, "B/op", 30, 0, 5, "B/op")), new Limits(List.of(new Limits.Factor("score", REF_ID,
            1.2, "@Factor")), List.of(new Limits.Bound(RawOutput.ALLOCATION, 1, "@AllocationBound")), Double.NaN,
            Double.NaN, Double.NaN), List.of());

        Comparison.Result result = comparison(List.of(noisy, time(REF_ID, 1, 0.01)),
            baseline(GET_ID, "score", MetricKind.TIME, 10, 0), true).compare(Map.of());

        Comparison.CaseResult first = result.cases().getFirst();
        assertThat(first.metrics().getFirst().verdict()).isEqualTo(Comparison.TOO_NOISY);
        assertThat(first.checks()).extracting(Comparison.Check::verdict)
            .containsExactly(Comparison.TOO_NOISY, Comparison.FAILED);
        assertThat(result.tooNoisy()).containsExactly(GET_ID);
        assertThat(result.failures()).extracting(Comparison.Failure::type).containsExactly("bound");
    }

    @Test
    @DisplayName("Too few samples, an error not finite, or one wider than the tolerance is too noisy; a count never")
    void noisyRules() {
        Tolerances t = Tolerances.DEFAULT;
        assertThat(Comparison.noisy(new MeasuredMetric("s", MetricKind.TIME, "ns", 1, 0, 4, "ns"), t)).isTrue();
        assertThat(Comparison.noisy(new MeasuredMetric("s", MetricKind.TIME, "ns", 1, Double.NaN, 9, "ns"), t))
            .isTrue();
        assertThat(Comparison.noisy(new MeasuredMetric("s", MetricKind.TIME, "ns", 0, 0.1, 9, "ns"), t)).isTrue();
        assertThat(Comparison.noisy(new MeasuredMetric("s", MetricKind.TIME, "ns", 0, 0, 9, "ns"), t)).isFalse();
        assertThat(Comparison.noisy(new MeasuredMetric("s", MetricKind.RATE, "ops/s", 100, 11, 9, "ops/s"), t))
            .isTrue();
        assertThat(Comparison.noisy(new MeasuredMetric("a", MetricKind.ALLOCATION, "B/op", 100, 0.02, 9, "B/op"), t))
            .isTrue();
        assertThat(Comparison.noisy(new MeasuredMetric("c", MetricKind.COUNT, "gcs", 1, Double.NaN, 1, "gcs"), t))
            .isFalse();
    }

    @Test
    @DisplayName("A case's own tolerance applies, and one past its ceiling is refused")
    void ownTolerance() throws GateException {
        MeasuredCase loose = MeasuredCase.of(GET_ID, "jmh", GET, List.of(new MeasuredMetric("score",
            MetricKind.TIME, "ns", 120, 1, 10, "ns")), new Limits(List.of(), List.of(), 0.25, Double.NaN,
            Double.NaN), List.of());
        assertThat(comparison(List.of(loose), baseline(GET_ID, "score", MetricKind.TIME, 100, 1), true).regressed())
            .isEmpty();

        MeasuredCase tooLoose = MeasuredCase.of(GET_ID, "jmh", GET, loose.metrics(), new Limits(List.of(),
            List.of(), 0.3, Double.NaN, Double.NaN), List.of());
        assertThatThrownBy(() -> comparison(List.of(tooLoose), null, true)).isInstanceOf(GateException.class)
            .hasMessageContaining("the case " + GET_ID + "'s @Tolerance sets the time tolerance to 0.3")
            .hasMessageContaining("ceiling for it is 0.25");
    }

    @Test
    @DisplayName("Not judged, no baseline, missing from it and changed are each named, never passed or failed")
    void notCompared() throws GateException {
        Baseline baseline = baseline(GET_ID, "score", MetricKind.TIME, 100, 1);
        assertThat(verdict(comparison(List.of(time(GET_ID, 300, 1)), baseline, false))).isEqualTo(
            Comparison.NOT_JUDGED);
        assertThat(verdict(comparison(List.of(time(GET_ID, 300, 1)), null, true))).isEqualTo(Comparison.NO_BASELINE);
        assertThat(verdict(comparison(List.of(time(REF_ID, 300, 1)), baseline, true))).isEqualTo(Comparison.MISSING);
        MeasuredCase changed = MeasuredCase.of(GET_ID, "jmh", GET, time(GET_ID, 300, 1).metrics(), Limits.NONE,
            List.of("-XX:+UseParallelGC"));
        Comparison comparison = comparison(List.of(changed), baseline, true);
        assertThat(comparison.regressed()).isEmpty();
        assertThat(verdict(comparison)).isEqualTo(Comparison.CHANGED);
        assertThat(comparison.compare(Map.of()).changed()).containsExactly(GET_ID);
        MeasuredCase kind = MeasuredCase.of(GET_ID, "jmh", GET, List.of(metric(GET_ID, "score", MetricKind.RATE,
            1, 0).metrics().getFirst()), Limits.NONE, List.of());
        assertThat(verdict(comparison(List.of(kind), baseline, true))).isEqualTo(Comparison.CHANGED);
        MeasuredCase count = metric(GET_ID, "score", MetricKind.COUNT, 3, 0);
        assertThat(verdict(comparison(List.of(count), baseline, true))).isEqualTo(Comparison.RECORDED);
    }

    @Test
    @DisplayName("A case or metric missing from the baseline, and a stale entry, are found; a count is never missing")
    void coverage() throws GateException {
        Baseline baseline = new Baseline("k", Map.of(), List.of(), Map.of(
            GET_ID, Baseline.Entry.of(List.of(), Map.of("score", value(MetricKind.TIME, 100, 1),
                "p99", value(MetricKind.TIME, 1, 0))),
            "a.B.gone[mode=avgt,threads=1]", Baseline.Entry.of(List.of(), Map.of())));
        MeasuredCase get = MeasuredCase.of(GET_ID, "jmh", GET, List.of(time(GET_ID, 100, 1).metrics().getFirst(),
            new MeasuredMetric("gc", MetricKind.COUNT, "gcs", 2, 0, 5, "gcs"),
            new MeasuredMetric("p50", MetricKind.TIME, "ns", 1, 0, 5, "ns")), Limits.NONE, List.of());

        Comparison.Result full = comparison(List.of(get, time(REF_ID, 1, 0)), baseline, true).compare(Map.of());

        assertThat(full.missing()).containsExactly(GET_ID + " p50", REF_ID);
        assertThat(full.stale()).containsExactly(GET_ID + " p99", "a.B.gone[mode=avgt,threads=1]");
        Comparison.Result filtered = new Comparison(new Comparison.Inputs(List.of(get), Optional.of(baseline),
            Path.of("k.json"), Tolerances.DEFAULT, List.of(), "k", true, false, "core")).compare(Map.of());
        assertThat(filtered.stale()).isEmpty();
    }

    @Test
    @DisplayName("A factor holds against its reference in the same run, on a time and, inverted, on a rate")
    void factors() throws GateException {
        assertThat(factorVerdict(MetricKind.TIME, 110, 100)).isEqualTo(Comparison.PASSED);
        assertThat(factorVerdict(MetricKind.TIME, 200, 100)).isEqualTo(Comparison.FAILED);
        assertThat(factorVerdict(MetricKind.RATE, 90, 100)).isEqualTo(Comparison.PASSED);
        assertThat(factorVerdict(MetricKind.RATE, 50, 100)).isEqualTo(Comparison.FAILED);
    }

    @Test
    @DisplayName("A factor's reference missing from a full run is refused; in a filtered run it is not evaluated")
    void missingReference() throws GateException {
        MeasuredCase get = withLimits(time(GET_ID, 1, 0), new Limits(List.of(new Limits.Factor("score", "a.B.typo[]",
            1.2, "@Factor(reference = \"typo\", max = 1.2)")), List.of(), Double.NaN, Double.NaN, Double.NaN));

        assertThatThrownBy(() -> comparison(List.of(get), null, true).compare(Map.of()))
            .isInstanceOf(GateException.class).hasMessageContaining("a.B.typo[] is not a case of this run");
        Comparison filtered = new Comparison(new Comparison.Inputs(List.of(get), Optional.empty(), Path.of("k.json"),
            Tolerances.DEFAULT, List.of(), "k", true, false, "core"));
        assertThat(filtered.compare(Map.of()).cases().getFirst().checks().getFirst().verdict())
            .isEqualTo(Comparison.NOT_EVALUATED);
    }

    @Test
    @DisplayName("A factor is not judged when timings are not; a metric it needs that is missing fails")
    void factorEdges() throws GateException {
        Limits factor = new Limits(List.of(new Limits.Factor("p99", REF_ID, 2, "f")), List.of(), Double.NaN,
            Double.NaN, Double.NaN);
        MeasuredCase get = withLimits(time(GET_ID, 1, 0), factor);
        assertThat(comparison(List.of(get, time(REF_ID, 1, 0)), null, false).compare(Map.of()).cases().getFirst()
            .checks().getFirst().verdict()).isEqualTo(Comparison.NOT_JUDGED);
        Comparison.Result missing = comparison(List.of(get, time(REF_ID, 1, 0)), null, true).compare(Map.of());
        assertThat(missing.failures()).singleElement().satisfies(failure -> assertThat(failure.message())
            .contains("has no metric p99, which its factor f needs"));
    }

    @Test
    @DisplayName("An allocation bound is checked on every run; another bound only where timings are judged")
    void bounds() throws GateException {
        Limits limits = new Limits(List.of(), List.of(new Limits.Bound(RawOutput.ALLOCATION, 1, "@AllocationBound"),
            new Limits.Bound("score", 10, "the scenario's bound")), Double.NaN, Double.NaN, Double.NaN);
        MeasuredCase withAllocation = MeasuredCase.of(GET_ID, "jmh", GET, List.of(time(GET_ID, 50, 0).metrics()
            .getFirst(), new MeasuredMetric(RawOutput.ALLOCATION, MetricKind.ALLOCATION, "B/op", 24, 0, 5, "B/op")),
            limits, List.of());

        assertThat(comparison(List.of(withAllocation), null, false).compare(Map.of()).cases().getFirst().checks())
            .extracting(Comparison.Check::verdict).containsExactly(Comparison.FAILED, Comparison.NOT_JUDGED);
        assertThat(comparison(List.of(withAllocation), null, true).compare(Map.of()).failures())
            .extracting(Comparison.Failure::type).containsExactly("bound", "bound");
        assertThat(comparison(List.of(withLimits(time(GET_ID, 1, 0), limits)), null, false).compare(Map.of())
            .failures()).extracting(Comparison.Failure::message).anySatisfy(message -> assertThat(message)
                .contains("has no metric gc.alloc.rate.norm, which its bound @AllocationBound needs"));
        Limits missing = new Limits(List.of(), List.of(new Limits.Bound("bytesPerOp", 1, "the scenario's bound")),
            Double.NaN, Double.NaN, Double.NaN);
        assertThat(comparison(List.of(withLimits(time(GET_ID, 1, 0), missing)), null, false).compare(Map.of())
            .failures()).as("a missing bound metric fails on a run not judged").hasSize(1);
    }

    @Test
    @DisplayName("A threshold applies on the host keys it names; one on a case a full run lacks is refused")
    void thresholds() throws GateException {
        List<MeasuredCase> cases = List.of(time(GET_ID, 50, 0), metric(REF_ID, "score", MetricKind.RATE, 50, 0));
        Comparison comparison = new Comparison(new Comparison.Inputs(cases, Optional.empty(), Path.of("k.json"),
            Tolerances.DEFAULT, List.of(new Threshold(GET_ID, "score", 40, List.of("k")),
            new Threshold(REF_ID, "score", 40, List.of("k")), new Threshold(GET_ID, "score", 40, List.of("other"))),
            "k", true, true, "core"));

        assertThat(comparison.compare(Map.of()).thresholds()).extracting(Comparison.Check::verdict)
            .containsExactly(Comparison.FAILED, Comparison.PASSED, Comparison.NOT_APPLIED);
        assertThat(new Comparison(new Comparison.Inputs(cases, Optional.empty(), Path.of("k.json"),
            Tolerances.DEFAULT, List.of(new Threshold(GET_ID, "score", 40, List.of("k"))), "k", false, true, "core"))
            .compare(Map.of()).thresholds().getFirst().verdict()).isEqualTo(Comparison.NOT_JUDGED);
        assertThatThrownBy(() -> new Comparison(new Comparison.Inputs(cases, Optional.empty(), Path.of("k.json"),
            Tolerances.DEFAULT, List.of(new Threshold("gone[]", "score", 1, List.of("k"))), "k", true, true, "core"))
            .compare(Map.of())).isInstanceOf(GateException.class)
            .hasMessageContaining("which this run did not measure");
        assertThat(new Comparison(new Comparison.Inputs(cases, Optional.empty(), Path.of("k.json"),
            Tolerances.DEFAULT, List.of(new Threshold("gone[]", "score", 1, List.of("k"))), "k", true, false, "core"))
            .compare(Map.of()).thresholds().getFirst().verdict()).isEqualTo(Comparison.NOT_EVALUATED);
    }

    private static String factorVerdict(final MetricKind kind, final double value, final double reference)
        throws GateException {
        MeasuredCase get = withLimits(metric(GET_ID, "score", kind, value, 0), new Limits(List.of(new Limits.Factor(
            "score", REF_ID, 1.2, "@Factor")), List.of(), Double.NaN, Double.NaN, Double.NaN));
        Comparison.Result result = comparison(List.of(get, metric(REF_ID, "score", kind, reference, 0)), null, true)
            .compare(Map.of());
        return result.cases().getFirst().checks().getFirst().verdict();
    }

    private static String verdict(final Comparison comparison) throws GateException {
        return comparison.compare(Map.of()).cases().getFirst().metrics().getFirst().verdict();
    }

    private static Comparison comparison(final List<MeasuredCase> cases, final Baseline baseline,
                                         final boolean judged) throws GateException {
        return new Comparison(new Comparison.Inputs(cases, Optional.ofNullable(baseline),
            Path.of("src/performance/baselines/k.json"), Tolerances.DEFAULT, List.of(), "k", judged, true, "core"));
    }

    private static MeasuredCase withLimits(final MeasuredCase measured, final Limits limits) {
        return MeasuredCase.of(measured.id(), measured.kind(), measured.name(), measured.metrics(), limits,
            measured.jvmOptions());
    }

    static MeasuredCase time(final String id, final double value, final double error) {
        return metric(id, "score", MetricKind.TIME, value, error);
    }

    static MeasuredCase metric(final String id, final String name, final MetricKind kind, final double value,
                               final double error) {
        return MeasuredCase.of(id, "jmh", id.substring(0, id.indexOf('[')), List.of(new MeasuredMetric(name, kind,
            kind.canonicalUnit(), value, error, 10, kind.canonicalUnit())), Limits.NONE, List.of());
    }

    static Baseline baseline(final String id, final String metric, final MetricKind kind, final double value,
                             final double error) {
        return new Baseline("k", Map.of(), List.of(), Map.of(id, Baseline.Entry.of(List.of(),
            Map.of(metric, value(kind, value, error)))));
    }

    static Baseline.Value value(final MetricKind kind, final double value, final double error) {
        return new Baseline.Value(kind, value, error, 10, "run", "commit", "date");
    }
}
