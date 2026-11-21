/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/// Samples the machine's CPU in the runner's JVM, at its start, every interval and as its last act, and computes each
/// window's foreign CPU: the CPU the whole system used, less what the runner and its descendants used, in cores
/// (design.md, sections 8.2 and 12.4, D-19). A sample reads the system's counters, lists the runner's descendants,
/// reads every listed process's exit-inclusive total, lists them again with their reaped-children part, and reads the
/// counters again; it is read again, at most [#ATTEMPTS] times, when the lists or a reaped part differ, since a child
/// was then reaped while it was read. Each counter is unwrapped across every read. A window between two samples is
/// unmeasured where either sample failed, or a processor's counters did not advance by [#FRESH] of the elapsed time.
final class Sampler {

    /// The samples a sample is read in before it fails.
    static final int ATTEMPTS = 5;

    /// The share of the elapsed time at the tick rate every processor's counters must advance by in a window.
    static final double FRESH = 0.9;

    /// The interval of the runner's samples.
    static final Duration INTERVAL = Duration.ofSeconds(60);

    private static final double NANOS = 1e9;

    private final ProcessTable table;
    private final Duration interval;
    private final List<Sample> samples = new ArrayList<>();
    private long[][] lastRaw = new long[0][];
    private long[][] offsets = new long[0][];
    private Optional<Thread> thread = Optional.empty();
    private final CountDownLatch stopped = new CountDownLatch(1);

    Sampler(final ProcessTable processes, final Duration every) {
        this.table = processes;
        this.interval = every;
    }

    /// Takes the first sample, and starts the daemon thread that takes one every interval.
    void start() {
        sample();
        Thread sampling = new Thread(this::loop, "soliscode-performance-sampler");
        sampling.setDaemon(true);
        sampling.start();
        thread = Optional.of(sampling);
    }

    /// Stops the thread and takes the last sample, after every child is reaped.
    void stop() {
        stopped.countDown();
        thread.ifPresent(sampling -> {
            try {
                sampling.join();
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        thread = Optional.empty();
        sample();
    }

    /// Samples every interval until stopped: by the latch, never by an interrupt, which would make a sample in
    /// progress fail its reads of `/proc` (an interruptible channel).
    private void loop() {
        try {
            while (!stopped.await(interval.toMillis(), TimeUnit.MILLISECONDS)) {
                sample();
            }
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /// Takes one sample, reading it again while it is inconsistent, at most [#ATTEMPTS] times.
    synchronized void sample() {
        String failure = "";
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            try {
                Optional<Sample> sample = read(attempt);
                if (sample.isPresent()) {
                    samples.add(sample.get());
                    return;
                }
                failure = "it could not be read consistently in " + ATTEMPTS + " tries: a child was reaped, or a "
                    + "process started or ended, while it was read";
            } catch (final IOException e) {
                failure = "the counters cannot be read: " + e.getMessage();
            }
        }
        long now = table.nanoTime();
        samples.add(new Sample(now, table.wallMillis(), Counters.NONE, Counters.NONE, 0, ATTEMPTS,
            Optional.of(failure)));
    }

    private Optional<Sample> read(final int attempt) throws IOException {
        long startNanos = table.nanoTime();
        long[][] first = table.counters();
        List<Long> listed = table.descendants();
        Map<Long, ProcessTable.Totals> totals = new TreeMap<>();
        for (final long pid : withSelf(listed)) {
            Optional<ProcessTable.Totals> read = table.totals(pid);
            if (read.isEmpty()) {
                return Optional.empty();
            }
            totals.put(pid, read.get());
        }
        List<Long> again = table.descendants();
        if (!again.equals(listed)) {
            return Optional.empty();
        }
        for (final long pid : withSelf(again)) {
            Optional<ProcessTable.Totals> read = table.totals(pid);
            ProcessTable.Totals earlier = totals.get(pid);
            if (read.isEmpty() || earlier == null || read.get().reaped() != earlier.reaped()) {
                return Optional.empty();
            }
        }
        long[][] second = table.counters();
        long endNanos = table.nanoTime();
        if (second.length != first.length) {
            // a processor went online or offline between the two reads
            return Optional.empty();
        }
        long own = totals.values().stream().mapToLong(ProcessTable.Totals::total).sum();
        return Optional.of(new Sample(startNanos + (endNanos - startNanos) / 2, table.wallMillis(),
            new Counters(unwrap(first)), new Counters(unwrap(second)), own, attempt, Optional.empty()));
    }

    private List<Long> withSelf(final List<Long> descendants) {
        List<Long> pids = new ArrayList<>();
        pids.add(table.self());
        pids.addAll(descendants);
        return pids;
    }

    /// Makes each counter monotonic across every read: a counter below its last read wrapped, once, at its width.
    private long[][] unwrap(final long[][] raw) {
        if (raw.length != lastRaw.length) {
            lastRaw = new long[raw.length][];
            offsets = new long[raw.length][];
        }
        long[][] unwrapped = new long[raw.length][];
        for (int cpu = 0; cpu < raw.length; cpu++) {
            if (lastRaw[cpu] == null || lastRaw[cpu].length != raw[cpu].length) {
                lastRaw[cpu] = raw[cpu].clone();
                offsets[cpu] = new long[raw[cpu].length];
            }
            unwrapped[cpu] = new long[raw[cpu].length];
            for (int counter = 0; counter < raw[cpu].length; counter++) {
                if (table.counterBits() < Long.SIZE && raw[cpu][counter] < lastRaw[cpu][counter]) {
                    offsets[cpu][counter] += 1L << table.counterBits();
                }
                lastRaw[cpu][counter] = raw[cpu][counter];
                unwrapped[cpu][counter] = raw[cpu][counter] + offsets[cpu][counter];
            }
        }
        return unwrapped;
    }

    /// Returns the samples taken so far.
    synchronized List<Sample> samples() {
        return List.copyOf(samples);
    }

    /// Returns each window between two consecutive samples.
    synchronized List<Window> windows() {
        List<Window> windows = new ArrayList<>();
        for (int i = 1; i < samples.size(); i++) {
            windows.add(window(samples.get(i - 1), samples.get(i)));
        }
        return windows;
    }

    private Window window(final Sample start, final Sample end) {
        double seconds = (end.nanos() - start.nanos()) / NANOS;
        Optional<String> unmeasured = start.failure().or(end::failure);
        if (unmeasured.isPresent()) {
            return Window.unmeasured(start, end, seconds, "a sample failed: " + unmeasured.get());
        }
        if (start.first().processors() != end.first().processors() || start.first().processors() == 0) {
            return Window.unmeasured(start, end, seconds, "the processors changed between its samples");
        }
        double busy = 0;
        double needed = FRESH * seconds * table.tickRate() - 1;
        for (int cpu = 0; cpu < start.first().processors(); cpu++) {
            double total = 0;
            for (int counter = 0; counter < start.first().counters(cpu); counter++) {
                double advanced = end.mean(cpu, counter) - start.mean(cpu, counter);
                total += advanced;
                if (table.busy(counter)) {
                    busy += advanced;
                }
            }
            if (total < needed) {
                return Window.unmeasured(start, end, seconds, "processor " + cpu + "'s counters advanced by " + total
                    + " ticks in " + seconds + " s, less than " + FRESH + " of the elapsed time at "
                    + table.tickRate() + " Hz: the counters were not fresh");
            }
        }
        double system = busy / table.tickRate() / seconds;
        double own = (end.own() - start.own()) / NANOS / seconds;
        return new Window(start.wallMillis(), end.wallMillis(), seconds, system, own, Math.max(0, system - own), true,
            Optional.empty());
    }

    /// Returns `load.json`: the tick rate, the interval, the samples' attempts and failures, and the windows.
    Map<String, Object> json() {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("format", 1);
        json.put("tickRate", table.tickRate());
        json.put("intervalSeconds", interval.toSeconds());
        json.put("samples", samples().stream().map(Sample::json).toList());
        json.put("windows", windows().stream().map(Window::json).toList());
        return json;
    }

    /// One sample: its time, the counters' two reads, unwrapped, the run's own CPU and how many reads it took.
    ///
    /// @param nanos the monotonic clock at its middle
    /// @param wallMillis the wall clock at its end
    /// @param first the counters' first read, per processor
    /// @param second their second
    /// @param own the runner's and its live descendants' exit-inclusive totals, in nanoseconds
    /// @param attempts the reads it took
    /// @param failure why it failed, if it did
    record Sample(long nanos, long wallMillis, Counters first, Counters second, long own, int attempts,
                  Optional<String> failure) {

        /// A counter's endpoint: the mean of its two reads.
        double mean(final int cpu, final int counter) {
            return (first.get(cpu, counter) + (double) second.get(cpu, counter)) / 2;
        }

        Map<String, Object> json() {
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("wallMillis", wallMillis);
            json.put("attempts", attempts);
            json.put("failure", failure);
            return json;
        }
    }

    /// One window between two samples.
    ///
    /// @param startMillis its start, on the wall clock
    /// @param endMillis its end
    /// @param seconds its length, on the monotonic clock
    /// @param systemCores the CPU the system used, in cores
    /// @param ownCores the CPU the run's own processes used
    /// @param foreignCores the rest, never below zero
    /// @param measured whether it was measured
    /// @param cause why not
    record Window(long startMillis, long endMillis, double seconds, double systemCores, double ownCores,
                  double foreignCores, boolean measured, Optional<String> cause) {

        static Window unmeasured(final Sample start, final Sample end, final double seconds, final String cause) {
            return new Window(start.wallMillis(), end.wallMillis(), seconds, Double.NaN, Double.NaN, Double.NaN, false,
                Optional.of(cause));
        }

        Map<String, Object> json() {
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("startMillis", startMillis);
            json.put("endMillis", endMillis);
            json.put("seconds", seconds);
            json.put("systemCores", systemCores);
            json.put("ownCores", ownCores);
            json.put("foreignCores", foreignCores);
            json.put("measured", measured);
            json.put("cause", cause);
            return json;
        }
    }

    /// One read of every processor's counters, unwrapped.
    static final class Counters {

        static final Counters NONE = new Counters(new long[0][]);

        private final long[][] values;

        Counters(final long[][] counters) {
            this.values = counters.clone();
        }

        int processors() {
            return values.length;
        }

        int counters(final int cpu) {
            return values[cpu].length;
        }

        long get(final int cpu, final int counter) {
            return values[cpu][counter];
        }
    }
}
