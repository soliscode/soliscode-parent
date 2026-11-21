/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.soliscode.performance.MetricKind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UnitsAndTolerancesTest {

    @Test
    @DisplayName("Each kind's units convert to its canonical unit; a unit not of the kind has no factor")
    void units() {
        assertThat(Units.factor(MetricKind.TIME, "us/op")).contains(1e3);
        assertThat(Units.factor(MetricKind.TIME, "ms")).contains(1e6);
        assertThat(Units.factor(MetricKind.TIME, "day")).contains(86_400e9);
        assertThat(Units.factor(MetricKind.TIME, "ops/s")).isEmpty();
        assertThat(Units.factor(MetricKind.RATE, "ops/ms")).contains(1e3);
        assertThat(Units.factor(MetricKind.RATE, "ns")).isEmpty();
        assertThat(Units.factor(MetricKind.ALLOCATION, "B/op")).contains(1.0);
        assertThat(Units.factor(MetricKind.LOSS, "%")).contains(1.0);
        assertThat(Units.factor(MetricKind.COUNT, "gcs")).contains(1.0);
        assertThat(Units.canonical(MetricKind.COUNT, "gcs")).isEqualTo("gcs");
        assertThat(Units.canonical(MetricKind.TIME, "ms")).isEqualTo("ns");
        assertThat(Units.name(MetricKind.ALLOCATION)).isEqualTo("allocation");
    }

    @Test
    @DisplayName("The module's tolerances replace the defaults, up to the ceilings")
    void moduleTolerances() throws GateException {
        assertThat(Tolerances.module(Map.of())).isEqualTo(Tolerances.DEFAULT);
        Tolerances module = Tolerances.module(Map.of("time", "0.08", "loss", " 1 "));
        assertThat(module).isEqualTo(new Tolerances(0.08, 0.01, 1.0));
        assertThat(module.of(MetricKind.RATE)).isEqualTo(0.08);
        assertThat(module.of(MetricKind.ALLOCATION)).isEqualTo(0.01);
        assertThat(module.of(MetricKind.LOSS)).isEqualTo(1.0);
        assertThat(module.of(MetricKind.COUNT)).isNaN();
    }

    @Test
    @DisplayName("A tolerance past its ceiling, below zero, not a number or unknown is refused")
    void refused() {
        assertThatThrownBy(() -> Tolerances.module(Map.of("time", "0.30"))).isInstanceOf(GateException.class)
            .hasMessageContaining("the module's <tolerances> sets the time tolerance to 0.3, but the gate's ceiling "
                + "for it is 0.25");
        assertThatThrownBy(() -> Tolerances.module(Map.of("allocation", "-1"))).hasMessageContaining("below 0");
        assertThatThrownBy(() -> Tolerances.module(Map.of("loss", "NaN"))).hasMessageContaining("not a finite");
        assertThatThrownBy(() -> Tolerances.module(Map.of("loss", "much"))).hasMessageContaining("not a number");
        assertThatThrownBy(() -> Tolerances.module(Map.of("speed", "1"))).hasMessageContaining("not a tolerance");
    }
}
