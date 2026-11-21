/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/// The host key's factors, the recorded values and the power, read from captured outputs of each platform (R-64): this
/// machine's for macOS arm64, and outputs written by hand from each command's documented format for the others (the
/// user's decision on #27).
class HostFactorsTest {

    private static final Instant NOW = Instant.parse("2026-11-18T12:00:00Z");

    @Test
    @DisplayName("macOS arm64: every factor from sysctl and sw_vers; on battery, not in low-power mode")
    void macosArm64() {
        CapturedHost host = new CapturedHost("macos-arm64");

        assertThat(HostFactors.read(host)).containsExactlyInAnyOrderEntriesOf(Map.of("cpu.arch", "arm64",
            "cpu.model", "Apple M5 Pro", "cpu.logical", "18", "cpu.physical", "18", "memory", "64", "os.name", "macos",
            "os.version", "27"));
        assertThat(HostFactors.recorded(host)).containsEntry("container", "none").containsEntry("cpu.limit", "none");
        PowerReading power = PowerReading.read(host, NOW);
        assertThat(power.onBattery()).isTrue();
        assertThat(power.lowPower()).isEqualTo("off");
        assertThat(power.thermal()).isEqualTo("nominal");
    }

    @Test
    @DisplayName("macOS x86-64: hyperthreads make the logical cores twice the physical; low-power mode, a speed limit")
    void macosX8664() {
        CapturedHost host = new CapturedHost("macos-x86-64");

        assertThat(HostFactors.read(host)).containsEntry("cpu.arch", "x86-64")
            .containsEntry("cpu.model", "Intel(R) Core(TM) i9-9880H CPU @ 2.30GHz").containsEntry("cpu.logical", "16")
            .containsEntry("cpu.physical", "8").containsEntry("memory", "16").containsEntry("os.version", "15");
        PowerReading power = PowerReading.read(host, NOW);
        assertThat(power.onBattery()).isFalse();
        assertThat(power.inLowPower()).isTrue();
        assertThat(power.thermal()).isEqualTo("CPU_Scheduler_Limit=100 CPU_Speed_Limit=72");
    }

    @Test
    @DisplayName("Linux x86-64: cpuinfo's model and core pairs, os-release and the kernel; bare metal, no limit")
    void linuxX8664() {
        CapturedHost host = new CapturedHost("linux-x86-64");

        assertThat(HostFactors.read(host)).containsExactlyInAnyOrderEntriesOf(Map.of("cpu.arch", "x86-64",
            "cpu.model", "Intel(R) Core(TM) i7-7700 CPU @ 3.60GHz", "cpu.logical", "8", "cpu.physical", "4",
            "memory", "31", "os.name", "ubuntu", "os.version", "24.04-6.8"));
        assertThat(HostFactors.recorded(host)).containsEntry("container", "none").containsEntry("cpu.limit", "none");
        PowerReading power = PowerReading.read(host, NOW);
        assertThat(power.power()).isEqualTo("mains");
        assertThat(power.lowPower()).isEqualTo("off");
        assertThat(power.governor()).isEqualTo("powersave");
        assertThat(power.thermal()).isEqualTo("45.00 C");
    }

    @Test
    @DisplayName("Linux arm64: no model name or core ids in cpuinfo, so lscpu's; a VM in a cgroup of 2 CPUs")
    void linuxArm64() {
        CapturedHost host = new CapturedHost("linux-arm64");

        assertThat(HostFactors.read(host)).containsExactlyInAnyOrderEntriesOf(Map.of("cpu.arch", "arm64",
            "cpu.model", "Neoverse-N1", "cpu.logical", "4", "cpu.physical", "4", "memory", "15", "os.name", "amzn",
            "os.version", "2023-6.1"));
        assertThat(HostFactors.recorded(host)).containsEntry("container", "amazon").containsEntry("cpu.limit", "2");
        PowerReading power = PowerReading.read(host, NOW);
        assertThat(power.power()).isEqualTo("mains");
        // no power-profiles-daemon: absent, so off, and nothing unread
        assertThat(power.lowPower()).isEqualTo("off");
        assertThat(power.unread()).isEmpty();
        assertThat(power.governor()).isEqualTo("none");
        assertThat(power.thermal()).isEqualTo("none");
    }

    @Test
    @DisplayName("A command that is missing, fails or prints nothing to parse gives unknown, which stays in the key")
    void unknown() {
        HostSource nothing = new Empty("linux");
        Map<String, String> factors = HostFactors.read(nothing);

        assertThat(factors).containsEntry("cpu.model", HostKey.UNKNOWN).containsEntry("cpu.physical", HostKey.UNKNOWN)
            .containsEntry("os.version", HostKey.UNKNOWN).hasSize(7);
        assertThat(HostFactors.recorded(nothing)).containsEntry("container", HostKey.UNKNOWN);
        assertThat(HostFactors.read(new Empty("macos"))).containsEntry("memory", HostKey.UNKNOWN)
            .containsEntry("os.name", "macos");
        assertThat(HostFactors.read(new Empty("windows 11"))).containsEntry("os.name", "windows 11")
            .containsEntry("cpu.logical", HostKey.UNKNOWN);
        assertThat(HostFactors.recorded(new Empty("windows 11"))).containsEntry("cpu.limit", HostKey.UNKNOWN);
        assertThat(PowerReading.read(new Empty("macos"), NOW).power()).isEqualTo(HostKey.UNKNOWN);
        assertThat(PowerReading.read(new Empty("windows 11"), NOW).onBattery()).isFalse();
        assertThat(HostFactors.cpuLimit("150000 100000")).isEqualTo("1.5");
        assertThat(HostFactors.cpuLimit("garbage")).isEqualTo(HostKey.UNKNOWN);
        assertThat(HostFactors.cgroupLimit(nothing)).isEqualTo(HostKey.UNKNOWN);
        assertThat(HostSource.osOf("Mac OS X")).isEqualTo("macos");
        assertThat(HostSource.osOf("Linux")).isEqualTo("linux");
    }

    @Test
    @DisplayName("The real source runs a command with its exit code, reads a file and lists a directory")
    void real() throws Exception {
        HostSource host = HostSource.real();

        assertThat(host.command("sh", "-c", "echo out; exit 3")).contains(HostSource.Output.of(3, "out\n"));
        assertThat(host.command("no-such-command-soliscode")).isEmpty();
        assertThat(host.succeeded("sh", "-c", "exit 1")).isEmpty();
        assertThat(host.file("/no/such/file")).isEmpty();
        assertThat(host.directory("/no/such/directory")).isEmpty();
        assertThat(host.directory("/")).isNotEmpty();
        assertThat(host.listing("/no/such/directory")).contains(List.of());
        assertThat(host.listing("/")).hasValueSatisfying(entries -> assertThat(entries).isNotEmpty());
        assertThat(host.command("/etc/hosts")).hasValueSatisfying(output -> assertThat(output.exit())
            .isEqualTo(HostSource.NOT_STARTED));
        // an interrupted wait is a command that did not run, never a missing one, and the interrupt is kept
        Path pid = Files.createTempFile("soliscode-performance-pid-", ".txt");
        Thread.currentThread().interrupt();
        Optional<HostSource.Output> interrupted = host.command("sh", "-c", "echo $$ > " + pid + "; exec sleep 30");
        assertThat(Thread.interrupted()).isTrue();
        assertThat(interrupted).hasValueSatisfying(output -> assertThat(output.exit())
            .isEqualTo(HostSource.NOT_STARTED));
        // the child is destroyed, not left to run: either it was killed before it wrote its pid, or that pid ends
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        String written = Files.readString(pid).strip();
        while (!written.isEmpty() && ProcessHandle.of(Long.parseLong(written)).map(ProcessHandle::isAlive)
            .orElse(false) && System.nanoTime() < deadline) {
            Thread.onSpinWait();
        }
        assertThat(written.isEmpty() || ProcessHandle.of(Long.parseLong(written)).map(ProcessHandle::isAlive)
            .orElse(false) == Boolean.FALSE).as("the interrupted child still runs").isTrue();
        Files.delete(pid);
        assertThat(host.os()).isIn("macos", "linux");
        assertThat(HostFactors.read(host)).doesNotContainValue("");
    }

    /// A host with nothing to read.
    private record Empty(String os) implements HostSource {

        @Override
        public String arch() {
            return "aarch64";
        }

        @Override
        public Optional<Output> command(final String... command) {
            return Optional.of(Output.of(1, ""));
        }

        @Override
        public Optional<String> file(final String path) {
            return Optional.empty();
        }

        @Override
        public List<String> directory(final String path) {
            return List.of();
        }
    }
}
