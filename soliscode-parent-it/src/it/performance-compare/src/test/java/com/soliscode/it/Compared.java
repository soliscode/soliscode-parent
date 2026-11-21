/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

/// The cases the comparison runs: work spins for microseconds, but sleeps a millisecond under the configuration
/// slow, which the runner names in the fork's system properties; noop does nothing under any.
@State(Scope.Benchmark)
public class Compared {

    private boolean slow;

    /// Reads the configuration the fork runs under.
    @Setup(Level.Trial)
    public void configuration() {
        slow = "slow".equals(System.getProperty("soliscode.performance.configuration"));
    }

    /// Spins, or sleeps under slow.
    ///
    /// @throws InterruptedException never
    @Benchmark
    public void work() throws InterruptedException {
        if (slow) {
            TimeUnit.MILLISECONDS.sleep(1);
        } else {
            Blackhole.consumeCPU(100);
        }
    }

    /// Does nothing.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    public void noop(final Blackhole blackhole) {
        blackhole.consume(1);
    }
}
