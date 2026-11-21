/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PerformancePropertiesTest {

    @Test
    @DisplayName("The include and the overrides are read, the command line's over the JVM's, other names ignored")
    void readsProperties() throws GateException {
        PerformanceProperties properties = PerformanceProperties.read(
            Map.of("soliscode.performance.include", "Map", "soliscode.performance.forks", "1", "skipTests", "true"),
            Map.of("soliscode.performance.forks", "2", "soliscode.performance.threads", "4", "java.home", "/j"));

        assertThat(properties.include()).contains("Map");
        assertThat(properties.overrides()).containsExactlyInAnyOrderEntriesOf(Map.of("forks", "1", "threads", "4"));
        assertThat(properties.fixtures()).isEmpty();
    }

    @Test
    @DisplayName("The fixture properties are read apart from the overrides; another fixture is refused")
    void fixtures() throws GateException {
        PerformanceProperties properties = PerformanceProperties.read(Map.of("soliscode.performance.fixture.raw",
            "r", "soliscode.performance.fixture.host", "h"), Map.of());

        assertThat(properties.fixtures()).containsExactlyInAnyOrderEntriesOf(Map.of("raw", "r", "host", "h"));
        assertThat(properties.overrides()).isEmpty();
        assertThatThrownBy(() -> PerformanceProperties.read(Map.of("soliscode.performance.fixture.disk", "d"),
            Map.of())).hasMessageContaining("no property soliscode.performance.fixture.disk");
    }

    @Test
    @DisplayName("No property gives a full run with no override")
    void none() throws GateException {
        PerformanceProperties properties = PerformanceProperties.read(Map.of(), Map.of());

        assertThat(properties.include()).isEmpty();
        assertThat(properties.overrides()).isEmpty();
    }

    @Test
    @DisplayName("An unknown property under the prefix is refused, from the command line or the JVM")
    void unknownRefused() {
        assertThatThrownBy(() -> PerformanceProperties.read(Map.of("soliscode.performance.skip", "true"), Map.of()))
            .isInstanceOf(GateException.class)
            .hasMessageContaining("soliscode-performance:run has no property soliscode.performance.skip")
            .hasMessageContaining("soliscode.performance.include");
        assertThatThrownBy(() -> PerformanceProperties.read(Map.of(), Map.of("soliscode.performance.Forks", "1")))
            .hasMessageContaining("no property soliscode.performance.Forks");
    }
}
