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

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soliscode.performance.plugin.fixture.MachineReading;
import com.soliscode.performance.runner.RunnerFiles;

/// Reads a launch's windows from the runner's `load.json`, each with its foreign CPU, into the machine's `during`
/// readings, each on battery or in low-power mode if a power reading around it is (design.md, sections 8.2 and 12.4).
/// A launch with no `load.json`, or one with no window, is one reading whose load was not measured.
final class LoadWindows {

    private static final ObjectMapper JSON = new ObjectMapper();

    private LoadWindows() {
    }

    /// Reads the launch's windows and readings.
    ///
    /// @param raw the launch's raw directory
    /// @param power the power readings, in time order
    /// @param cores the logical cores a reading's quarter is of
    static Launch read(final Path raw, final List<PowerReading> power, final int cores) {
        Path load = raw.resolve(RunnerFiles.LOAD);
        List<Map<String, Object>> windows = new ArrayList<>();
        List<MachineReading> readings = new ArrayList<>();
        JsonNode tree;
        try {
            tree = JSON.readTree(Files.readString(load));
        } catch (final IOException | RuntimeException e) {
            return new Launch(List.of(Map.of("measured", false, "cause", "the runner wrote no " + RunnerFiles.LOAD)),
                List.of(new MachineReading("during", Double.NaN, cores, false, false, false)));
        }
        for (final JsonNode window : tree.path("windows")) {
            long start = window.path("startMillis").asLong();
            long end = window.path("endMillis").asLong();
            List<PowerReading> around = around(power, start, end);
            boolean measured = window.path("measured").asBoolean(false) && window.path("foreignCores").isNumber();
            readings.add(new MachineReading("during", measured ? window.path("foreignCores").asDouble() : Double.NaN,
                cores, around.stream().anyMatch(PowerReading::onBattery),
                around.stream().anyMatch(PowerReading::inLowPower), measured));
            Map<String, Object> json = new LinkedHashMap<>(JSON.convertValue(window,
                new TypeReference<Map<String, Object>>() { }));
            json.put("launch", String.valueOf(raw.getFileName()));
            windows.add(json);
        }
        if (readings.isEmpty()) {
            readings.add(new MachineReading("during", Double.NaN, cores, false, false, false));
            windows.add(Map.of("measured", false, "cause", RunnerFiles.LOAD + " has no window"));
        }
        return new Launch(windows, readings);
    }

    /// The power readings from the last at or before the window's start to the first at or after its end.
    static List<PowerReading> around(final List<PowerReading> power, final long startMillis, final long endMillis) {
        int first = 0;
        for (int i = 0; i < power.size(); i++) {
            if (power.get(i).time().toEpochMilli() <= startMillis) {
                first = i;
            }
        }
        int last = power.size() - 1;
        for (int i = power.size() - 1; i >= 0; i--) {
            if (power.get(i).time().toEpochMilli() >= endMillis) {
                last = i;
            }
        }
        return first > last ? List.of() : power.subList(first, last + 1);
    }

    /// A launch's windows, as the runner wrote them, and its readings.
    ///
    /// @param windows the windows
    /// @param readings a reading per window
    record Launch(List<Map<String, Object>> windows, List<MachineReading> readings) {

        Launch {
            windows = List.copyOf(windows);
            readings = List.copyOf(readings);
        }
    }
}
