/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.soliscode.performance.MetricKind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class AbComparisonTest {

    private static final String GET = "a.B.get[mode=avgt,threads=1]";
    private static final String PUT = "a.B.put[mode=avgt,threads=1]";

    @Test
    @DisplayName("By default time and rate are judged by the time tolerance, allocation and loss by their own")
    void defaultRules() throws GateException {
        ComparisonRules rules = ComparisonRules.of(Map.of(), Map.of());

        assertThat(rules.limit(MetricKind.TIME, 100).getAsDouble()).isCloseTo(110, within(1e-9));
        assertThat(rules.worse(MetricKind.TIME, 100, 110)).isFalse();
        assertThat(rules.worse(MetricKind.TIME, 100, 110.1)).isTrue();
        assertThat(rules.limit(MetricKind.RATE, 1000).getAsDouble()).isCloseTo(900, within(1e-9));
        assertThat(rules.worse(MetricKind.RATE, 1000, 900)).isFalse();
        assertThat(rules.worse(MetricKind.RATE, 1000, 899)).isTrue();
        assertThat(rules.limit(MetricKind.ALLOCATION, 24).getAsDouble()).isCloseTo(24.01, within(1e-9));
        assertThat(rules.worse(MetricKind.ALLOCATION, 24, 24.02)).isTrue();
        assertThat(rules.limit(MetricKind.LOSS, 1).getAsDouble()).isCloseTo(1.5, within(1e-9));
        assertThat(rules.worse(MetricKind.LOSS, 1, 1.4)).isFalse();
        assertThat(rules.limit(MetricKind.COUNT, 5)).isEmpty();
        assertThat(rules.worse(MetricKind.COUNT, 5, 500)).isFalse();
        assertThat(rules.rules().values()).allSatisfy(rule -> assertThat(rule.source())
            .isEqualTo(ComparisonRules.DEFAULT));
    }

    @Test
    @DisplayName("The module's tolerances set the defaults; its declared rules replace a kind's, uncapped")
    void declaredRules() throws GateException {
        ComparisonRules tolerances = ComparisonRules.of(Map.of(), Map.of("time", "0.05"));
        assertThat(tolerances.limit(MetricKind.TIME, 100).getAsDouble()).isCloseTo(105, within(1e-9));
        assertThat(tolerances.rules().get(MetricKind.TIME).source()).isEqualTo(ComparisonRules.TOLERANCES);
        assertThat(tolerances.rules().get(MetricKind.RATE).source()).isEqualTo(ComparisonRules.TOLERANCES);
        assertThat(tolerances.rules().get(MetricKind.LOSS).source()).isEqualTo(ComparisonRules.DEFAULT);
        // a tolerance past its ceiling is the gate's refusal, for a comparison too
        assertThatThrownBy(() -> ComparisonRules.of(Map.of(), Map.of("time", "0.30")))
            .isInstanceOf(GateException.class).hasMessageContaining("ceiling");

        // feed-sla-gate.sh: p99 at most max(base x 1.10, base + 0.25 ms), rate at least 90% of base
        ComparisonRules feed = ComparisonRules.of(Map.of("time.relative", "0.10", "time.absolute", "250000",
            "rate.relative", "0.10"), Map.of());
        assertThat(feed.limit(MetricKind.TIME, 1_000_000).getAsDouble()).isCloseTo(1_250_000, within(1e-6));
        assertThat(feed.limit(MetricKind.TIME, 10_000_000).getAsDouble()).isCloseTo(11_000_000, within(1e-6));
        assertThat(feed.limit(MetricKind.RATE, 1000).getAsDouble()).isCloseTo(900, within(1e-9));
        assertThat(feed.rules().get(MetricKind.TIME).source()).isEqualTo(ComparisonRules.DECLARED);
        assertThat(feed.rules().get(MetricKind.ALLOCATION).source()).isEqualTo(ComparisonRules.DEFAULT);

        ComparisonRules rate = ComparisonRules.of(Map.of("rate.absolute", "50"), Map.of());
        // the relative part 0 once one part is declared: min(a, a - 50)
        assertThat(rate.limit(MetricKind.RATE, 1000).getAsDouble()).isCloseTo(950, within(1e-9));
        // past the gate's 25% ceiling, since a comparison is not the gate
        ComparisonRules loose = ComparisonRules.of(Map.of("time.relative", "0.5"), Map.of());
        assertThat(loose.worse(MetricKind.TIME, 100, 149)).isFalse();
    }

    @Test
    @DisplayName("An unknown rule, and a value that is not a finite number at least 0, are refused")
    void refusedRules() {
        assertThatThrownBy(() -> ComparisonRules.of(Map.of("count.relative", "1"), Map.of()))
            .isInstanceOf(GateException.class).hasMessageContaining("count.relative, which is not a rule");
        assertThatThrownBy(() -> ComparisonRules.of(Map.of("time", "0.1"), Map.of()))
            .isInstanceOf(GateException.class).hasMessageContaining("time, which is not a rule");
        assertThatThrownBy(() -> ComparisonRules.of(Map.of("rate.relative", "1"), Map.of()))
            .isInstanceOf(GateException.class).hasMessageContaining("no rate could fail");
        Map<String, String> empty = new HashMap<>();
        empty.put("time.relative", null);
        assertThatThrownBy(() -> ComparisonRules.of(empty, Map.of())).isInstanceOf(GateException.class)
            .hasMessageContaining("gives time.relative no value");
        for (final String value : List.of("-0.1", "NaN", "Infinity", "ten")) {
            assertThatThrownBy(() -> ComparisonRules.of(Map.of("time.relative", value), Map.of()))
                .isInstanceOf(GateException.class).hasMessageContaining("not a finite number at least 0");
        }
    }

    @Test
    @DisplayName("A median is the middle value, or the mean of the two middle ones")
    void median() {
        assertThat(AbComparison.median(List.of(3.0, 1.0, 2.0))).isEqualTo(2.0);
        assertThat(AbComparison.median(List.of(4.0, 1.0, 3.0, 2.0))).isEqualTo(2.5);
        assertThat(AbComparison.median(List.of())).isNaN();
        // two finite values near the largest double: their mean is finite
        assertThat(AbComparison.median(List.of(9e307, 1.1e308, 9e307, 1.1e308))).isFinite().isEqualTo(1e308);
    }

    @Test
    @DisplayName("B's median within A's rule passes, past it fails, and a failure decides the verdict")
    void medians() throws GateException {
        ComparisonRules rules = ComparisonRules.of(Map.of(), Map.of());
        List<List<MeasuredCase>> a = List.of(run(time(GET, 100), time(PUT, 50)), run(time(GET, 102), time(PUT, 51)),
            run(time(GET, 98), time(PUT, 500)));
        List<List<MeasuredCase>> b = List.of(run(time(GET, 108), time(PUT, 56)), run(time(GET, 300), time(PUT, 57)),
            run(time(GET, 109), time(PUT, 58)));

        AbComparison.Result result = AbComparison.compare(a, b, rules);

        assertThat(result.metrics()).extracting(AbComparison.MetricResult::caseId).containsExactly(GET, PUT);
        AbComparison.MetricResult get = result.metrics().getFirst();
        // one slow run moves neither median: 100 against 109, within 10%
        assertThat(get.medianA()).isEqualTo(100);
        assertThat(get.medianB()).isEqualTo(109);
        assertThat(get.limit().getAsDouble()).isCloseTo(110, within(1e-9));
        assertThat(get.verdict()).isEqualTo(AbComparison.METRIC_PASSED);
        assertThat(get.change()).isCloseTo(0.09, within(1e-9));
        AbComparison.MetricResult put = result.metrics().get(1);
        assertThat(put.medianA()).isEqualTo(51);
        assertThat(put.verdict()).isEqualTo(AbComparison.METRIC_FAILED);
        assertThat(result.verdict()).isEqualTo(AbComparison.FAILED);
    }

    @Test
    @DisplayName("A metric measured in fewer than 3 runs of either, or of another kind or unit in one, is not measured")
    void notMeasured() throws GateException {
        ComparisonRules rules = ComparisonRules.of(Map.of(), Map.of());
        List<List<MeasuredCase>> a = List.of(run(time(GET, 100), time(PUT, 50)), run(time(GET, 100), time(PUT, 50)),
            run(time(GET, 100), time(PUT, 50)));
        // PUT is missing from one of B's runs, and so measured in two
        List<List<MeasuredCase>> b = List.of(run(time(GET, 100), time(PUT, 50)), run(time(GET, 100)),
            run(time(GET, 100), time(PUT, 50)));

        AbComparison.Result result = AbComparison.compare(a, b, rules);

        assertThat(result.metrics()).extracting(AbComparison.MetricResult::verdict)
            .containsExactly(AbComparison.METRIC_PASSED, AbComparison.METRIC_NOT_MEASURED);
        assertThat(result.verdict()).isEqualTo(AbComparison.NOT_MEASURED);
        assertThat(result.metrics().get(1).limit()).isEmpty();

        List<List<MeasuredCase>> changed = List.of(run(time(GET, 100)), run(time(GET, 100)),
            run(new MeasuredCase(GET, "jmh", "a.B.get", List.of(new MeasuredMetric("score", MetricKind.RATE,
                "ops/s", 100, 0, 5, "ops/s")), Limits.NONE, List.of(), HostKey.UNKNOWN)));
        assertThat(AbComparison.compare(a, changed, rules).metrics().getFirst().verdict())
            .isEqualTo(AbComparison.METRIC_NOT_MEASURED);
        // fewer than 3 completed runs of A: every metric not measured
        assertThat(AbComparison.compare(a.subList(0, 2), b, rules).verdict()).isEqualTo(AbComparison.NOT_MEASURED);
        // a value that is not finite (an overflow in its conversion) is not measured in its run
        List<List<MeasuredCase>> overflowed = List.of(run(time(GET, 100)), run(time(GET, Double.POSITIVE_INFINITY)),
            run(time(GET, 100)));
        assertThat(AbComparison.compare(a, overflowed, rules).metrics().getFirst().verdict())
            .isEqualTo(AbComparison.METRIC_NOT_MEASURED);
        // every value not finite under both: still a time metric, not measured, and the verdict not passed
        List<List<MeasuredCase>> infinite = List.of(run(time(GET, 100), time(PUT, Double.POSITIVE_INFINITY)),
            run(time(GET, 100), time(PUT, Double.POSITIVE_INFINITY)),
            run(time(GET, 100), time(PUT, Double.POSITIVE_INFINITY)));
        AbComparison.Result unmeasured = AbComparison.compare(infinite, infinite, rules);
        assertThat(unmeasured.metrics().get(1).kind()).isEqualTo(MetricKind.TIME);
        assertThat(unmeasured.metrics().get(1).verdict()).isEqualTo(AbComparison.METRIC_NOT_MEASURED);
        assertThat(unmeasured.verdict()).isEqualTo(AbComparison.NOT_MEASURED);
        // nothing measured at all, as when A's first launch ended the comparison: never passed
        AbComparison.Result nothing = AbComparison.compare(List.of(), List.of(), rules);
        assertThat(nothing.metrics()).isEmpty();
        assertThat(nothing.verdict()).isEqualTo(AbComparison.NOT_MEASURED);
    }

    @Test
    @DisplayName("A count is recorded, never judged; with every other metric passed, the verdict is passed")
    void countRecorded() throws GateException {
        ComparisonRules rules = ComparisonRules.of(Map.of(), Map.of());
        MeasuredCase counted = new MeasuredCase(GET, "scenario", "s", List.of(new MeasuredMetric("p99",
            MetricKind.TIME, "ns", 100, 0, 10, "ns"), new MeasuredMetric("gcs", MetricKind.COUNT, "gcs", 3, 0, 10,
            "gcs")), Limits.NONE, List.of(), HostKey.UNKNOWN);
        MeasuredCase more = new MeasuredCase(GET, "scenario", "s", List.of(new MeasuredMetric("p99",
            MetricKind.TIME, "ns", 100, 0, 10, "ns"), new MeasuredMetric("gcs", MetricKind.COUNT, "gcs", 300, 0, 10,
            "gcs")), Limits.NONE, List.of(), HostKey.UNKNOWN);

        AbComparison.Result result = AbComparison.compare(List.of(run(counted), run(counted), run(counted)),
            List.of(run(more), run(more), run(more)), rules);

        assertThat(result.metrics()).extracting(AbComparison.MetricResult::verdict)
            .containsExactly(AbComparison.METRIC_PASSED, AbComparison.METRIC_RECORDED);
        assertThat(result.verdict()).isEqualTo(AbComparison.PASSED);
    }

    @Test
    @DisplayName("A scenario case whose id is a benchmark's is compared as its own case, not merged with it")
    void kindsKeptApart() throws GateException {
        ComparisonRules rules = ComparisonRules.of(Map.of(), Map.of());
        MeasuredCase scenario = new MeasuredCase(GET, "scenario", "a.B.get", List.of(new MeasuredMetric("score",
            MetricKind.TIME, "ns", 500, 0, 10, "ns")), Limits.NONE, List.of(), HostKey.UNKNOWN);
        List<List<MeasuredCase>> a = List.of(run(time(GET, 100), scenario), run(time(GET, 100), scenario),
            run(time(GET, 100), scenario));
        MeasuredCase slower = new MeasuredCase(GET, "scenario", "a.B.get", List.of(new MeasuredMetric("score",
            MetricKind.TIME, "ns", 900, 0, 10, "ns")), Limits.NONE, List.of(), HostKey.UNKNOWN);
        List<List<MeasuredCase>> b = List.of(run(time(GET, 100), slower), run(time(GET, 100), slower),
            run(time(GET, 100), slower));

        AbComparison.Result result = AbComparison.compare(a, b, rules);

        assertThat(result.metrics()).hasSize(2);
        assertThat(result.metrics()).extracting(AbComparison.MetricResult::caseKind).containsExactly("jmh",
            "scenario");
        assertThat(result.metrics()).extracting(AbComparison.MetricResult::verdict)
            .containsExactly(AbComparison.METRIC_PASSED, AbComparison.METRIC_FAILED);
        assertThat(CompareReport.cell("read|write\nbytes")).isEqualTo("read\\|write bytes");
    }

    private static List<MeasuredCase> run(final MeasuredCase... cases) {
        return List.of(cases);
    }

    private static MeasuredCase time(final String id, final double value) {
        return new MeasuredCase(id, "jmh", id.substring(0, id.indexOf('[')), List.of(new MeasuredMetric("score",
            MetricKind.TIME, "ns", value, 0.1, 5, "ns/op")), Limits.NONE, List.of(), HostKey.UNKNOWN);
    }
}
