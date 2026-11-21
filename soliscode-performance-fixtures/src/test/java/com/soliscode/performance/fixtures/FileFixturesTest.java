/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.fixtures;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.ServiceLoader;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.soliscode.performance.plugin.fixture.FixtureSource;
import com.soliscode.performance.plugin.fixture.Fixtures;
import com.soliscode.performance.plugin.fixture.MachineReading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileFixturesTest {

    @TempDir
    private Path basedir;

    @Test
    @DisplayName("The plugin finds the source as a service")
    void isAService() {
        assertThat(ServiceLoader.load(FixtureSource.class)).singleElement().isInstanceOf(FileFixtures.class);
    }

    @Test
    @DisplayName("No property, no fixture")
    void readsNothing() throws Exception {
        Fixtures fixtures = new FileFixtures().read(basedir, Map.of());

        assertThat(fixtures.hostFactors()).isEmpty();
        assertThat(fixtures.machine()).isEmpty();
        assertThat(fixtures.raw()).isEmpty();
    }

    @Test
    @DisplayName("The host's factors and the machine's readings are read from the files the properties name")
    void readsHostAndMachine() throws Exception {
        Files.writeString(basedir.resolve("host.json"), "{\"cpu.arch\":\"arm64\",\"cpu.logical\":8}");
        Files.writeString(basedir.resolve("machine.json"), "{\"readings\":[{\"when\":\"before\",\"load\":7.5,"
            + "\"logicalCores\":10,\"onBattery\":false,\"lowPower\":true},{\"when\":\"after\",\"measured\":false}]}");

        Fixtures fixtures = new FileFixtures().read(basedir, Map.of("host", "host.json", "machine", "machine.json"));

        assertThat(fixtures.hostFactors()).contains(Map.of("cpu.arch", "arm64", "cpu.logical", "8"));
        assertThat(fixtures.machine()).hasValueSatisfying(readings -> assertThat(readings).containsExactly(
            new MachineReading("before", 7.5, 10, false, true, true),
            new MachineReading("after", 0, 0, false, false, false)));
    }

    @Test
    @DisplayName("The raw fixture writes first/ for the first launch and remeasure/ for each re-measure")
    void writesRaw() throws Exception {
        Files.createDirectories(basedir.resolve("raw/first/sub"));
        Files.writeString(basedir.resolve("raw/first/declarations.json"), "first");
        Files.writeString(basedir.resolve("raw/first/sub/a.json"), "a");
        Files.createDirectories(basedir.resolve("raw/remeasure"));
        Files.writeString(basedir.resolve("raw/remeasure/declarations.json"), "again");
        Fixtures fixtures = new FileFixtures().read(basedir, Map.of("raw", "raw"));
        Path first = Files.createDirectories(basedir.resolve("out/1"));
        Path again = Files.createDirectories(basedir.resolve("out/2"));

        fixtures.raw().orElseThrow().write(false, first);
        fixtures.raw().orElseThrow().write(true, again);

        assertThat(first.resolve("declarations.json")).hasContent("first");
        assertThat(first.resolve("sub/a.json")).hasContent("a");
        assertThat(again.resolve("declarations.json")).hasContent("again");
    }

    @Test
    @DisplayName("Without remeasure/, a re-measure writes first/ again")
    void remeasuresFirst() throws Exception {
        Files.createDirectories(basedir.resolve("raw/first"));
        Files.writeString(basedir.resolve("raw/first/declarations.json"), "first");
        Path again = Files.createDirectories(basedir.resolve("out"));

        new FileFixtures().read(basedir, Map.of("raw", "raw")).raw().orElseThrow().write(true, again);

        assertThat(again.resolve("declarations.json")).hasContent("first");
    }

    @Test
    @DisplayName("An empty or missing fixture is refused")
    void refusesEmpty() throws Exception {
        Files.writeString(basedir.resolve("host.json"), "{}");
        Files.writeString(basedir.resolve("machine.json"), "{\"readings\":[]}");
        FileFixtures fixtures = new FileFixtures();

        assertThatThrownBy(() -> fixtures.read(basedir, Map.of("host", "host.json"))).hasMessageContaining("no factor");
        assertThatThrownBy(() -> fixtures.read(basedir, Map.of("machine", "machine.json")))
            .hasMessageContaining("no reading");
        assertThatThrownBy(() -> fixtures.read(basedir, Map.of("raw", "nowhere"))).hasMessageContaining("no first/");
    }
}
