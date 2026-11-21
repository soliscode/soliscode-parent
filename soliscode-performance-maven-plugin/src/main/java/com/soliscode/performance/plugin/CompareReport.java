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
import java.util.Map;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.NullNode;
import com.soliscode.performance.MetricKind;

/// Writes an A/B comparison's `report.md` and `comparison.json` into its directory, each ending with the verdict
/// (design.md, section 12.6).
final class CompareReport {

    /// The comparison's JSON, in its directory.
    static final String JSON_FILE = "comparison.json";

    /// The comparison's report, in its directory.
    static final String REPORT = "report.md";

    /// What a comparison does not judge, which the report says (design.md, section 12.6).
    static final String NOT_JUDGED = "only each kind's rule on the medians: no measured-error condition, no "
        + "@Tolerance, and no factor, bound, threshold or too-noisy check, which are the gate's (run)";

    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private CompareReport() {
    }

    static void write(final Path directory, final CompareSummary summary) throws IOException {
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(JSON_FILE), JSON.writeValueAsString(json(summary)) + "\n");
        Files.writeString(directory.resolve(REPORT), markdown(summary));
    }

    static Map<String, Object> json(final CompareSummary summary) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("format", 1);
        json.put("id", summary.id());
        json.put("start", summary.start().toString());
        json.put("end", summary.end().toString());
        json.put("module", summary.module());
        json.put("plugin", summary.plugin());
        json.put("include", summary.properties().include().orElse(null));
        json.put("overrides", new TreeMap<>(summary.properties().overrides()));
        json.put("runs", summary.properties().runs());
        json.put("minimumRuns", AbComparison.MINIMUM_RUNS);
        Map<String, Object> rules = new LinkedHashMap<>();
        summary.rules().rules().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            Map<String, Object> rule = new LinkedHashMap<>();
            rule.put("relative", entry.getValue().relative());
            rule.put("absolute", entry.getValue().absolute());
            rule.put("unit", entry.getKey().canonicalUnit());
            rule.put("source", entry.getValue().source());
            rules.put(Units.name(entry.getKey()), rule);
        });
        json.put("rules", rules);
        List<Map<String, Object>> configurations = new ArrayList<>();
        String role = "a";
        for (final ModuleCompare.Configuration configuration : summary.configurations()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("role", role);
            entry.put("id", configuration.id());
            entry.put("class", configuration.className());
            entry.put("hostKey", configuration.key().readableName());
            entry.put("factors", new TreeMap<>(configuration.key().factors()));
            entry.put("completed", configuration.completed().size());
            List<Map<String, Object>> launches = new ArrayList<>();
            for (final ModuleCompare.Launch launch : configuration.runs()) {
                Map<String, Object> run = new LinkedHashMap<>();
                run.put("round", launch.round());
                run.put("completed", launch.cases().isPresent());
                run.put("error", launch.error().orElse(null));
                run.put("calls", launch.calls().isMissingNode() ? List.of() : launch.calls());
                launches.add(run);
            }
            entry.put("launches", launches);
            configurations.add(entry);
            role = "b";
        }
        json.put("configurations", configurations);
        json.put("endedEarly", summary.endedEarly().orElse(null));
        json.put("notJudged", NOT_JUDGED);
        List<Map<String, Object>> metrics = new ArrayList<>();
        for (final AbComparison.MetricResult metric : summary.result().metrics()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("case", metric.caseId());
            entry.put("caseKind", metric.caseKind());
            entry.put("metric", metric.metric());
            entry.put("kind", Units.name(metric.kind()));
            entry.put("unit", metric.unit());
            entry.put("a", metric.valuesA());
            entry.put("b", metric.valuesB());
            entry.put("medianA", finite(metric.medianA()));
            entry.put("medianB", finite(metric.medianB()));
            entry.put("limit", metric.limit().isPresent() ? metric.limit().getAsDouble() : NullNode.getInstance());
            entry.put("change", finite(metric.change()));
            entry.put("verdict", metric.verdict());
            metrics.add(entry);
        }
        json.put("metrics", metrics);
        json.put("verdict", summary.result().verdict());
        return json;
    }

    static String markdown(final CompareSummary summary) {
        StringBuilder out = new StringBuilder();
        out.append("# soliscode-performance: ").append(summary.module()).append(": compare ")
            .append(summary.properties().a()).append(" vs ").append(summary.properties().b()).append("\n\n");
        out.append("Comparison ").append(summary.id()).append(", ").append(summary.properties().runs())
            .append(" rounds, A B A B; a metric is judged on at least ").append(AbComparison.MINIMUM_RUNS)
            .append(" completed runs of each. B is judged against A; the verdict is a report, not the gate's.\n\n");
        out.append("| Role | Configuration | Class | Host key | Completed runs |\n|---|---|---|---|---|\n");
        String role = "A";
        for (final ModuleCompare.Configuration configuration : summary.configurations()) {
            out.append("| ").append(role).append(" | ").append(configuration.id()).append(" | `")
                .append(configuration.className()).append("` | `").append(configuration.key().readableName())
                .append("` | ").append(configuration.completed().size()).append(" of ")
                .append(configuration.runs().size()).append(" |\n");
            role = "B";
        }
        out.append('\n');
        differing(out, summary.configurations());
        summary.endedEarly().ifPresent(why -> out.append("- Ended early: ").append(why).append('\n'));
        for (final ModuleCompare.Configuration configuration : summary.configurations()) {
            for (final ModuleCompare.Launch launch : configuration.runs()) {
                launch.error().ifPresent(error -> out.append("- Incomplete: ").append(configuration.id())
                    .append(", round ").append(launch.round()).append(": ").append(error).append('\n'));
            }
        }
        out.append("\n## Rules\n\n| Kind | Relative | Absolute | Source |\n|---|---|---|---|\n");
        summary.rules().rules().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> out
            .append("| ").append(Units.name(entry.getKey())).append(" | ")
            .append(Report.number(entry.getValue().relative())).append(" | ")
            .append(Report.number(entry.getValue().absolute())).append(' ').append(entry.getKey().canonicalUnit())
            .append(" | ").append(entry.getValue().source()).append(" |\n"));
        out.append("\nJudged: ").append(NOT_JUDGED).append(".\n");
        String current = null;
        for (final AbComparison.MetricResult metric : summary.result().metrics()) {
            // a heading per case, by its kind and id, so that a scenario whose id is a benchmark's has its own
            String heading = metric.caseId() + " (" + metric.caseKind() + ")";
            if (!heading.equals(current)) {
                current = heading;
                out.append("\n## ").append(cell(current)).append("\n\n| Metric | Kind | ")
                    .append(summary.properties().a())
                    .append(" (median) | ").append(summary.properties().b())
                    .append(" (median) | Change | Limit | Verdict |\n|---|---|---|---|---|---|---|\n");
            }
            out.append("| ").append(cell(metric.metric())).append(" | ").append(Units.name(metric.kind())).append(" | ")
                .append(Report.number(metric.medianA())).append(' ').append(cell(metric.unit())).append(" | ")
                .append(Report.number(metric.medianB())).append(' ').append(cell(metric.unit())).append(" | ")
                .append(Double.isFinite(metric.change()) ? Report.number(metric.change() * 100) + "%" : "")
                .append(" | ")
                .append(metric.limit().isPresent() && metric.kind() != MetricKind.COUNT
                    ? Report.number(metric.limit().getAsDouble()) + " " + cell(metric.unit()) : "")
                .append(" | ").append(metric.verdict()).append(" |\n");
        }
        out.append("\n**Verdict: ").append(summary.line()).append("**\n");
        return out.toString();
    }

    /// Text as a Markdown table cell or heading holds it: a `|` escaped, a line break a space, so that a metric's name
    /// never shifts its row's columns.
    static String cell(final String text) {
        return text.replace("|", "\\|").replaceAll("[\\r\\n]+", " ");
    }

    /// Names the factors in which A's and B's keys differ, such as a configuration's own project factor.
    private static void differing(final StringBuilder out, final List<ModuleCompare.Configuration> configurations) {
        Map<String, String> a = configurations.getFirst().key().factors();
        Map<String, String> b = configurations.getLast().key().factors();
        TreeMap<String, String> names = new TreeMap<>(a);
        names.putAll(b);
        List<String> differ = names.keySet().stream().filter(name -> !String.valueOf(a.get(name))
            .equals(String.valueOf(b.get(name)))).map(name -> "`" + name + "`: " + a.getOrDefault(name, "none")
            + " in A, " + b.getOrDefault(name, "none") + " in B").toList();
        out.append(differ.isEmpty() ? "- The two keys are the same.\n" : "- The keys differ in " + String.join("; ",
            differ) + ".\n");
    }

    /// A number, or JSON's `null` where it is not finite, which JSON cannot hold.
    private static Object finite(final double value) {
        return Double.isFinite(value) ? value : NullNode.getInstance();
    }
}
