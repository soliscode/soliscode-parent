/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OutcomeTest {

    @Test
    @DisplayName("Failed wins over not checked, which wins over passed")
    void order() {
        Comparison.CaseResult failed = result(Comparison.FAILED, "regression");
        Comparison.Result failing = new Comparison.Result(List.of(failed), List.of(), List.of(), List.of(), List.of(),
            List.of());
        Outcome outcome = Outcome.of(failing, List.of("noisy machine"), true, true);
        assertThat(outcome.failed()).isTrue();
        assertThat(outcome.line()).isEqualTo("FAILED (regression)");
        assertThat(outcome.notChecked()).containsExactly("noisy machine");
        assertThat(outcome.baselineFound()).isTrue();
        assertThat(outcome.comparedWithBaseline()).isFalse();

        Comparison.Result noisy = new Comparison.Result(List.of(), List.of(), List.of(), List.of(), List.of(),
            List.of("a[]", "b[]"));
        assertThat(Outcome.of(noisy, List.of("overrides"), false, true).line())
            .isEqualTo("NOT CHECKED (overrides, too noisy: 2 cases)");
        assertThat(Outcome.of(new Comparison.Result(List.of(), List.of(), List.of(), List.of(), List.of(),
            List.of("a[]")), List.of(), false, true).line()).isEqualTo("NOT CHECKED (too noisy: 1 case)");

        Comparison.Result passing = new Comparison.Result(List.of(compared()), List.of(), List.of(), List.of(),
            List.of(), List.of());
        Outcome passed = Outcome.of(passing, List.of(), true, true);
        assertThat(passed.line()).isEqualTo("PASSED");
        assertThat(passed.comparedForEveryMetric()).isTrue();
        assertThat(Outcome.of(passing, List.of(), false, true).comparedForEveryMetric()).isFalse();
        assertThat(Outcome.of(passing, List.of(), true, false).comparedForEveryMetric()).isFalse();
        assertThat(Outcome.of(new Comparison.Result(List.of(), List.of(), List.of(), List.of(), List.of(), List.of()),
            List.of(), true, true).comparedForEveryMetric()).as("nothing compared").isFalse();
        assertThat(Outcome.of(new Comparison.Result(List.of(compared()), List.of(), List.of("a[]"), List.of(),
            List.of(), List.of()), List.of(), true, true).comparedForEveryMetric()).isFalse();
        assertThat(Outcome.of(new Comparison.Result(List.of(compared()), List.of(), List.of(), List.of("a[]"),
            List.of(), List.of()), List.of(), true, true).comparedForEveryMetric()).isFalse();
    }

    private static Comparison.CaseResult compared() {
        MeasuredCase measured = ComparisonTest.time("a.B.c[]", 1, 0);
        return new Comparison.CaseResult(measured, Optional.empty(), List.of(new Comparison.MetricResult(
            measured.metrics().getFirst(), OptionalDouble.of(1), OptionalDouble.of(1.1), "k.json", Comparison.PASSED,
            "")), List.of(), Comparison.PASSED);
    }

    private static Comparison.CaseResult result(final String verdict, final String type) {
        MeasuredCase measured = ComparisonTest.time("a.B.c[]", 1, 0);
        return new Comparison.CaseResult(measured, Optional.empty(), List.of(new Comparison.MetricResult(
            measured.metrics().getFirst(), OptionalDouble.empty(), OptionalDouble.empty(), "",
            verdict, type + " message")), List.of(), verdict);
    }
}
