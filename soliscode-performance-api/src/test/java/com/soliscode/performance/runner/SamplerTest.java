/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/// The sampler's accounting, against a simulated process table and clock with every case of design.md's section 8.2,
/// on each OS's counters (32-bit and wrapping, as macOS's; 64-bit, as Linux's), and the real readers: Linux's
/// against a `/proc` of files, and macOS's on this machine.
class SamplerTest {

    private static final double EXACT = 0.02;

    private static final long FORK = 200;

    private static final long CHILD = 300;

    @TempDir
    private Path directory;

    private static Sampler sampler(final ProcessTable table) {
        return new Sampler(table, Sampler.INTERVAL);
    }

    @Test
    @DisplayName("The foreign CPU is the system's less the run's own, its live forks' totals included")
    void foreign() {
        SimulatedTable table = new SimulatedTable(8, Long.SIZE);
        Sampler sampler = sampler(table);
        table.start(FORK, SimulatedTable.RUNNER);
        sampler.sample();
        table.advance(60, 1.5, 0.5);
        table.use(SimulatedTable.RUNNER, 30);
        table.use(FORK, 60);
        sampler.sample();

        Sampler.Window window = sampler.windows().getFirst();
        assertThat(window.measured()).isTrue();
        assertThat(window.seconds()).isEqualTo(60.0);
        assertThat(window.systemCores()).isCloseTo(2.0, within(EXACT));
        assertThat(window.ownCores()).isCloseTo(1.5, within(EXACT));
        assertThat(window.foreignCores()).isCloseTo(0.5, within(EXACT));
    }

    @Test
    @DisplayName("A fork reaped between two samples is in the runner's total, so it is counted once")
    void forkReapedBetween() {
        SimulatedTable table = new SimulatedTable(4, Integer.SIZE);
        Sampler sampler = sampler(table);
        table.start(FORK, SimulatedTable.RUNNER);
        table.use(FORK, 5);
        sampler.sample();
        table.advance(60, 1, 0);
        table.use(FORK, 60);
        table.reap(FORK);
        sampler.sample();

        assertThat(sampler.windows().getFirst().ownCores()).isCloseTo(1.0, within(EXACT));
        assertThat(sampler.windows().getFirst().foreignCores()).isCloseTo(0.0, within(EXACT));
    }

    @Test
    @DisplayName("A fork that lives entirely between two samples is counted, through its parent's reaped part")
    void forkBetweenSamples() {
        SimulatedTable table = new SimulatedTable(4, Long.SIZE);
        Sampler sampler = sampler(table);
        sampler.sample();
        table.advance(60, 0.5, 0.25);
        table.start(FORK, SimulatedTable.RUNNER);
        table.use(FORK, 30);
        table.reap(FORK);
        sampler.sample();

        assertThat(sampler.windows().getFirst().ownCores()).isCloseTo(0.5, within(EXACT));
        assertThat(sampler.windows().getFirst().foreignCores()).isCloseTo(0.25, within(EXACT));
    }

    @Test
    @DisplayName("A scenario JVM's child that it reaps while it runs is in the JVM's total, counted once")
    void grandchild() {
        SimulatedTable table = new SimulatedTable(4, Long.SIZE);
        Sampler sampler = sampler(table);
        table.start(FORK, SimulatedTable.RUNNER);
        table.start(CHILD, FORK);
        sampler.sample();
        table.advance(60, 2, 0);
        table.use(FORK, 60);
        table.use(CHILD, 60);
        table.reap(CHILD);
        sampler.sample();

        assertThat(sampler.windows().getFirst().ownCores()).isCloseTo(2.0, within(EXACT));
        assertThat(sampler.windows().getFirst().foreignCores()).isCloseTo(0.0, within(EXACT));
    }

    @Test
    @DisplayName("A process that exits during a sample makes it read again")
    void exitDuringSample() {
        SimulatedTable table = new SimulatedTable(2, Long.SIZE);
        Sampler sampler = sampler(table);
        table.start(FORK, SimulatedTable.RUNNER);
        table.use(FORK, 1);
        table.after(3, () -> table.reap(FORK));
        sampler.sample();

        assertThat(sampler.samples().getFirst().attempts()).isEqualTo(2);
        assertThat(sampler.samples().getFirst().own()).isEqualTo(1_000_000_000L);
    }

    @Test
    @DisplayName("A child that starts and is reaped inside a sample changes the reaped part, so it is read again")
    void childInsideSample() {
        SimulatedTable table = new SimulatedTable(2, Long.SIZE);
        Sampler sampler = sampler(table);
        table.after(4, () -> {
            table.start(CHILD, SimulatedTable.RUNNER);
            table.use(CHILD, 0.001);
            table.reap(CHILD);
        });
        sampler.sample();

        assertThat(sampler.samples().getFirst().attempts()).isEqualTo(2);
        assertThat(sampler.samples().getFirst().own()).isEqualTo(1_000_000L);
    }

    @Test
    @DisplayName("A 32-bit counter that wraps between the two reads of one sample is unwrapped")
    void wrap() {
        SimulatedTable table = new SimulatedTable(2, Integer.SIZE).startingAt((1L << Integer.SIZE) - 1600);
        Sampler sampler = sampler(table);
        sampler.sample();
        table.advance(30, 1, 0);
        table.use(SimulatedTable.RUNNER, 30);
        // between the sample's two reads of the counters, each wraps past 2^32
        table.after(2, () -> {
            table.advance(2, 1, 0);
            table.use(SimulatedTable.RUNNER, 2);
        });
        sampler.sample();
        table.advance(30, 1, 0);
        table.use(SimulatedTable.RUNNER, 30);
        sampler.sample();

        assertThat(sampler.windows()).hasSize(2).allSatisfy(window -> {
            assertThat(window.measured()).isTrue();
            assertThat(window.systemCores()).isCloseTo(1.0, within(EXACT));
            assertThat(window.foreignCores()).isCloseTo(0.0, within(0.05));
        });
    }

    @Test
    @DisplayName("A cached answer whose ticks did not advance leaves the window unmeasured")
    void cached() {
        SimulatedTable table = new SimulatedTable(2, Integer.SIZE);
        Sampler sampler = sampler(table);
        sampler.sample();
        table.cache();
        table.advance(60, 0, 0);
        sampler.sample();

        assertThat(sampler.windows().getFirst().measured()).isFalse();
        assertThat(sampler.windows().getFirst().cause()).hasValueSatisfying(cause -> assertThat(cause)
            .contains("not fresh"));
    }

    @Test
    @DisplayName("A sample that fails 5 times leaves both its windows unmeasured; one that fails 4 times does not")
    void failures() {
        SimulatedTable table = new SimulatedTable(2, Long.SIZE);
        Sampler sampler = sampler(table);
        sampler.sample();
        table.advance(60, 0, 0);
        table.fail(Sampler.ATTEMPTS);
        sampler.sample();
        table.advance(60, 0, 0);
        table.fail(Sampler.ATTEMPTS - 1);
        sampler.sample();
        table.advance(60, 0, 0);
        sampler.sample();

        table.advance(60, 0, 0);
        table.fail(Sampler.ATTEMPTS);
        sampler.sample();

        // the last sample failing leaves the last window unmeasured, as a missing end sample would
        assertThat(sampler.windows()).extracting(Sampler.Window::measured).containsExactly(false, false, true, false);
        assertThat(sampler.windows().getFirst().cause()).hasValueSatisfying(cause -> assertThat(cause)
            .contains("the counters cannot be read"));
        assertThat(sampler.samples().get(2).attempts()).isEqualTo(Sampler.ATTEMPTS);
    }

    @Test
    @DisplayName("A sample that cannot be read consistently in 5 tries fails")
    void inconsistent() {
        SimulatedTable table = new SimulatedTable(2, Long.SIZE);
        Sampler sampler = sampler(table);
        // each attempt reads the counters, the list, every listed total, then the list again, at which a process starts
        int[] secondLists = {4, 9, 15, 22, 30};
        for (int i = 0; i < secondLists.length; i++) {
            long pid = FORK + i;
            table.after(secondLists[i], () -> table.start(pid, SimulatedTable.RUNNER));
        }
        sampler.sample();

        assertThat(sampler.samples().getFirst().failure()).hasValueSatisfying(failure -> assertThat(failure)
            .contains("consistently"));
    }

    @Test
    @DisplayName("A run shorter than the interval is one window, from its start to its last sample")
    void shortRun() throws Exception {
        SimulatedTable table = new SimulatedTable(2, Long.SIZE);
        Sampler sampler = new Sampler(table, Duration.ofHours(1));
        sampler.start();
        table.advance(30, 1, 0);
        table.use(SimulatedTable.RUNNER, 30);
        sampler.stop();

        assertThat(sampler.windows()).hasSize(1);
        assertThat(sampler.windows().getFirst().seconds()).isEqualTo(30.0);
        assertThat(sampler.windows().getFirst().foreignCores()).isCloseTo(0.0, within(EXACT));
        String json = Json.write(sampler.json());
        assertThat(json).contains("\"tickRate\":100.0").contains("\"measured\":true").contains("\"cause\":null");
    }

    @Test
    @DisplayName("The thread samples every interval until it is stopped")
    void thread() {
        Sampler sampler = new Sampler(new SimulatedTable(2, Long.SIZE), Duration.ofMillis(10));
        sampler.start();
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (sampler.samples().size() < 4 && System.nanoTime() < deadline) {
            Thread.onSpinWait();
        }
        sampler.stop();

        assertThat(sampler.samples().size()).isGreaterThan(3);
    }

    @Test
    @DisplayName("Linux's table reads /proc/stat's processors and a process's stat after the last parenthesis")
    void linux() throws Exception {
        Files.writeString(directory.resolve("stat"), """
            cpu  10 0 20 300 5 1 1 0 0 0
            cpu0 4 1 10 150 2 1 0 1 0 0
            cpu1 6 0 10 150
            intr 12345
            """);
        Files.createDirectories(directory.resolve("42"));
        Files.writeString(directory.resolve("42/stat"),
            "42 (java (main) x) S 1 42 42 0 -1 4194560 100 0 0 0 250 50 30 20 20 0 30 0 1000 0 0\n");
        LinuxProcessTable table = new LinuxProcessTable(directory, 100);

        long[][] counters = table.counters();
        assertThat(counters).hasDimensions(2, 8);
        assertThat(counters[0]).containsExactly(4, 1, 10, 150, 2, 1, 0, 1);
        assertThat(counters[1]).containsExactly(6, 0, 10, 150, 0, 0, 0, 0);
        assertThat(table.busy(0)).isTrue();
        assertThat(table.busy(3)).isFalse();
        assertThat(table.busy(7)).isTrue();
        assertThat(table.totals(42)).contains(new ProcessTable.Totals(3_000_000_000L, 500_000_000L));
        assertThat(table.totals(43)).isEmpty();
        assertThatThrownBy(() -> table.totals("garbage")).isInstanceOf(IOException.class);
        Files.writeString(directory.resolve("stat"), "intr 1\n");
        assertThatThrownBy(table::counters).hasMessageContaining("no cpuN line");
        assertThat(table.counterBits()).isEqualTo(Long.SIZE);
        assertThat(table.self()).isEqualTo(ProcessHandle.current().pid());
        assertThat(table.descendants()).isNotNull();
    }

    @Test
    @EnabledOnOs(OS.MAC)
    @DisplayName("macOS's table reads every processor's ticks and a reaped child's time on this machine")
    void macos() throws Exception {
        MacProcessTable table = new MacProcessTable();
        long[][] counters = table.counters();
        assertThat(counters).hasNumberOfRows(Runtime.getRuntime().availableProcessors());
        assertThat(counters[0]).hasSize(4);
        long self = ProcessHandle.current().pid();
        long before = table.totals(self).orElseThrow().reaped();
        Process child = new ProcessBuilder("/bin/sh", "-c", "i=0; while [ $i -lt 200000 ]; do i=$((i+1)); done")
            .start();
        assertThat(child.waitFor()).isZero();
        long after = table.totals(self).orElseThrow().reaped();
        assertThat(after - before).as("the reaped child's CPU, in ns").isGreaterThan(50_000_000L);
        assertThat(table.totals(Integer.MAX_VALUE)).isEmpty();
        assertThat(table.counterBits()).isEqualTo(Integer.SIZE);
        assertThat(table.busy(2)).isFalse();
        assertThat(ProcessTable.forThisOs()).isInstanceOf(MacProcessTable.class);
    }

    @Test
    @EnabledOnOs(OS.MAC)
    @DisplayName("On this machine, a fork that starts and exits between two samples is the run's own CPU, and the "
        + "ticks advance at 100 Hz")
    void macosForkBetweenSamples() throws Exception {
        MacProcessTable table = new MacProcessTable();
        Sampler sampler = new Sampler(table, Duration.ofHours(1));
        long[][] before = table.counters();
        long start = System.nanoTime();
        sampler.sample();
        Process fork = new ProcessBuilder("/bin/sh", "-c", "i=0; while [ $i -lt 300000 ]; do i=$((i+1)); done")
            .start();
        assertThat(fork.waitFor()).isZero();
        sampler.sample();
        long[][] after = table.counters();
        double seconds = (System.nanoTime() - start) / 1e9;

        Sampler.Window window = sampler.windows().getFirst();
        assertThat(window.measured()).as(window.cause().orElse("")).isTrue();
        assertThat(window.ownCores() * window.seconds()).as("the reaped fork's CPU, in s").isGreaterThan(0.1);
        double ticks = 0;
        for (int cpu = 0; cpu < before.length; cpu++) {
            for (int state = 0; state < before[cpu].length; state++) {
                ticks += after[cpu][state] - before[cpu][state];
            }
        }
        assertThat(ticks / before.length / seconds).as("ticks per processor per second").isBetween(90.0, 110.0);
    }

    @Test
    @DisplayName("load.json holds the table's rate, the interval, and each sample's and window's figures")
    void loadJson() {
        SimulatedTable table = new SimulatedTable(8, Long.SIZE);
        Sampler sampler = sampler(table);
        sampler.sample();
        table.advance(60, 1.5, 0.5);
        table.use(SimulatedTable.RUNNER, 90);
        sampler.sample();

        Sampler.Sample first = sampler.samples().getFirst();
        Sampler.Sample last = sampler.samples().getLast();
        Sampler.Window window = sampler.windows().getFirst();
        assertThat(last.wallMillis() - first.wallMillis()).isBetween(60_000L, 60_100L);
        assertThat(sampler.json()).isEqualTo(Map.of("format", 1, "tickRate", table.tickRate(),
            "intervalSeconds", Sampler.INTERVAL.toSeconds(),
            "samples", List.of(
                Map.of("wallMillis", first.wallMillis(), "attempts", 1, "failure", Optional.empty()),
                Map.of("wallMillis", last.wallMillis(), "attempts", 1, "failure", Optional.empty())),
            "windows", List.of(Map.of("startMillis", first.wallMillis(), "endMillis", last.wallMillis(),
                "seconds", window.seconds(), "systemCores", window.systemCores(), "ownCores", window.ownCores(),
                "foreignCores", window.foreignCores(), "measured", true, "cause", Optional.empty()))));
    }

    @Test
    @DisplayName("A table that cannot be read fails every sample, so every window is unmeasured")
    void unreadable() {
        Sampler sampler = sampler(new ProcessTable.Unreadable("not here"));
        sampler.sample();
        sampler.sample();

        assertThat(sampler.windows()).singleElement().satisfies(window -> {
            assertThat(window.measured()).isFalse();
            assertThat(window.cause()).hasValueSatisfying(cause -> assertThat(cause).contains("not here"));
        });
        assertThat(List.of(sampler.samples().getFirst().attempts())).containsExactly(Sampler.ATTEMPTS);
    }
}
