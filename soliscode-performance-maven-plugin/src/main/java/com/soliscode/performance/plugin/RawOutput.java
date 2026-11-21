/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.openjdk.jmh.util.ListStatistics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soliscode.performance.MetricKind;
import com.soliscode.performance.runner.Main;
import com.soliscode.performance.runner.RunnerFiles;

/// Reads what the runner wrote in the raw directory: its declarations, JMH's JSON for each benchmark and each
/// scenario's results (design.md, section 5.1), into the cases measured, each metric in its kind's canonical unit and
/// each case with what it declares and its effective options (sections 5.2, 6.1 and 12.3).
///
/// @param cases the cases, benchmarks first, in the runner's order
/// @param coverageAgent whether the runner's JVM, or a JMH fork, had JaCoCo's agent, which makes a run not checked
///                      (design.md, 4.4)
/// @param runner the runner's JVM, which the host key's JVM factors are
/// @param jmh JMH's version, or `unknown` for a run of scenarios alone
/// @param jvmOptions the module's declared options, as the runner was given them
record RawOutput(List<MeasuredCase> cases, boolean coverageAgent, HostKey.RunnerJvm runner, String jmh,
                 List<String> jvmOptions) {

    /// The secondary JMH metric an allocation bound reads.
    static final String ALLOCATION = "gc.alloc.rate.norm";

    /// The primary metric of a benchmark, which its factors are on.
    static final String SCORE = "score";

    /// The percentiles a SampleTime case reports, by metric name.
    private static final Map<String, Double> PERCENTILES = percentiles();

    /// The confidence of a computed metric's error: JMH's, the half-width of the 99.9% Student-t interval.
    private static final double CONFIDENCE = 0.999;

    private static final ObjectMapper JSON = new ObjectMapper();

    RawOutput {
        cases = List.copyOf(cases);
        jvmOptions = List.copyOf(jvmOptions);
    }

    static RawOutput read(final Path raw) throws RunFailureException, GateException {
        JsonNode declarations = tree(raw.resolve(RunnerFiles.DECLARATIONS));
        List<MeasuredCase> cases = new ArrayList<>();
        JsonNode runner = declarations.path("runner");
        boolean agent = runner.path("coverageAgent").asBoolean(false);
        String jmh = HostKey.UNKNOWN;
        for (final JsonNode benchmark : declarations.path("benchmarks")) {
            String gc = forkGc(raw, benchmark.path("result").asText());
            for (final JsonNode result : tree(raw.resolve(benchmark.path("result").asText()))) {
                cases.add(benchmarkCase(benchmark, result, gc));
                agent |= forkHadAgent(result);
                jmh = result.path("jmhVersion").asText(jmh);
            }
        }
        List<String> declared = strings(declarations.path("jvmOptions"));
        for (final JsonNode scenario : declarations.path("scenarios")) {
            for (final JsonNode point : scenario.path("points")) {
                cases.add(scenarioCase(raw, scenario.path("name").asText(), point, declared));
            }
        }
        List<String> collectors = strings(runner.path("garbageCollectors"));
        return new RawOutput(cases, agent, new HostKey.RunnerJvm(runner.path("vendor").asText(HostKey.UNKNOWN),
            runner.path("version").asText(HostKey.UNKNOWN), runner.path("feature").asText(HostKey.UNKNOWN),
            collectors), jmh, declared);
    }

    /// The collector a benchmark's forks chose, from the files the runner's fork mark wrote beside its JMH result,
    /// `jmh-<n>-<fork pid>.gc`; `unknown` where none wrote one or two disagree (design.md, section 12.4).
    static String forkGc(final Path raw, final String result) throws RunFailureException {
        String prefix = result.replaceFirst("\\.json$", "") + "-";
        Set<String> collectors = new TreeSet<>();
        try (Stream<Path> files = Files.list(raw)) {
            for (final Path file : files.toList()) {
                String name = String.valueOf(file.getFileName());
                if (name.startsWith(prefix) && name.endsWith(".gc")) {
                    collectors.add(HostKey.gc(Files.readAllLines(file).stream().map(String::strip)
                        .filter(line -> !line.isEmpty()).toList()));
                }
            }
        } catch (final IOException e) {
            throw new RunFailureException("the runner's output " + raw + " cannot be listed: " + e.getMessage(), e);
        }
        return collectors.size() == 1 ? collectors.iterator().next() : HostKey.UNKNOWN;
    }

    /// A benchmark's own `@Fork(jvmArgs...)` can start JaCoCo's agent in its fork, which JMH's JSON records.
    private static boolean forkHadAgent(final JsonNode result) {
        return strings(result.path("jvmArgs")).stream().anyMatch(Main::isCoverageAgent);
    }

    private static MeasuredCase benchmarkCase(final JsonNode declaration, final JsonNode result, final String gc)
        throws GateException {
        String name = result.path("benchmark").asText();
        String mode = result.path("mode").asText();
        Map<String, String> leading = new LinkedHashMap<>();
        leading.put("mode", mode);
        leading.put("threads", result.path("threads").asText());
        Map<String, String> parameters = map(result.path("params"));
        String id = MeasuredCase.id(name, leading, parameters);
        JsonNode primary = result.path("primaryMetric");
        List<MeasuredMetric> metrics = new ArrayList<>();
        MetricKind primaryKind = "thrpt".equals(mode) ? MetricKind.RATE : MetricKind.TIME;
        metrics.add(metric(id, SCORE, primaryKind, primary.path("scoreUnit").asText(),
            primary.path("score").asDouble(Double.NaN), primary.path("scoreError").asDouble(Double.NaN),
            samples(primary)));
        if ("sample".equals(mode)) {
            metrics.addAll(percentiles(id, primary));
        }
        JsonNode allocation = result.path("secondaryMetrics").path(ALLOCATION);
        JsonNode rate = result.path("secondaryMetrics").path("gc.alloc.rate");
        if (!allocation.isMissingNode()) {
            metrics.add(metric(id, ALLOCATION, MetricKind.ALLOCATION, allocation.path("scoreUnit").asText(),
                allocation.path("score").asDouble(Double.NaN), allocation.path("scoreError").asDouble(Double.NaN),
                samples(allocation)));
        } else if (rate.path("score").isNumber() && rate.path("score").asDouble() == 0) {
            // JMH's gc profiler leaves gc.alloc.rate.norm out of an iteration that allocated nothing, and reports
            // gc.alloc.rate as zero: the profiler ran, and measured 0 B/op
            metrics.add(metric(id, ALLOCATION, MetricKind.ALLOCATION, "B/op", 0, 0, samples(rate)));
        }
        return new MeasuredCase(id, "jmh", name, metrics, benchmarkLimits(name, leading, parameters, declaration),
            HostKey.performanceOptions(strings(result.path("jvmArgs"))), gc);
    }

    private static Limits benchmarkLimits(final String name, final Map<String, String> leading,
                                          final Map<String, String> parameters, final JsonNode declaration) {
        String owner = name.substring(0, name.lastIndexOf('.') + 1);
        List<Limits.Factor> factors = new ArrayList<>();
        for (final JsonNode factor : declaration.path("factors")) {
            String reference = factor.path("reference").asText();
            double max = factor.path("max").asDouble();
            factors.add(new Limits.Factor(SCORE, MeasuredCase.id(owner + reference, leading, parameters), max,
                "@Factor(reference = \"" + reference + "\", max = " + max + ")"));
        }
        List<Limits.Bound> bounds = new ArrayList<>();
        JsonNode bound = declaration.path("allocationBound");
        if (bound.isNumber()) {
            bounds.add(new Limits.Bound(ALLOCATION, bound.asDouble(),
                "@AllocationBound(bytesPerOp = " + bound.asDouble() + ")"));
        }
        JsonNode tolerance = declaration.path("tolerance");
        return new Limits(factors, bounds, number(tolerance.path("time")), number(tolerance.path("allocation")),
            number(tolerance.path("loss")));
    }

    private static double number(final JsonNode value) {
        return value.isNumber() ? value.asDouble() : Double.NaN;
    }

    /// A SampleTime case's percentiles: each computed per measurement iteration from JMH's histogram, then taken over
    /// the iterations as any metric is (design.md, section 6.1).
    private static List<MeasuredMetric> percentiles(final String id, final JsonNode primary) throws GateException {
        List<MeasuredMetric> metrics = new ArrayList<>();
        String unit = primary.path("scoreUnit").asText();
        for (final Map.Entry<String, Double> percentile : PERCENTILES.entrySet()) {
            List<Double> values = new ArrayList<>();
            for (final JsonNode fork : primary.path("rawDataHistogram")) {
                for (final JsonNode iteration : fork) {
                    values.add(percentile(iteration, percentile.getValue()));
                }
            }
            ListStatistics statistics = statistics(values);
            metrics.add(metric(id, percentile.getKey(), MetricKind.TIME, unit, statistics.getMean(),
                statistics.getMeanErrorAt(CONFIDENCE), values.size()));
        }
        return metrics;
    }

    /// The value below which the share of an iteration's samples lies: its histogram is a list of value and count.
    static double percentile(final JsonNode histogram, final double share) {
        List<double[]> buckets = new ArrayList<>();
        long total = 0;
        for (final JsonNode bucket : histogram) {
            buckets.add(new double[] {bucket.path(0).asDouble(), bucket.path(1).asDouble()});
            total += bucket.path(1).asLong();
        }
        buckets.sort(Comparator.comparingDouble(bucket -> bucket[0]));
        double rank = Math.ceil(share * total);
        double seen = 0;
        for (final double[] bucket : buckets) {
            seen += bucket[1];
            if (seen >= rank) {
                return bucket[0];
            }
        }
        return Double.NaN;
    }

    private static MeasuredMetric metric(final String id, final String name, final MetricKind kind,
                                         final String unit, final double value, final double error, final int samples)
        throws GateException {
        double factor = Units.factor(kind, unit).orElseThrow(() -> new GateException("the case " + id
            + " reports its metric " + name + " in " + unit + ", which is not a unit of a " + Units.name(kind)
            + " metric"));
        return new MeasuredMetric(name, kind, Units.canonical(kind, unit), value * factor, error * factor, samples,
            unit);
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

    private static MeasuredCase scenarioCase(final Path raw, final String name, final JsonNode point,
                                             final List<String> declared) throws RunFailureException, GateException {
        Map<String, List<Double>> values = new LinkedHashMap<>();
        Map<String, String> units = new TreeMap<>();
        Map<String, String> kinds = new TreeMap<>();
        int repeats = point.path("results").size();
        Set<String> collectors = new TreeSet<>();
        for (final JsonNode file : point.path("results")) {
            JsonNode result = tree(raw.resolve(file.asText()));
            collectors.add(HostKey.gc(strings(result.path("gc"))));
            for (final JsonNode metric : result.path("metrics")) {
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
        String id = MeasuredCase.id(name, Map.of(), map(point.path("parameters")));
        for (final Map.Entry<String, List<Double>> metric : values.entrySet()) {
            refuseIncomplete(id, metric.getKey(), metric.getValue(), repeats);
        }
        List<MeasuredMetric> metrics = new ArrayList<>();
        for (final Map.Entry<String, List<Double>> metric : values.entrySet()) {
            ListStatistics statistics = statistics(metric.getValue());
            MetricKind kind = MetricKind.valueOf(kinds.getOrDefault(metric.getKey(), "COUNT").split(" ", 2)[0]);
            metrics.add(metric(id, metric.getKey(), kind, units.getOrDefault(metric.getKey(), ""),
                statistics.getMean(), statistics.getMeanErrorAt(CONFIDENCE), metric.getValue().size()));
        }
        JsonNode results = point.path("results");
        Limits limits = results.isEmpty() ? Limits.NONE
            : scenarioLimits(name, tree(raw.resolve(results.get(0).asText())), metrics);
        return new MeasuredCase(id, "scenario", name, metrics, limits, HostKey.performanceOptions(declared),
            collectors.size() == 1 ? collectors.iterator().next() : HostKey.UNKNOWN);
    }

    /// A scenario's limits, as its first repeat returned them. A bound is in its metric's unit, so it is converted to
    /// the metric's canonical unit with it.
    private static Limits scenarioLimits(final String name, final JsonNode result,
                                         final List<MeasuredMetric> metrics) {
        List<Limits.Factor> factors = new ArrayList<>();
        for (final JsonNode factor : result.path("factors")) {
            Map<String, String> reference = map(factor.path("reference"));
            factors.add(new Limits.Factor(factor.path("metric").asText(), MeasuredCase.id(name, Map.of(), reference),
                factor.path("max").asDouble(), "the scenario's factor against " + reference));
        }
        List<Limits.Bound> bounds = new ArrayList<>();
        for (final JsonNode bound : result.path("bounds")) {
            String metric = bound.path("metric").asText();
            double limit = bound.path("limit").asDouble();
            double factor = metrics.stream().filter(measured -> measured.name().equals(metric)).findFirst()
                .flatMap(measured -> Units.factor(measured.kind(), measured.sourceUnit())).orElse(1.0);
            bounds.add(new Limits.Bound(metric, limit * factor, "the scenario's bound of " + limit));
        }
        return new Limits(factors, bounds, Double.NaN, Double.NaN, Double.NaN);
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

    private static ListStatistics statistics(final List<Double> values) {
        return new ListStatistics(values.stream().mapToDouble(Double::doubleValue).toArray());
    }

    private static Map<String, Double> percentiles() {
        Map<String, Double> percentiles = new LinkedHashMap<>();
        percentiles.put("p50", 0.50);
        percentiles.put("p90", 0.90);
        percentiles.put("p99", 0.99);
        percentiles.put("p99.9", 0.999);
        return percentiles;
    }

    private static Map<String, String> map(final JsonNode object) {
        Map<String, String> strings = new TreeMap<>();
        object.properties().forEach(entry -> strings.put(entry.getKey(), entry.getValue().asText()));
        return strings;
    }

    private static List<String> strings(final JsonNode array) {
        List<String> strings = new ArrayList<>();
        array.forEach(item -> strings.add(item.asText()));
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
