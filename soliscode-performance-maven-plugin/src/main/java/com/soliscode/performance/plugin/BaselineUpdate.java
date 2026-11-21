/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soliscode.performance.MetricKind;

/// The `baseline` goal's work on one module: `record`, `update` or `accept` the baseline for the latest run's host key
/// from that run, or `remove` the one for a named key (design.md, sections 7.2 and 12.3). No gate run writes a
/// baseline; each change is then a commit the user reviews.
final class BaselineUpdate {

    /// The actions.
    static final List<String> ACTIONS = List.of("record", "update", "accept", "remove");

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path basedir;
    private final Path gate;
    private final String name;
    private final LogSink log;

    BaselineUpdate(final Path moduleDirectory, final Path buildDirectory, final String moduleName,
                   final LogSink sink) {
        this.basedir = moduleDirectory;
        this.gate = buildDirectory.resolve(ModuleRun.GATE);
        this.name = moduleName;
        this.log = sink;
    }

    /// Applies the action, and returns the file it wrote or removed.
    Path apply(final String action, final Optional<String> hostKey) throws GateException {
        if (!ACTIONS.contains(action)) {
            throw new GateException(prefix() + "soliscode.performance.baseline is " + action + "; it is one of "
                + ACTIONS);
        }
        return "remove".equals(action) ? remove(hostKey) : write(action, latest());
    }

    private Path remove(final Optional<String> hostKey) throws GateException {
        String key = hostKey.orElseThrow(() -> new GateException(prefix() + "remove needs the host key, "
            + "-Dsoliscode.performance.hostKey=<the baseline file's name without .json>"));
        if (!key.matches("[a-z0-9-]+")) {
            throw new GateException(prefix() + "the host key " + key + " is not a baseline file's name: a host key's "
                + "readable name is lower-case letters, digits and -");
        }
        Path file = Baseline.file(basedir, key);
        try {
            if (!Files.deleteIfExists(file)) {
                throw new GateException(prefix() + "there is no baseline " + basedir.relativize(file) + " to remove");
            }
        } catch (final IOException e) {
            throw new GateException(prefix() + "the baseline " + file + " cannot be removed: " + e.getMessage());
        }
        log.info(prefix() + "removed the baseline " + basedir.relativize(file));
        return file;
    }

    private JsonNode latest() throws GateException {
        try {
            String id = Files.readString(gate.resolve(Report.LATEST)).strip();
            return JSON.readTree(Files.readString(gate.resolve(id).resolve(Report.RESULT)));
        } catch (final IOException e) {
            throw new GateException(prefix() + "there is no run to take a baseline from (" + e.getMessage()
                + "): run mvn soliscode-performance:run first");
        }
    }

    private Path write(final String action, final JsonNode run) throws GateException {
        refuse(action, run);
        String hostKey = run.path("host").path("key").asText();
        Path file = Baseline.file(basedir, hostKey);
        Optional<Baseline> old = Baseline.read(file);
        if ("record".equals(action) == old.isPresent()) {
            throw new GateException(prefix() + action
                + (old.isPresent() ? " found the baseline " : " found no baseline ") + basedir.relativize(file)
                + " for host " + hostKey + ": use "
                + (old.isPresent() ? "update" : "record"));
        }
        Map<String, Baseline.Entry> cases = new TreeMap<>();
        for (final JsonNode measured : run.path("cases")) {
            String id = measured.path("id").asText();
            Optional<Baseline.Entry> earlier = old.map(baseline -> baseline.cases().get(id));
            if (Comparison.TOO_NOISY.equals(measured.path("verdict").asText())) {
                earlier.ifPresent(entry -> cases.put(id, entry));
            } else {
                cases.put(id, entry(run, measured));
            }
        }
        Map<String, String> factors = new TreeMap<>();
        run.path("host").path("factors").properties().forEach(factor -> factors.put(factor.getKey(),
            factor.getValue().asText()));
        Baseline baseline = new Baseline(hostKey, factors, strings(run.path("run").path("fixtures")), cases);
        changes(old, baseline);
        try {
            baseline.write(basedir);
        } catch (final IOException e) {
            throw new GateException(prefix() + "the baseline " + file + " cannot be written: " + e.getMessage());
        }
        String runId = run.path("run").path("id").asText();
        log.info(prefix() + action + ": wrote " + basedir.relativize(file) + " from run " + runId + "; review it, and "
            + "commit it");
        // so that committing the file alone keeps the run's record for a release (design.md, section 12.8)
        Optional<Path> stamp;
        try {
            stamp = BaselineStamp.stamp(basedir, runId, file);
        } catch (final GateException e) {
            throw new GateException(prefix() + "wrote the baseline " + basedir.relativize(file) + ", but did not stamp "
                + "it from run " + runId + ": " + e.getMessage() + "; the release check needs a run after the "
                + "baseline's commit");
        }
        if (stamp.isEmpty()) {
            log.info(prefix() + "no baseline stamp could be written (no git working copy, or git could not hash the "
                + "file): the release check needs a run after the baseline's commit");
        }
        return file;
    }

    /// The run must be full and on a clean tree; `record` and `update` need it passed, `accept` failed on baseline
    /// comparisons alone, with no cause it is not checked for but too-noisy cases.
    private void refuse(final String action, final JsonNode run) throws GateException {
        JsonNode outcome = run.path("outcome");
        String value = outcome.path("value").asText();
        if (!run.path("run").path("full").asBoolean(false)) {
            throw new GateException(prefix() + action + " needs a full run, and the latest was filtered by "
                + run.path("run").path("include").asText());
        }
        if (!run.path("tree").path("clean").asBoolean(false)) {
            throw new GateException(prefix() + action + " needs a run on a clean tree, and the latest ran on a dirty "
                + "one: commit, and run again");
        }
        boolean accepted = "accept".equals(action) ? Outcome.FAILED.equals(value)
            && strings(outcome.path("causes")).equals(List.of("regression"))
            && strings(outcome.path("notChecked")).isEmpty() : Outcome.PASSED.equals(value);
        if (!accepted) {
            throw new GateException(prefix() + action + " needs " + ("accept".equals(action)
                ? "a run that failed on baseline comparisons alone" : "a passed run") + ", and the latest was "
                + value + " " + strings(outcome.path("causes")));
        }
    }

    private Baseline.Entry entry(final JsonNode run, final JsonNode measured) {
        JsonNode metrics = measured.path("remeasured").isArray() ? measured.path("remeasured")
            : measured.path("metrics");
        Map<String, Baseline.Value> values = new TreeMap<>();
        for (final JsonNode metric : metrics) {
            MetricKind kind = MetricKind.valueOf(metric.path("kind").asText().toUpperCase(Locale.ROOT));
            if (kind != MetricKind.COUNT) {
                values.put(metric.path("name").asText(), new Baseline.Value(kind,
                    metric.path("value").asDouble(Double.NaN), metric.path("error").asDouble(Double.NaN),
                    metric.path("samples").asInt(), run.path("run").path("id").asText(),
                    run.path("tree").path("commit").asText(), run.path("run").path("start").asText()));
            }
        }
        return new Baseline.Entry(strings(measured.path("jvmOptions")), measured.path("gc").asText(HostKey.UNKNOWN),
            values);
    }

    /// Prints every metric's old and new value, and each entry removed.
    private void changes(final Optional<Baseline> old, final Baseline baseline) {
        Map<String, Baseline.Entry> before = old.map(Baseline::cases).orElse(Map.of());
        baseline.cases().forEach((id, entry) -> entry.metrics().forEach((metric, value) -> {
            Optional<Baseline.Value> earlier = Optional.ofNullable(before.get(id))
                .map(found -> found.metrics().get(metric));
            log.info(prefix() + id + " " + metric + ": " + earlier.map(found -> Report.number(found.value()))
                .orElse("none") + " -> " + Report.number(value.value()) + " " + Units.canonical(value.kind(), ""));
        }));
        before.keySet().stream().filter(id -> !baseline.cases().containsKey(id))
            .forEach(id -> log.info(prefix() + id + ": removed, since the run no longer has it"));
        before.forEach((id, entry) -> Optional.ofNullable(baseline.cases().get(id)).ifPresent(kept -> entry.metrics()
            .forEach((metric, value) -> {
                if (!kept.metrics().containsKey(metric)) {
                    log.info(prefix() + id + " " + metric + ": " + Report.number(value.value()) + " -> none, since "
                        + "the run no longer has it");
                }
            })));
    }

    private static List<String> strings(final JsonNode array) {
        return array.isArray() ? JSON.convertValue(array, JSON.getTypeFactory().constructCollectionType(List.class,
            String.class)) : List.of();
    }

    private String prefix() {
        return "soliscode-performance: " + name + ": ";
    }
}
