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
import java.util.List;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soliscode.performance.runner.RunnerFiles;

/// The module's estimated time, from the runner's plan mode: a warning when it is over 20 minutes, naming the total
/// and the five longest benchmarks or scenarios; the run goes on, and its outcome is unchanged (design.md, sections
/// 8.3 and 12.4, R-55, D-13).
final class Estimate {

    /// The estimate past which the run warns.
    static final double LIMIT_SECONDS = 20 * 60;

    /// The benchmarks or scenarios the warning names.
    static final int LONGEST = 5;

    private static final ObjectMapper JSON = new ObjectMapper();

    private Estimate() {
    }

    /// Returns the warning for the plan in the raw directory, or empty if the estimate is within the limit.
    static List<String> warning(final Path raw, final String prefix) throws RunFailureException {
        JsonNode plan;
        try {
            plan = JSON.readTree(Files.readString(raw.resolve(RunnerFiles.PLAN)));
        } catch (final IOException e) {
            throw new RunFailureException(prefix + "the runner's plan " + raw.resolve(RunnerFiles.PLAN)
                + " cannot be read: " + e.getMessage(), e);
        }
        List<Item> items = new ArrayList<>();
        for (final JsonNode estimate : plan.path("estimates")) {
            items.add(new Item(estimate.path("name").asText(), estimate.path("cases").asInt(),
                estimate.path("seconds").asDouble()));
        }
        double total = items.stream().mapToDouble(Item::seconds).sum();
        if (total <= LIMIT_SECONDS) {
            return List.of();
        }
        String longest = items.stream().sorted(Comparator.comparingDouble(Item::seconds).reversed()).limit(LONGEST)
            .map(item -> item.name() + " (" + item.cases() + " cases, " + minutes(item.seconds()) + ")")
            .collect(Collectors.joining(", "));
        return List.of(prefix + "the run is estimated at " + minutes(total) + ", over the " + minutes(LIMIT_SECONDS)
            + " a module should take, the quiet wait apart; it goes on, and its outcome is unchanged. The longest: "
            + longest + ". Fewer forks, iterations or points shorten it");
    }

    private static String minutes(final double seconds) {
        return Report.number(seconds / 60) + " min";
    }

    private record Item(String name, int cases, double seconds) {
    }
}
