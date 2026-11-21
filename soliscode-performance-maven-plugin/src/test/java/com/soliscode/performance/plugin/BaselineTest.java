/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.soliscode.performance.MetricKind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BaselineTest {

    @TempDir
    private Path basedir;

    @Test
    @DisplayName("A baseline is written with sorted keys, a metric a line, and read back as written")
    void roundTrip() throws Exception {
        Baseline baseline = new Baseline("k-1", Map.of("os.name", "linux", "cpu.arch", "arm64"), List.of("host"),
            Map.of("b[]", Baseline.Entry.of(List.of("-Xmx1g"), Map.of("score", ComparisonTest.value(MetricKind.TIME,
                4.0, 0.5), "p99", ComparisonTest.value(MetricKind.TIME, 9.0, 1.0))),
                "a[]", Baseline.Entry.of(List.of(), Map.of("loss", ComparisonTest.value(MetricKind.LOSS, 1, 0)))));

        Path file = baseline.write(basedir);

        assertThat(file).isEqualTo(basedir.resolve("src/performance/baselines/k-1.json"));
        List<String> lines = Files.readAllLines(file);
        assertThat(lines).contains("        \"p99\" : {\"commit\":\"commit\",\"date\":\"date\",\"error\":1.0,"
            + "\"kind\":\"time\",\"run\":\"run\",\"samples\":10,\"value\":9.0},");
        assertThat(String.join("\n", lines)).containsSubsequence("\"a[]\"", "\"b[]\"", "\"factors\"", "\"cpu.arch\"",
            "\"os.name\"", "\"fixtures\" : [\"host\"]", "\"format\" : 1", "\"hostKey\" : \"k-1\"");
        assertThat(Baseline.read(file)).contains(baseline);
    }

    @Test
    @DisplayName("No file, no baseline; an empty one reads; one that is not JSON is refused")
    void reading() throws Exception {
        assertThat(Baseline.read(basedir.resolve("none.json"))).isEmpty();
        Baseline empty = new Baseline("e", Map.of(), List.of(), Map.of());
        assertThat(Baseline.read(empty.write(basedir))).contains(empty);
        Path broken = Files.writeString(basedir.resolve("broken.json"), "{");
        assertThatThrownBy(() -> Baseline.read(broken)).isInstanceOf(GateException.class)
            .hasMessageContaining("cannot be read");
        Path noValue = Files.writeString(basedir.resolve("no-value.json"), "{\"cases\":{\"a[]\":{\"metrics\":"
            + "{\"score\":{\"kind\":\"time\"}}}}}");
        assertThatThrownBy(() -> Baseline.read(noValue)).hasMessageContaining("its metric score has no finite value");
        Path noKind = Files.writeString(basedir.resolve("no-kind.json"), "{\"cases\":{\"a[]\":{\"metrics\":"
            + "{\"score\":{\"value\":1.0}}}}}");
        assertThatThrownBy(() -> Baseline.read(noKind)).isInstanceOf(GateException.class);
    }
}
