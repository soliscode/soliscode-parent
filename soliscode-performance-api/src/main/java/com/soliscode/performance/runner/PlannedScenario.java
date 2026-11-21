/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/// One scenario, planned: its class, its name, how often each point runs, and its points with their estimates.
///
/// @param className the scenario's class, which the scenario JVM loads
/// @param name the scenario's name
/// @param repeats the runs of each point, each in a fresh JVM
/// @param points the points' parameters
/// @param estimates each point's estimated time per run, in milliseconds
record PlannedScenario(String className, String name, int repeats, List<Map<String, String>> points,
                       List<Long> estimates) {

    PlannedScenario {
        points = points.stream().map(Map::copyOf).toList();
        estimates = List.copyOf(estimates);
    }

    /// Returns the estimated time of every point, in seconds: each `estimate(point) x repeats`, plus 1 s per JVM
    /// (design.md, sections 8.3 and 12.4).
    double estimateSeconds() {
        return estimates.stream()
            .mapToDouble(millis -> millis / 1000.0 * repeats + repeats * PlannedBenchmark.FORK_SECONDS).sum();
    }

    /// Returns what [RunnerFiles#DECLARATIONS] holds for this scenario, with each point's result files.
    Map<String, Object> declaration(final List<List<String>> results) {
        Map<String, Object> declaration = new LinkedHashMap<>();
        declaration.put("class", className);
        declaration.put("name", name);
        declaration.put("repeats", repeats);
        List<Map<String, Object>> declared = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("parameters", new TreeMap<>(points.get(i)));
            point.put("estimateMillis", estimates.get(i));
            point.put("results", results.get(i));
            declared.add(point);
        }
        declaration.put("points", declared);
        return declaration;
    }
}
