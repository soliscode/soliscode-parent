/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.NullNode;

/// Writes a run's result: `result.json`, `report.md` and `result.csv` in `target/soliscode-performance/<run id>/`,
/// and `latest`, which names the run for the `baseline` goal (design.md, section 5.2).
final class Report {

    /// The file that names the latest run, in the gate's directory.
    static final String LATEST = "latest";

    /// The result file, in the run's directory.
    static final String RESULT = "result.json";

    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private Report() {
    }

    /// Writes the result into the gate's directory and returns the run's directory.
    static Path write(final Path gate, final RunSummary run) throws IOException {
        Path directory = gate.resolve(run.id());
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(RESULT), JSON.writeValueAsString(json(run)) + "\n");
        Files.writeString(directory.resolve("report.md"), markdown(run));
        Files.writeString(directory.resolve("result.csv"), csv(run));
        Files.writeString(gate.resolve(LATEST), run.id() + "\n");
        return directory;
    }

    /// A number as the report, the log and the messages write it: four significant digits.
    static String number(final double value) {
        return Double.isFinite(value) ? String.format(Locale.ROOT, "%.4g", value) : String.valueOf(value);
    }

    private static Map<String, Object> power(final PowerReading reading) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("time", reading.time().toString());
        json.put("power", reading.power());
        json.put("lowPower", reading.lowPower());
        json.put("governor", reading.governor());
        json.put("thermal", reading.thermal());
        return json;
    }

    static Map<String, Object> json(final RunSummary run) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("format", 1);
        Map<String, Object> header = new LinkedHashMap<>();
        header.put("id", run.id());
        header.put("start", run.start().toString());
        header.put("end", run.end().toString());
        header.put("module", run.module());
        header.put("plugin", run.plugin());
        header.put("full", run.full());
        header.put("include", run.include().orElse(null));
        header.put("overrides", new TreeMap<>(run.overrides()));
        header.put("fixtures", run.fixtures());
        json.put("run", header);
        Map<String, Object> tree = new LinkedHashMap<>();
        tree.put("commit", run.tree().commit().orElse(null));
        tree.put("clean", run.tree().clean());
        tree.put("tree", run.tree().tree().orElse(null));
        json.put("tree", tree);
        Map<String, Object> host = new LinkedHashMap<>();
        host.put("key", run.host().readableName());
        host.put("factors", new TreeMap<>(run.host().factors()));
        host.put("recorded", run.recorded());
        json.put("host", host);
        Map<String, Object> machine = new LinkedHashMap<>();
        machine.put("readings", run.machine().readings());
        machine.put("windows", run.machine().windows());
        machine.put("power", run.machine().power().stream().map(Report::power).toList());
        machine.put("wait", run.machine().quietWait());
        machine.put("awake", run.machine().awake().orElse(null));
        machine.put("slept", run.machine().slept());
        json.put("machine", machine);
        json.put("jmh", run.jmh());
        json.put("cases", cases(run));
        json.put("thresholds", run.comparison().thresholds().stream().map(Report::check).toList());
        json.put("outcome", outcome(run));
        return json;
    }

    private static List<Map<String, Object>> cases(final RunSummary run) {
        List<Map<String, Object>> cases = new ArrayList<>();
        for (final Comparison.CaseResult result : run.comparison().cases()) {
            Map<String, Object> json = new LinkedHashMap<>();
            MeasuredCase measured = result.measured();
            json.put("id", measured.id());
            json.put("kind", measured.kind());
            json.put("name", measured.name());
            json.put("jvmOptions", measured.jvmOptions());
            json.put("gc", measured.gc());
            json.put("metrics", result.metrics().stream().map(Report::metric).toList());
            json.put("checks", result.checks().stream().map(Report::check).toList());
            json.put("verdict", result.verdict());
            json.put("remeasured", result.remeasured().map(again -> again.metrics().stream()
                .map(metric -> metric(new Comparison.MetricResult(metric, OptionalDouble.empty(),
                    OptionalDouble.empty(), "", "", ""))).toList()).orElse(null));
            cases.add(json);
        }
        return cases;
    }

    private static Map<String, Object> metric(final Comparison.MetricResult result) {
        Map<String, Object> json = new LinkedHashMap<>();
        MeasuredMetric metric = result.metric();
        json.put("name", metric.name());
        json.put("kind", Units.name(metric.kind()));
        json.put("unit", metric.unit());
        json.put("sourceUnit", metric.sourceUnit());
        json.put("value", finite(metric.value()));
        json.put("error", finite(metric.error()));
        json.put("samples", metric.samples());
        json.put("baseline", result.baseline().isPresent() ? result.baseline().getAsDouble() : null);
        json.put("limit", result.limit().isPresent() ? result.limit().getAsDouble() : null);
        json.put("limitSource", result.limitSource().isEmpty() ? null : result.limitSource());
        json.put("verdict", result.verdict());
        return json;
    }

    private static Map<String, Object> check(final Comparison.Check check) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("type", check.type());
        json.put("case", check.caseId());
        json.put("metric", check.metric());
        json.put("what", check.what());
        json.put("actual", finite(check.actual()));
        json.put("limit", finite(check.limit()));
        json.put("source", check.source());
        json.put("verdict", check.verdict());
        return json;
    }

    private static Map<String, Object> outcome(final RunSummary run) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("value", run.outcome().value());
        json.put("baselineFound", run.outcome().baselineFound());
        json.put("comparedWithBaseline", run.outcome().comparedWithBaseline());
        json.put("comparedForEveryMetric", run.outcome().comparedForEveryMetric());
        json.put("causes", run.outcome().causes());
        json.put("notChecked", run.outcome().notChecked());
        json.put("failures", run.comparison().failures().stream().map(Comparison.Failure::message).toList());
        json.put("missingFromBaseline", run.comparison().missing());
        json.put("staleInBaseline", run.comparison().stale());
        json.put("changedFromBaseline", run.comparison().changed());
        json.put("tooNoisy", run.comparison().tooNoisy());
        json.put("baselineFile", run.baselineFile().toString());
        return json;
    }

    /// A number, or JSON's `null` where it is not finite, which JSON cannot hold.
    private static Object finite(final double value) {
        return Double.isFinite(value) ? value : NullNode.getInstance();
    }

    static String markdown(final RunSummary run) {
        StringBuilder out = new StringBuilder("# soliscode-performance: ").append(run.module()).append("\n\n")
            .append("**").append(run.outcome().line()).append("**\n\n")
            .append("Run ").append(run.id()).append(", host key `").append(run.host().readableName()).append("`, ")
            .append(run.full() ? "full" : "filtered by `" + run.include().orElse("") + "`").append(", ")
            .append(compared(run)).append(".\n");
        baselineCoverage(out, run);
        for (final Comparison.Failure failure : run.comparison().failures()) {
            out.append("\n- Failed (").append(failure.type()).append("): ").append(failure.message());
        }
        for (final Comparison.CaseResult result : run.comparison().cases()) {
            caseTable(out, result);
        }
        thresholdTable(out, run.comparison().thresholds());
        return out.append('\n').toString();
    }

    private static String compared(final RunSummary run) {
        if (run.outcome().comparedWithBaseline()) {
            return "compared with " + run.baselineFile();
        }
        return run.outcome().baselineFound() ? "no metric compared with " + run.baselineFile()
            : "no baseline for this host";
    }

    /// The cases and metrics the baseline does not cover, and the command that records or updates it.
    private static void baselineCoverage(final StringBuilder out, final RunSummary run) {
        Comparison.Result result = run.comparison();
        coverage(out, "Missing from the baseline", result.missing());
        coverage(out, "Stale in the baseline", result.stale());
        coverage(out, "Changed from the baseline", result.changed());
        boolean gaps = !result.missing().isEmpty() || !result.stale().isEmpty() || !result.changed().isEmpty();
        if (gaps || !run.outcome().baselineFound()) {
            out.append("\nRecord or update the baseline from a passed full run on a clean tree: `mvn "
                + "soliscode-performance:baseline -pl ").append(run.path()).append(" -Dsoliscode.performance.baseline=")
                .append(run.outcome().baselineFound() ? "update" : "record").append("`.\n");
        }
    }

    private static void caseTable(final StringBuilder out, final Comparison.CaseResult result) {
        out.append("\n\n## ").append(result.measured().id()).append(": ").append(result.verdict())
            .append("\n\n| Metric | Value | Baseline | Change | Limit | Verdict |\n|---|---|---|---|---|---|\n");
        for (final Comparison.MetricResult metric : result.metrics()) {
            out.append(row(metric));
        }
        result.remeasured().ifPresent(again -> again.metrics().forEach(metric -> out.append("| ")
            .append(metric.name()).append(", re-measured | ").append(number(metric.value())).append(" ± ")
            .append(number(metric.error())).append(' ').append(metric.unit()).append(" | | | | |\n")));
        for (final Comparison.Check check : result.checks()) {
            out.append("| ").append(check.what()).append(" | ").append(number(check.actual())).append(" | | | ")
                .append(number(check.limit())).append(" | ").append(check.verdict()).append(" |\n");
        }
    }

    private static void thresholdTable(final StringBuilder out, final List<Comparison.Check> thresholds) {
        if (thresholds.isEmpty()) {
            return;
        }
        out.append("\n\n## Thresholds\n\n| Case | Metric | Value | Limit | Verdict |\n|---|---|---|---|---|\n");
        for (final Comparison.Check check : thresholds) {
            out.append("| ").append(check.caseId()).append(" | ").append(check.metric()).append(" | ")
                .append(number(check.actual())).append(" | ").append(number(check.limit())).append(" | ")
                .append(check.verdict()).append(" |\n");
        }
    }

    private static void coverage(final StringBuilder out, final String title, final List<String> ids) {
        if (!ids.isEmpty()) {
            out.append("\n").append(title).append(":\n");
            ids.forEach(id -> out.append("- ").append(id).append('\n'));
        }
    }

    private static String row(final Comparison.MetricResult result) {
        MeasuredMetric metric = result.metric();
        String baseline = result.baseline().isPresent() ? number(result.baseline().getAsDouble()) : "";
        String change = result.baseline().isPresent() && result.baseline().getAsDouble() != 0
            ? String.format(Locale.ROOT, "%+.1f%%", (metric.value() / result.baseline().getAsDouble() - 1) * 100)
            : "";
        String limit = result.limit().isPresent() ? number(result.limit().getAsDouble()) : "";
        return "| " + metric.name() + " | " + number(metric.value()) + " ± " + number(metric.error()) + " "
            + metric.unit() + " | " + baseline + " | " + change + " | " + limit + " | " + result.verdict() + " |\n";
    }

    static String csv(final RunSummary run) {
        StringBuilder out = new StringBuilder("case,metric,kind,unit,value,error,baseline,limit,verdict\n");
        for (final Comparison.CaseResult result : run.comparison().cases()) {
            for (final Comparison.MetricResult metric : result.metrics()) {
                out.append(String.join(",", quote(result.measured().id()), quote(metric.metric().name()),
                    Units.name(metric.metric().kind()), quote(metric.metric().unit()),
                    String.valueOf(metric.metric().value()), String.valueOf(metric.metric().error()),
                    metric.baseline().isPresent() ? String.valueOf(metric.baseline().getAsDouble()) : "",
                    metric.limit().isPresent() ? String.valueOf(metric.limit().getAsDouble()) : "",
                    quote(metric.verdict()))).append('\n');
            }
        }
        return out.toString();
    }

    /// A CSV field, quoted, since a case's id holds commas.
    private static String quote(final String field) {
        return "\"" + field.replace("\"", "\"\"") + "\"";
    }
}
