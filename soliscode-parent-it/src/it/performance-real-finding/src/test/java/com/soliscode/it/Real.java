/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.infra.Blackhole;

import com.soliscode.performance.AllocationBound;
import com.soliscode.performance.Factor;
import com.soliscode.performance.Tolerance;

/// Real cases the gate measures on any machine: spin takes microseconds, sleep a millisecond, noop nothing.
@Tolerance(time = 0.25)
public class Real {

    /// Spins.
    @Benchmark
    @Factor(reference = "noop", max = 1000000.0)
    public void spin() {
        Blackhole.consumeCPU(1000);
    }

    /// Sleeps for a millisecond.
    ///
    /// @throws InterruptedException never
    @Benchmark
    @Factor(reference = "spin", max = 1.0)
    public void sleep() throws InterruptedException {
        TimeUnit.MILLISECONDS.sleep(1);
    }

    /// Does nothing, and allocates nothing.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @AllocationBound(bytesPerOp = 0.5)
    public void noop(final Blackhole blackhole) {
        blackhole.consume(1);
    }

    /// Allocates a kibibyte.
    ///
    /// @return the bytes
    @Benchmark
    @AllocationBound(bytesPerOp = 1.0)
    public byte[] allocate() {
        return new byte[1024];
    }
}
