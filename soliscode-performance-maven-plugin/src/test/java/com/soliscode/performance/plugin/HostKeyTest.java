/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HostKeyTest {

    @Test
    @DisplayName("The canonical form is each factor by name; the readable name leaves unknowns out, then a hash")
    void names() {
        Map<String, String> factors = new TreeMap<>(Map.of("cpu.arch", "arm64", "cpu.model", "Apple M5 Pro",
            "cpu.logical", "18", "memory", "64", "os.name", "mac os x", "os.version", "unknown", "jvm.feature", "25",
            "jvm.gc", "g1"));
        HostKey key = new HostKey(factors);

        assertThat(key.canonical()).startsWith("cpu.arch=arm64\ncpu.logical=18\n").endsWith("os.version=unknown\n");
        assertThat(key.readableName()).matches("arm64-apple-m5-pro-18c-64g-mac-os-x-jdk25-g1-[0-9a-f]{8}");
        factors.put("project.idle", "spin");
        assertThat(new HostKey(factors).readableName()).startsWith("arm64-apple-m5-pro-18c-64g-mac-os-x-jdk25-g1-")
            .isNotEqualTo(key.readableName());
    }

    @Test
    @DisplayName("The real key holds this JVM's factors, the runner's, the declared options and the project's")
    void real() {
        HostKey key = HostKey.real(new CapturedHost("macos-x86-64"), new HostKey.RunnerJvm("Oracle", "25.0.1", "25",
            List.of("ZGC Cycles", "ZGC Pauses")), List.of("-Xmx1g", "-Dx=y", "-XX:+UseZGC"), Map.of("idle", "spin"),
            CpuSet.UNPINNED);

        assertThat(key.factors()).containsEntry("jvm.gc", "zgc").containsEntry("jvm.vendor", "Oracle")
            .containsEntry("jvm.options", "-Xmx1g -XX:+UseZGC").containsEntry("project.idle", "spin")
            .containsEntry("cpu.model", "Intel(R) Core(TM) i9-9880H CPU @ 2.30GHz").containsEntry("cpu.logical", "16")
            .containsEntry("cpu.set", "none").containsEntry("memory", "16");
        assertThat(key.readableName()).matches("x86-64-intel-core-i9-9880h-cpu-16c-16g-macos-15-jdk25-zgc-[0-9a-f]{8}");
        assertThat(HostKey.logicalCores("12")).isEqualTo(12);
        assertThat(HostKey.logicalCores(HostKey.UNKNOWN)).isEqualTo(Runtime.getRuntime().availableProcessors());
    }

    @Test
    @DisplayName("Architectures and collectors are named as the key writes them")
    void namesFactors() {
        assertThat(HostKey.arch("aarch64")).isEqualTo("arm64");
        assertThat(HostKey.arch("amd64")).isEqualTo("x86-64");
        assertThat(HostKey.arch("riscv64")).isEqualTo("riscv64");
        assertThat(HostKey.gc(List.of("G1 Young Generation"))).isEqualTo("g1");
        assertThat(HostKey.gc(List.of("PS Scavenge", "PS MarkSweep"))).isEqualTo("parallel");
        assertThat(HostKey.gc(List.of("Copy", "MarkSweepCompact"))).isEqualTo("serial");
        assertThat(HostKey.gc(List.of())).isEqualTo(HostKey.UNKNOWN);
        assertThat(HostKey.performanceOptions(List.of("-Xms1g", "-Xmn1m", "-ea", "-XX:ActiveProcessorCount=2")))
            .containsExactly("-Xms1g", "-Xmn1m", "-XX:ActiveProcessorCount=2");
    }
}
