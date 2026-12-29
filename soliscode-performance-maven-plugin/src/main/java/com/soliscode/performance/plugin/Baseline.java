/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soliscode.performance.MetricKind;

/// A module's baseline for one host key, `src/performance/baselines/<host key>.json`: the key's factors, the fixtures
/// it was recorded from, and per case and metric the value it was measured at (design.md, sections 7.1 and 12.3). It
/// is written with sorted keys and each metric on a line of its own, so that a change shows in a diff as one line per
/// metric.
///
/// @param hostKey the host key's readable name, which names the file
/// @param factors the key's factors
/// @param fixtures the fixtures of the run it was recorded from; none for a real run's
/// @param cases each case's entry, by id
record Baseline(String hostKey, Map<String, String> factors, List<String> fixtures, Map<String, Entry> cases) {

    /// Where a module keeps its baselines, relative to its directory.
    static final Path DIRECTORY = Path.of("src", "performance", "baselines");

    private static final ObjectMapper JSON = new ObjectMapper();

    Baseline {
        factors = Collections.unmodifiableSortedMap(new TreeMap<>(factors));
        fixtures = List.copyOf(fixtures);
        cases = Collections.unmodifiableSortedMap(new TreeMap<>(cases));
    }

    /// Returns the file of the host key's baseline in the module.
    static Path file(final Path basedir, final String hostKey) {
        return basedir.resolve(DIRECTORY).resolve(hostKey + ".json");
    }

    /// Reads the baseline file, if it exists.
    static Optional<Baseline> read(final Path file) throws GateException {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            JsonNode tree = JSON.readTree(Files.readString(file));
            Map<String, Entry> cases = new TreeMap<>();
            for (final Map.Entry<String, JsonNode> entry : tree.path("cases").properties()) {
                cases.put(entry.getKey(), entry(entry.getValue()));
            }
            Map<String, String> factors = new TreeMap<>();
            tree.path("factors").properties().forEach(factor -> factors.put(factor.getKey(),
                factor.getValue().asText()));
            return Optional.of(new Baseline(tree.path("hostKey").asText(), factors, strings(tree.path("fixtures")),
                cases));
        } catch (final IOException | IllegalArgumentException e) {
            throw new GateException("the baseline " + file + " cannot be read: " + e.getMessage());
        }
    }

    private static Entry entry(final JsonNode entry) {
        Map<String, Value> metrics = new TreeMap<>();
        for (final Map.Entry<String, JsonNode> metric : entry.path("metrics").properties()) {
            JsonNode value = metric.getValue();
            if (!value.path("value").isNumber() || !Double.isFinite(value.path("value").asDouble())) {
                throw new IllegalArgumentException("its metric " + metric.getKey() + " has no finite value");
            }
            metrics.put(metric.getKey(), new Value(MetricKind.valueOf(value.path("kind").asText()
                .toUpperCase(Locale.ROOT)), value.path("value").asDouble(Double.NaN),
                value.path("error").asDouble(Double.NaN), value.path("samples").asInt(),
                value.path("run").asText(), value.path("commit").asText(), value.path("date").asText()));
        }
        return new Entry(strings(entry.path("jvmOptions")), entry.path("gc").asText(HostKey.UNKNOWN), metrics);
    }

    private static List<String> strings(final JsonNode array) {
        List<String> strings = new ArrayList<>();
        array.forEach(item -> strings.add(item.asText()));
        return strings;
    }

    /// Writes the baseline into the module's directory, and returns its file.
    Path write(final Path basedir) throws IOException {
        Path file = file(basedir, hostKey);
        Files.createDirectories(basedir.resolve(DIRECTORY));
        Files.writeString(file, text());
        return file;
    }

    /// The file's text: sorted keys, two-space indentation, each metric's object on one line.
    String text() throws JsonProcessingException {
        StringBuilder out = new StringBuilder("{\n  \"cases\" : {");
        Iterator<Map.Entry<String, Entry>> entries = new TreeMap<>(cases).entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<String, Entry> entry = entries.next();
            out.append("\n    ").append(JSON.writeValueAsString(entry.getKey())).append(" : {\n      \"gc\" : ")
                .append(JSON.writeValueAsString(entry.getValue().gc())).append(",\n      \"jvmOptions\" : ")
                .append(JSON.writeValueAsString(entry.getValue().jvmOptions())).append(",\n      \"metrics\" : {");
            appendMetrics(out, entry.getValue().metrics());
            out.append("\n      }\n    }").append(entries.hasNext() ? "," : "");
        }
        out.append(cases.isEmpty() ? "}" : "\n  }").append(",\n  \"factors\" : {");
        Iterator<Map.Entry<String, String>> factorList = new TreeMap<>(factors).entrySet().iterator();
        while (factorList.hasNext()) {
            Map.Entry<String, String> factor = factorList.next();
            out.append("\n    ").append(JSON.writeValueAsString(factor.getKey())).append(" : ")
                .append(JSON.writeValueAsString(factor.getValue())).append(factorList.hasNext() ? "," : "");
        }
        return out.append(factors.isEmpty() ? "}" : "\n  }").append(",\n  \"fixtures\" : ")
            .append(JSON.writeValueAsString(fixtures)).append(",\n  \"format\" : 1,\n  \"hostKey\" : ")
            .append(JSON.writeValueAsString(hostKey)).append("\n}\n").toString();
    }

    private static void appendMetrics(final StringBuilder out, final Map<String, Value> metrics)
        throws JsonProcessingException {
        Iterator<Map.Entry<String, Value>> values = new TreeMap<>(metrics).entrySet().iterator();
        while (values.hasNext()) {
            Map.Entry<String, Value> metric = values.next();
            out.append("\n        ").append(JSON.writeValueAsString(metric.getKey())).append(" : ")
                .append(JSON.writeValueAsString(metric.getValue().json())).append(values.hasNext() ? "," : "");
        }
    }

    /// A case's entry: the effective options and the collector it was measured under, and its metrics.
    ///
    /// @param jvmOptions its effective options
    /// @param gc its JVM's collector, `unknown` in an entry written before #27 read it
    /// @param metrics its metrics, by name
    record Entry(List<String> jvmOptions, String gc, Map<String, Value> metrics) {

        Entry {
            jvmOptions = List.copyOf(jvmOptions);
            metrics = Collections.unmodifiableSortedMap(new TreeMap<>(metrics));
        }

        /// Returns an entry whose collector is not known.
        static Entry of(final List<String> jvmOptions, final Map<String, Value> metrics) {
            return new Entry(jvmOptions, HostKey.UNKNOWN, metrics);
        }
    }

    /// A metric's baseline value, in its kind's canonical unit, and the run it was taken from.
    ///
    /// @param kind its kind
    /// @param value its value
    /// @param error its error
    /// @param samples its samples
    /// @param run the run's id
    /// @param commit the run's commit
    /// @param date the run's start
    record Value(MetricKind kind, double value, double error, int samples, String run, String commit, String date) {

        Map<String, Object> json() {
            Map<String, Object> json = new TreeMap<>();
            json.put("commit", commit);
            json.put("date", date);
            json.put("error", error);
            json.put("kind", Units.name(kind));
            json.put("run", run);
            json.put("samples", samples);
            json.put("value", value);
            return json;
        }
    }
}
