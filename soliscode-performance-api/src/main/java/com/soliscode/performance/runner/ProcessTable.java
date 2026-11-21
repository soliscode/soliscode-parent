/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/// What the sampler reads of the machine (design.md, sections 8.2 and 12.4): the system's cumulative CPU counters,
/// the runner's live descendants, each process's exit-inclusive CPU total, and the clocks. The real tables read
/// `/proc` on Linux and libproc and Mach on macOS; the tests' table is a simulated one.
interface ProcessTable {

    /// Returns each processor's cumulative counters, as the OS keeps them, which may wrap at [#counterBits()].
    ///
    /// @throws IOException if they cannot be read
    long[][] counters() throws IOException;

    /// Returns the width of a counter, after which it wraps: 32 on macOS, 64 on Linux.
    int counterBits();

    /// Returns whether the counter at the index counts busy time, not idle.
    boolean busy(int counter);

    /// Returns how many counter ticks one processor's counters advance by per second.
    double tickRate();

    /// Returns the runner's own process id.
    long self();

    /// Returns the runner's live descendants' ids, sorted.
    List<Long> descendants();

    /// Returns a process's exit-inclusive CPU total, in nanoseconds; empty if it cannot be read (it has exited).
    Optional<Totals> totals(long pid);

    /// Returns the monotonic clock, in nanoseconds.
    default long nanoTime() {
        return System.nanoTime();
    }

    /// Returns the wall clock, in milliseconds since the epoch.
    default long wallMillis() {
        return System.currentTimeMillis();
    }

    /// A process's CPU: its own, and that of the children it has reaped, which the OS keeps after they are gone.
    ///
    /// @param own its own user and system time, in nanoseconds
    /// @param reaped its reaped children's, in nanoseconds
    record Totals(long own, long reaped) {

        /// Returns the exit-inclusive total.
        long total() {
            return own + reaped;
        }
    }

    /// Returns the table for this OS: macOS's, Linux's, or one whose every read fails, so every window is unmeasured.
    static ProcessTable forThisOs() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        try {
            if (os.startsWith("mac")) {
                return new MacProcessTable();
            }
            if (os.startsWith("linux")) {
                return LinuxProcessTable.real();
            }
        } catch (final RuntimeException | LinkageError e) {
            return new Unreadable("the native calls cannot be made: " + e);
        }
        return new Unreadable("the CPU counters are read on macOS and Linux only, not on " + os);
    }

    /// A table that cannot be read.
    ///
    /// @param reason why
    record Unreadable(String reason) implements ProcessTable {

        @Override
        public long[][] counters() throws IOException {
            throw new IOException(reason);
        }

        @Override
        public int counterBits() {
            return Long.SIZE;
        }

        @Override
        public boolean busy(final int counter) {
            return false;
        }

        @Override
        public double tickRate() {
            return 1;
        }

        @Override
        public long self() {
            return ProcessHandle.current().pid();
        }

        @Override
        public List<Long> descendants() {
            return List.of();
        }

        @Override
        public Optional<Totals> totals(final long pid) {
            return Optional.empty();
        }
    }
}
