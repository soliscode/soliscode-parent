/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

import com.soliscode.performance.AllocationBound;

/// The benchmark the plugin's tests run through the real runner: a parameter, and an allocation bound, so that the
/// gc profiler's metric is read.
@State(Scope.Benchmark)
public class SpinBenchmark {

    /// The work per operation.
    @Param("10")
    private int tokens;

    /// Spins a little.
    @Benchmark
    @AllocationBound(bytesPerOp = 1.0)
    public void spin() {
        Blackhole.consumeCPU(tokens);
    }
}
