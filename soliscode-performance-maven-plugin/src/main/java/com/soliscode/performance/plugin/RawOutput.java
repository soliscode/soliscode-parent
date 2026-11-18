package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.openjdk.jmh.util.ListStatistics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soliscode.performance.runner.Main;
import com.soliscode.performance.runner.RunnerFiles;

/// Reads what the runner wrote in the raw directory: its declarations, JMH's JSON for each benchmark and each
/// scenario's results (design.md, section 5.1), into the cases measured.
///
/// @param cases the cases, benchmarks first, in the runner's order
/// @param coverageAgent whether the runner's JVM, or a JMH fork, had JaCoCo's agent, which makes a run not checked
///                      (design.md, 4.4)
record RawOutput(List<MeasuredCase> cases, boolean coverageAgent) {

    /// The secondary JMH metric an allocation bound reads.
    static final String ALLOCATION = "gc.alloc.rate.norm";

    /// The confidence of a scenario metric's error: JMH's, the half-width of the 99.9% Student-t interval.
    private static final double CONFIDENCE = 0.999;

    private static final ObjectMapper JSON = new ObjectMapper();

    RawOutput {
        cases = List.copyOf(cases);
    }

    static RawOutput read(final Path raw) throws RunFailureException {
        JsonNode declarations = tree(raw.resolve(RunnerFiles.DECLARATIONS));
        List<MeasuredCase> cases = new ArrayList<>();
        boolean agent = declarations.path("runner").path("coverageAgent").asBoolean(false);
        for (final JsonNode benchmark : declarations.path("benchmarks")) {
            for (final JsonNode result : tree(raw.resolve(benchmark.path("result").asText()))) {
                cases.add(benchmarkCase(result));
                agent |= forkHadAgent(result);
            }
        }
        for (final JsonNode scenario : declarations.path("scenarios")) {
            for (final JsonNode point : scenario.path("points")) {
                cases.add(scenarioCase(raw, scenario.path("name").asText(), point));
            }
        }
        return new RawOutput(cases, agent);
    }

    /// A benchmark's own `@Fork(jvmArgs...)` can start JaCoCo's agent in its fork, which JMH's JSON records.
    private static boolean forkHadAgent(final JsonNode result) {
        for (final JsonNode argument : result.path("jvmArgs")) {
            if (Main.isCoverageAgent(argument.asText())) {
                return true;
            }
        }
        return false;
    }

    private static MeasuredCase benchmarkCase(final JsonNode result) {
        Map<String, String> leading = new LinkedHashMap<>();
        leading.put("mode", result.path("mode").asText());
        leading.put("threads", result.path("threads").asText());
        List<MeasuredMetric> metrics = new ArrayList<>();
        metrics.add(metric("score", result.path("primaryMetric")));
        JsonNode allocation = result.path("secondaryMetrics").path(ALLOCATION);
        if (!allocation.isMissingNode()) {
            metrics.add(metric(ALLOCATION, allocation));
        }
        return new MeasuredCase(MeasuredCase.id(result.path("benchmark").asText(), leading,
            strings(result.path("params"))), "jmh", metrics);
    }

    private static MeasuredMetric metric(final String name, final JsonNode metric) {
        return new MeasuredMetric(name, metric.path("scoreUnit").asText(), metric.path("score").asDouble(Double.NaN),
            metric.path("scoreError").asDouble(Double.NaN), samples(metric));
    }

    /// JMH's raw data holds one list of iteration scores per fork; SampleTime's histogram, one entry per iteration.
    private static int samples(final JsonNode metric) {
        JsonNode forks = metric.has("rawData") ? metric.path("rawData") : metric.path("rawDataHistogram");
        int samples = 0;
        for (final JsonNode fork : forks) {
            samples += fork.size();
        }
        return samples;
    }

    private static MeasuredCase scenarioCase(final Path raw, final String name, final JsonNode point)
        throws RunFailureException {
        Map<String, List<Double>> values = new LinkedHashMap<>();
        Map<String, String> units = new TreeMap<>();
        Map<String, String> kinds = new TreeMap<>();
        int repeats = point.path("results").size();
        for (final JsonNode file : point.path("results")) {
            for (final JsonNode metric : tree(raw.resolve(file.asText())).path("metrics")) {
                String metricName = metric.path("name").asText();
                JsonNode value = metric.path("value");
                values.computeIfAbsent(metricName, ignored -> new ArrayList<>())
                    .add(value.isNumber() ? value.asDouble() : Double.NaN);
                String unit = metric.path("kind").asText() + " " + metric.path("unit").asText();
                String earlier = kinds.putIfAbsent(metricName, unit);
                if (earlier != null && !earlier.equals(unit)) {
                    throw new RunFailureException("the scenario " + name + " reported its metric " + metricName
                        + " as " + earlier + " and as " + unit + ": every repeat must report a metric with one kind "
                        + "and one unit");
                }
                units.put(metricName, metric.path("unit").asText());
            }
        }
        String id = MeasuredCase.id(name, Map.of(), strings(point.path("parameters")));
        for (final Map.Entry<String, List<Double>> metric : values.entrySet()) {
            refuseIncomplete(id, metric.getKey(), metric.getValue(), repeats);
        }
        List<MeasuredMetric> metrics = new ArrayList<>();
        values.forEach((metric, measured) -> {
            ListStatistics statistics = new ListStatistics(measured.stream().mapToDouble(Double::doubleValue)
                .toArray());
            metrics.add(new MeasuredMetric(metric, units.getOrDefault(metric, ""), statistics.getMean(),
                statistics.getMeanErrorAt(CONFIDENCE), measured.size()));
        });
        return new MeasuredCase(id, "scenario", metrics);
    }

    /// A metric missing from a repeat, or not a number in one, would make the mean that of other runs.
    private static void refuseIncomplete(final String id, final String metric, final List<Double> values,
                                         final int repeats) throws RunFailureException {
        if (values.size() != repeats || values.stream().anyMatch(value -> !Double.isFinite(value))) {
            throw new RunFailureException("the scenario case " + id + " reported its metric " + metric
                + " as a finite number in " + values.stream().filter(Double::isFinite).count() + " of its "
                + repeats + " repeats: every repeat must report every metric");
        }
    }

    private static Map<String, String> strings(final JsonNode object) {
        Map<String, String> strings = new TreeMap<>();
        object.properties().forEach(entry -> strings.put(entry.getKey(), entry.getValue().asText()));
        return strings;
    }

    private static JsonNode tree(final Path file) throws RunFailureException {
        try {
            return JSON.readTree(Files.readString(file));
        } catch (final IOException e) {
            throw new RunFailureException("the runner's output " + file + " cannot be read: " + e.getMessage(), e);
        }
    }
}
