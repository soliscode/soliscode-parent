/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance;

import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApiTest {

    @Test
    @DisplayName("A scenario result copies its lists and refuses a metric named twice")
    void scenarioResult() {
        ScenarioMetric p99 = new ScenarioMetric("p99", MetricKind.TIME, "ms", 1.0);

        assertThat(ScenarioResult.of(p99).metrics()).containsExactly(p99);
        assertThatThrownBy(() -> ScenarioResult.of(p99, p99))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("names a metric twice");
    }

    @Test
    @DisplayName("Blank or missing names are refused")
    void namesRequired() {
        assertThatThrownBy(() -> new ScenarioMetric(" ", MetricKind.TIME, "ms", 1.0))
            .hasMessageContaining("a scenario metric's name is blank");
        assertThatThrownBy(() -> new ScenarioMetric("p99", MetricKind.TIME, "", 1.0))
            .hasMessageContaining("a scenario metric's unit is blank");
        assertThatThrownBy(() -> new ScenarioMetric("p99", MetricKind.TIME, "ms", Double.NaN))
            .hasMessageContaining("the scenario metric p99 is NaN, not a finite number");
        assertThatThrownBy(() -> new ScenarioBound("", 1.0)).hasMessageContaining("a scenario bound's metric");
        assertThatThrownBy(() -> new ComparisonContext("", Path.of("."))).hasMessageContaining("configuration's id");
    }

    @Test
    @DisplayName("A factor and a context copy what they are given")
    void copies() {
        Map<String, String> point = new HashMap<>(Map.of("size", "1"));
        ScenarioFactor factor = new ScenarioFactor("p99", point, 2.0);
        point.put("size", "2");

        assertThat(factor.reference()).containsEntry("size", "1");
        assertThat(new ScenarioContext(List.of("-Xmx1g"), Path.of(".")).jvmOptions()).containsExactly("-Xmx1g");
    }

    @Test
    @DisplayName("Each metric kind has its canonical unit")
    void canonicalUnits() {
        assertThat(List.of(MetricKind.values()).stream().map(MetricKind::canonicalUnit))
            .containsExactly("ns", "ops/s", "B/op", "points", "count");
    }

    @Test
    @DisplayName("A configuration freezes nothing unless it says so, and a scenario repeats ten times")
    void defaults() throws Exception {
        ComparisonConfiguration configuration = new ComparisonConfiguration() {
            @Override
            public void start(final ComparisonContext context) {
                // nothing to start
            }

            @Override
            public void stop() {
                // nothing to stop
            }
        };
        configuration.freeze();
        configuration.resume();
        assertThat(configuration.freezeAt()).isEmpty();
        assertThat(configuration.resumeAt()).isEmpty();
        PerformanceScenario scenario = new PerformanceScenario() {
            @Override
            public String name() {
                return "s";
            }

            @Override
            public List<Map<String, String>> points() {
                return List.of(Map.of());
            }

            @Override
            public ScenarioResult run(final ScenarioContext context, final Map<String, String> point) {
                return ScenarioResult.of();
            }

            @Override
            public Duration estimate(final Map<String, String> point) {
                return Duration.ZERO;
            }
        };
        assertThat(scenario.repeats()).isEqualTo(10);
    }
}
