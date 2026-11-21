/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/// An absolute threshold from the module's `src/performance/thresholds.json`: a case's metric within a limit, in its
/// canonical unit, on the host keys it names (design.md, sections 6.3 rule 6 and 12.3).
///
/// @param caseId the case's id
/// @param metric the metric's name
/// @param limit the limit: a most on a lower-is-better metric, a least on a rate
/// @param hostKeys the host keys' readable names it applies on
record Threshold(String caseId, String metric, double limit, List<String> hostKeys) {

    /// Where a module keeps its thresholds, relative to its directory.
    static final Path FILE = Path.of("src", "performance", "thresholds.json");

    private static final ObjectMapper JSON = new ObjectMapper();

    Threshold {
        hostKeys = List.copyOf(hostKeys);
    }

    /// Reads the module's thresholds; none without the file.
    static List<Threshold> read(final Path basedir) throws GateException {
        Path file = basedir.resolve(FILE);
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        JsonNode root;
        try {
            root = JSON.readTree(Files.readString(file));
        } catch (final IOException e) {
            throw new GateException(file + " cannot be read: " + e.getMessage());
        }
        if (!root.isObject() || !root.path("thresholds").isArray() || root.size() != 1) {
            throw new GateException(file + " must be an object holding a thresholds array alone, "
                + "{\"thresholds\": [...]}: a file of another shape would drop every threshold silently");
        }
        List<Threshold> thresholds = new ArrayList<>();
        for (final JsonNode threshold : root.path("thresholds")) {
            thresholds.add(threshold(file, threshold));
        }
        return thresholds;
    }

    private static Threshold threshold(final Path file, final JsonNode threshold) throws GateException {
        List<String> hosts = new ArrayList<>();
        JsonNode hostKeys = threshold.path("hostKeys");
        if (!hostKeys.isArray()) {
            hosts.add("");
        }
        hostKeys.forEach(host -> hosts.add(host.isTextual() ? host.asText() : ""));
        Set<String> keys = new TreeSet<>();
        threshold.fieldNames().forEachRemaining(keys::add);
        if (!threshold.path("limit").isNumber() || threshold.path("case").asText().isEmpty()
            || threshold.path("metric").asText().isEmpty() || hosts.isEmpty() || hosts.contains("")
            || !Set.of("case", "metric", "limit", "hostKeys").containsAll(keys)) {
            throw new GateException(file + " has a threshold that is not a case, a metric, a numeric limit and a "
                + "non-empty list of host keys, with no other key: " + threshold);
        }
        return new Threshold(threshold.path("case").asText(), threshold.path("metric").asText(),
            threshold.path("limit").asDouble(), hosts);
    }
}
