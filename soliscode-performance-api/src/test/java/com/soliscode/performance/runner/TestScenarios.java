/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.nio.file.Files;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import com.soliscode.performance.MetricKind;
import com.soliscode.performance.PerformanceScenario;
import com.soliscode.performance.ScenarioBound;
import com.soliscode.performance.ScenarioContext;
import com.soliscode.performance.ScenarioFactor;
import com.soliscode.performance.ScenarioMetric;
import com.soliscode.performance.ScenarioResult;

/// The scenarios the runner's tests list in META-INF/services: one that measures, and three the runner refuses or
/// that fail.
public final class TestScenarios {

    private TestScenarios() {
    }

    /// Measures its point's size, with a bound and a factor, and writes a file in its scratch directory.
    public static final class Good implements PerformanceScenario {

        @Override
        public String name() {
            return "good";
        }

        @Override
        public List<Map<String, String>> points() {
            return List.of(Map.of("size", "1"), Map.of("size", "2"));
        }

        @Override
        public ScenarioResult run(final ScenarioContext context, final Map<String, String> point) throws Exception {
            Files.writeString(context.scratchDirectory().resolve("ran"), point + " " + context.jvmOptions());
            double size = Double.parseDouble(point.get("size"));
            return new ScenarioResult(
                List.of(new ScenarioMetric("p99", MetricKind.TIME, "ms", size),
                    new ScenarioMetric("rate", MetricKind.RATE, "ops/s", 1000.0 / size)),
                List.of(new ScenarioBound("p99", 10.0)),
                List.of(new ScenarioFactor("p99", Map.of("size", "1"), 3.0)));
        }

        @Override
        public Duration estimate(final Map<String, String> point) {
            return Duration.ofMillis(5);
        }

        @Override
        public int repeats() {
            return PerformanceScenario.MINIMUM_REPEATS;
        }
    }

    /// Writes the comparison's system properties, as its JVM got them, into its scratch directory.
    public static final class Configured implements PerformanceScenario {

        @Override
        public String name() {
            return "configured";
        }

        @Override
        public List<Map<String, String>> points() {
            return List.of(Map.of());
        }

        @Override
        public ScenarioResult run(final ScenarioContext context, final Map<String, String> point) throws Exception {
            Files.writeString(context.scratchDirectory().resolve("properties"),
                System.getProperty("soliscode.performance.configuration") + " "
                    + System.getProperty("soliscode.performance.scratch"));
            return new ScenarioResult(List.of(new ScenarioMetric("p99", MetricKind.TIME, "ms", 1.0)), List.of(),
                List.of());
        }

        @Override
        public Duration estimate(final Map<String, String> point) {
            return Duration.ofMillis(5);
        }

        @Override
        public int repeats() {
            return PerformanceScenario.MINIMUM_REPEATS;
        }
    }

    /// Fails on every run.
    public static final class Failing implements PerformanceScenario {

        @Override
        public String name() {
            return "failing";
        }

        @Override
        public List<Map<String, String>> points() {
            return List.of(Map.of());
        }

        @Override
        public ScenarioResult run(final ScenarioContext context, final Map<String, String> point) {
            throw new IllegalStateException("the failing scenario failed");
        }

        @Override
        public Duration estimate(final Map<String, String> point) {
            return Duration.ZERO;
        }
    }

    /// Lists one point twice.
    public static final class RepeatedPoint implements PerformanceScenario {

        @Override
        public String name() {
            return "repeatedPoint";
        }

        @Override
        public List<Map<String, String>> points() {
            return List.of(Map.of("rate", "1000"), Map.of("rate", "1000"));
        }

        @Override
        public ScenarioResult run(final ScenarioContext context, final Map<String, String> point) {
            return ScenarioResult.of();
        }

        @Override
        public Duration estimate(final Map<String, String> point) {
            return Duration.ZERO;
        }
    }

    /// Another scenario named `good`, which the module's own services file does not list.
    public static final class GoodTwin implements PerformanceScenario {

        @Override
        public String name() {
            return "good";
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
    }

    /// Fails while it is planned: its points cannot be listed.
    public static final class Throwing implements PerformanceScenario {

        @Override
        public String name() {
            return "throwing";
        }

        @Override
        public List<Map<String, String>> points() {
            throw new IllegalStateException("the points cannot be listed");
        }

        @Override
        public ScenarioResult run(final ScenarioContext context, final Map<String, String> point) {
            return ScenarioResult.of();
        }

        @Override
        public Duration estimate(final Map<String, String> point) {
            return Duration.ZERO;
        }
    }

    /// Repeats each point fewer times than an error needs.
    public static final class FewRepeats implements PerformanceScenario {

        @Override
        public String name() {
            return "fewRepeats";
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

        @Override
        public int repeats() {
            return 3;
        }
    }

    /// Has no point.
    public static final class NoPoints implements PerformanceScenario {

        @Override
        public String name() {
            return "noPoints";
        }

        @Override
        public List<Map<String, String>> points() {
            return List.of();
        }

        @Override
        public ScenarioResult run(final ScenarioContext context, final Map<String, String> point) {
            return ScenarioResult.of();
        }

        @Override
        public Duration estimate(final Map<String, String> point) {
            return Duration.ZERO;
        }
    }
}
