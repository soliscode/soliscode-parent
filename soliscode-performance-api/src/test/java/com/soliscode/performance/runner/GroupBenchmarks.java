/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Group;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.infra.Blackhole;

import com.soliscode.performance.AllocationBound;
import com.soliscode.performance.Factor;

/// JMH groups, which JMH lists by the group's name: one whose members declare their mode and bound once, and two
/// whose members declare a limit differently, a bound and their factors.
public class GroupBenchmarks {

    /// The first member of `pingPong`, which declares the group's mode and bound.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @Group("pingPong")
    @BenchmarkMode(Mode.Throughput)
    @AllocationBound(bytesPerOp = 2.0)
    public void ping(final Blackhole blackhole) {
        blackhole.consume(1);
    }

    /// The second member of `pingPong`.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @Group("pingPong")
    public void pong(final Blackhole blackhole) {
        blackhole.consume(2);
    }

    /// A member of `factors`, with one factor.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @Group("factors")
    @Factor(reference = "ping", max = 1.2)
    public void oneFactor(final Blackhole blackhole) {
        blackhole.consume(1);
    }

    /// A member of `factors`, with that factor and another.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @Group("factors")
    @Factor(reference = "ping", max = 1.2)
    @Factor(reference = "pong", max = 2.0)
    public void twoFactors(final Blackhole blackhole) {
        blackhole.consume(2);
    }

    /// A member of `conflicting`, with one bound.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @Group("conflicting")
    @AllocationBound(bytesPerOp = 1.0)
    public void first(final Blackhole blackhole) {
        blackhole.consume(1);
    }

    /// A member of `conflicting`, with another.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @Group("conflicting")
    @AllocationBound(bytesPerOp = 3.0)
    public void second(final Blackhole blackhole) {
        blackhole.consume(2);
    }
}
