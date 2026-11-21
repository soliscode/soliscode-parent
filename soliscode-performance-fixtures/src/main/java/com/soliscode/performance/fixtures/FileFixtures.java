/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.fixtures;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soliscode.performance.plugin.fixture.FixtureSource;
import com.soliscode.performance.plugin.fixture.Fixtures;
import com.soliscode.performance.plugin.fixture.MachineReading;
import com.soliscode.performance.plugin.fixture.RawFixture;

/// Reads the fixtures from files in the module, each named by its property's value, relative to the module: `host`,
/// a JSON object of factors; `machine`, `{"readings": [...]}`; `raw`, a directory whose `first/` is a launch's raw
/// output and whose `remeasure/` (or `first/`, without one) each re-measure's (design.md, section 12.3); and `clock`,
/// `simulated`, the quiet wait's clock, whose sleep then advances it at once (section 12.4).
public final class FileFixtures implements FixtureSource {

    private static final ObjectMapper JSON = new ObjectMapper();

    /// Creates the source, as `ServiceLoader` does.
    public FileFixtures() {
        // nothing to set up: each read names its files
    }

    @Override
    public Fixtures read(final Path basedir, final Map<String, String> properties) throws IOException {
        Optional<Map<String, String>> host = Optional.empty();
        String hostFile = properties.get("host");
        if (hostFile != null) {
            host = Optional.of(host(basedir.resolve(hostFile)));
        }
        Optional<List<MachineReading>> machine = Optional.empty();
        String machineFile = properties.get("machine");
        if (machineFile != null) {
            machine = Optional.of(machine(basedir.resolve(machineFile)));
        }
        Optional<RawFixture> raw = Optional.empty();
        String rawDirectory = properties.get("raw");
        if (rawDirectory != null) {
            raw = Optional.of(raw(basedir.resolve(rawDirectory)));
        }
        String clock = properties.get("clock");
        if (clock != null && !"simulated".equals(clock)) {
            throw new IOException("the clock fixture is simulated or nothing, not " + clock);
        }
        return new Fixtures(host, machine, raw, clock != null);
    }

    private static Map<String, String> host(final Path file) throws IOException {
        Map<String, String> factors = new TreeMap<>();
        tree(file).properties().forEach(factor -> factors.put(factor.getKey(), factor.getValue().asText()));
        if (factors.isEmpty()) {
            throw new IOException("the host fixture " + file + " names no factor");
        }
        return factors;
    }

    private static List<MachineReading> machine(final Path file) throws IOException {
        List<MachineReading> readings = new ArrayList<>();
        for (final JsonNode reading : tree(file).path("readings")) {
            readings.add(new MachineReading(reading.path("when").asText(), reading.path("load").asDouble(),
                reading.path("logicalCores").asInt(), reading.path("onBattery").asBoolean(),
                reading.path("lowPower").asBoolean(), reading.path("measured").asBoolean(true)));
        }
        if (readings.isEmpty()) {
            throw new IOException("the machine fixture " + file + " has no reading");
        }
        return readings;
    }

    private static RawFixture raw(final Path directory) throws IOException {
        Path first = directory.resolve("first");
        if (!Files.isDirectory(first)) {
            throw new IOException("the raw fixture " + directory + " has no first/");
        }
        Path remeasure = Files.isDirectory(directory.resolve("remeasure")) ? directory.resolve("remeasure") : first;
        return (again, raw) -> copy(again ? remeasure : first, raw);
    }

    private static void copy(final Path from, final Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (final Path file : files.sorted(Comparator.naturalOrder()).toList()) {
                Path target = to.resolve(from.relativize(file).toString());
                if (Files.isDirectory(file)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(file, target);
                }
            }
        }
    }

    private static JsonNode tree(final Path file) throws IOException {
        return JSON.readTree(Files.readString(file));
    }
}
