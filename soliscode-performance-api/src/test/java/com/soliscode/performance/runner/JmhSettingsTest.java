/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.runner.options.TimeValue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JmhSettingsTest {

    @Test
    @DisplayName("Every setting is read by its name, time setting both iteration lengths")
    void parsesEverySetting() throws ConfigurationException {
        JmhSettings settings = JmhSettings.parse(Map.of("mode", "sample", "forks", "2", "warmupIterations", "3",
            "measurementIterations", "4", "time", "50ms", "threads", "5", "timeUnit", "Microseconds"), "test");

        assertThat(settings).isEqualTo(new JmhSettings(Optional.of(Mode.SampleTime), Optional.of(2), Optional.of(3),
            Optional.of(4), Optional.of(TimeValue.milliseconds(50)), Optional.of(TimeValue.milliseconds(50)),
            Optional.of(5), Optional.of(TimeUnit.MICROSECONDS)));
        assertThat(JmhSettings.parse(Map.of(), "test").isEmpty()).isTrue();
        assertThat(settings.isEmpty()).isFalse();
    }

    @Test
    @DisplayName("An unknown setting is refused, listing the known ones")
    void unknownRefused() {
        assertThatThrownBy(() -> JmhSettings.parse(Map.of("skip", "true"), "the module's defaults"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("unknown JMH setting skip in the module's defaults; the settings are ")
            .hasMessageContaining("[forks, measurementIterations, mode, threads, time, timeUnit, warmupIterations]");
    }

    @Test
    @DisplayName("A value that is not valid is refused, naming the setting and its source")
    void invalidRefused() {
        assertThatThrownBy(() -> JmhSettings.parse(Map.of("forks", "-1"), "the command line's overrides"))
            .hasMessageContaining("the JMH setting forks in the command line's overrides is -1, which is not valid");
        assertThatThrownBy(() -> JmhSettings.parse(Map.of("forks", "two"), "test"))
            .hasMessageContaining("the JMH setting forks in test is two");
        assertThatThrownBy(() -> JmhSettings.parse(Map.of("mode", "fastest"), "test"))
            .hasMessageContaining("the JMH setting mode in test is fastest");
        assertThatThrownBy(() -> JmhSettings.parse(Map.of("threads", "0"), "test"))
            .hasMessageContaining("the JMH setting threads in test is 0, which is not valid: it must be at least 1");
        assertThatThrownBy(() -> JmhSettings.parse(Map.of("measurementIterations", "0"), "test"))
            .hasMessageContaining("measurementIterations in test is 0");
        assertThatThrownBy(() -> JmhSettings.parse(Map.of("timeUnit", "fortnights"), "test"))
            .hasMessageContaining("the JMH setting timeUnit in test is fortnights");
    }

    @Test
    @DisplayName("Settings over others keep their own and take the rest")
    void overOthers() throws ConfigurationException {
        JmhSettings mine = JmhSettings.parse(Map.of("forks", "1"), "test");

        JmhSettings merged = mine.over(JmhSettings.PLUGIN);

        assertThat(merged.forks()).contains(1);
        assertThat(merged.mode()).contains(Mode.AverageTime);
        assertThat(merged.timeUnit()).contains(TimeUnit.NANOSECONDS);
    }
}
