/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.infra.Blackhole;

import com.soliscode.performance.AllocationBound;
import com.soliscode.performance.Factor;

/// Two benchmarks the gate measures: one that spins, and one that does nothing, with an allocation bound.
public class ProbeBenchmark {

    /// Spins for a few hundred nanoseconds.
    @Benchmark
    @Factor(reference = "noop", max = 1000.0)
    public void spin() {
        Blackhole.consumeCPU(100);
    }

    /// Does nothing, and allocates nothing.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @AllocationBound(bytesPerOp = 0.5)
    public void noop(final Blackhole blackhole) {
        blackhole.consume(1);
    }
}
