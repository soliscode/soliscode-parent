/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class ScenarioMainTest {

    @TempDir
    private Path directory;

    @Test
    @DisplayName("A point is run once and its result written as JSON")
    void runsPoint() throws IOException {
        Path point = directory.resolve("point.properties");
        Files.writeString(point, "size=4\n");
        Path result = directory.resolve("result.json");

        int exit = ScenarioMain.run(new String[] {TestScenarios.Good.class.getName(), point.toString(),
            result.toString(), directory.toString(), request()});

        assertThat(exit).isZero();
        assertThat(Files.readString(result)).contains("{\"name\":\"rate\",\"kind\":\"RATE\",\"unit\":\"ops/s\","
            + "\"value\":250.0}");
    }

    @Test
    @DisplayName("A failing point writes its error beside the result, which the runner reads")
    void failingPoint() throws IOException {
        Path point = directory.resolve("point.properties");
        Files.writeString(point, "");
        Path result = directory.resolve("result.json");

        int exit = ScenarioMain.run(new String[] {TestScenarios.Failing.class.getName(), point.toString(),
            result.toString(), directory.toString(), request()});

        assertThat(exit).isEqualTo(1);
        assertThat(ScenarioMain.error(result)).contains("the failing scenario failed");
    }

    @Test
    @DisplayName("A scenario class that cannot be loaded fails the point")
    void missingClass() {
        Path result = directory.resolve("result.json");

        int exit = ScenarioMain.run(new String[] {"com.soliscode.Missing", "p", result.toString(), "s", "r"});

        assertThat(exit).isEqualTo(1);
        assertThat(ScenarioMain.error(result)).contains("ClassNotFoundException");
    }

    /// A request whose declared options are the scenario's context's.
    private String request() throws IOException {
        Path request = directory.resolve(RunnerFiles.REQUEST);
        new RunRequest("", Optional.empty(), Map.of(), Map.of(), List.of("-Ddeclared=1"), List.of()).store(request);
        return request.toString();
    }

    @Test
    @DisplayName("The scenario's context holds the request's declared options")
    void declaredOptions() throws IOException {
        Path point = directory.resolve("point.properties");
        Files.writeString(point, "size=1\n");
        Files.createDirectories(directory.resolve("scratch"));

        int exit = ScenarioMain.run(new String[] {TestScenarios.Good.class.getName(), point.toString(),
            directory.resolve("result.json").toString(), directory.resolve("scratch").toString(), request()});

        assertThat(exit).isZero();
        assertThat(directory.resolve("scratch/ran")).content().endsWith(" [-Ddeclared=1]");
    }

    @Test
    @DisplayName("Wrong arguments, or no error file, are reported")
    void wrongArguments() {
        assertThat(ScenarioMain.run(new String[0])).isEqualTo(2);
        assertThat(ScenarioMain.error(directory.resolve("none.json"))).isEqualTo("it wrote no error");
    }
}
