/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/// A simulated process table and clock for the sampler's tests (design.md, section 8.2): processes that use CPU, are
/// started, and are reaped into their parents' totals as an OS keeps them; processors whose counters advance with the
/// clock, may wrap, or may be answered from a cache; and events that happen during a sample, after a given read.
final class SimulatedTable implements ProcessTable {

    /// The runner's own id.
    static final long RUNNER = 100;

    private static final double TICKS = 100;

    private final int processors;
    private final int bits;
    private final long[][] counters;
    private final Map<Long, Process> processes = new TreeMap<>();
    private final List<Event> events = new ArrayList<>();
    private long nanos;
    private long reads;
    private Optional<long[][]> cached = Optional.empty();
    private int failures;

    SimulatedTable(final int cpus, final int counterBits) {
        this.processors = cpus;
        this.bits = counterBits;
        this.counters = new long[cpus][2];
        processes.put(RUNNER, new Process(0));
    }

    /// Sets every processor's counters, as a long-running machine's would be.
    SimulatedTable startingAt(final long ticks) {
        for (final long[] cpu : counters) {
            cpu[0] = ticks;
            cpu[1] = ticks;
        }
        return this;
    }

    /// Moves the clock on, the system busy with the run's own CPU of the interval and the given foreign cores on top.
    void advance(final double seconds, final double ownCores, final double foreignCores) {
        nanos += Math.round(seconds * 1e9);
        double busy = (ownCores + foreignCores) * seconds * TICKS;
        double all = processors * seconds * TICKS;
        for (int cpu = 0; cpu < processors; cpu++) {
            add(cpu, 0, Math.round(busy / processors));
            add(cpu, 1, Math.round((all - busy) / processors));
        }
    }

    private void add(final int cpu, final int counter, final long ticks) {
        long value = counters[cpu][counter] + ticks;
        counters[cpu][counter] = bits < Long.SIZE ? value & ((1L << bits) - 1) : value;
    }

    /// Starts a process under a parent.
    void start(final long pid, final long parent) {
        processes.put(pid, new Process(parent));
    }

    /// Gives a process CPU time.
    void use(final long pid, final double seconds) {
        processes.get(pid).own += Math.round(seconds * 1e9);
    }

    /// Ends a process and reaps it: its own total and its reaped children's go to its parent's reaped part.
    void reap(final long pid) {
        Process gone = processes.remove(pid);
        processes.get(gone.parent).reaped += gone.own + gone.reaped;
    }

    /// Runs an action once the table has been read the given number of times more (a read of the counters, the list or
    /// a total).
    void after(final int moreReads, final Runnable action) {
        events.add(new Event(reads + moreReads, action));
    }

    /// Answers every read of the counters from now on with the last one, as a cache would.
    void cache() {
        cached = Optional.of(copy());
    }

    /// Makes the next reads of the counters fail.
    void fail(final int times) {
        failures = times;
    }

    @Override
    public long[][] counters() throws IOException {
        read();
        if (failures > 0) {
            failures--;
            throw new IOException("simulated failure");
        }
        return cached.orElseGet(this::copy);
    }

    private long[][] copy() {
        long[][] copy = new long[processors][];
        for (int cpu = 0; cpu < processors; cpu++) {
            copy[cpu] = counters[cpu].clone();
        }
        return copy;
    }

    @Override
    public int counterBits() {
        return bits;
    }

    @Override
    public boolean busy(final int counter) {
        return counter == 0;
    }

    @Override
    public double tickRate() {
        return TICKS;
    }

    @Override
    public long self() {
        return RUNNER;
    }

    @Override
    public List<Long> descendants() {
        read();
        return processes.keySet().stream().filter(pid -> pid != RUNNER).sorted().toList();
    }

    @Override
    public Optional<Totals> totals(final long pid) {
        read();
        return Optional.ofNullable(processes.get(pid)).map(process -> new Totals(process.own, process.reaped));
    }

    @Override
    public long nanoTime() {
        return nanos;
    }

    @Override
    public long wallMillis() {
        return nanos / 1_000_000;
    }

    private void read() {
        reads++;
        List<Event> due = events.stream().filter(event -> event.at() <= reads).toList();
        events.removeAll(due);
        due.forEach(event -> event.action().run());
    }

    private static final class Process {

        private final long parent;
        private long own;
        private long reaped;

        Process(final long parentPid) {
            this.parent = parentPid;
        }
    }

    private record Event(long at, Runnable action) {
    }
}
