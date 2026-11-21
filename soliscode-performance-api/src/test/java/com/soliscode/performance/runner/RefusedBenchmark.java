/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.infra.Blackhole;

/// Benchmarks the runner refuses: too few samples, and no fork.
public class RefusedBenchmark {

    /// One fork of two measurement iterations: two samples.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @Fork(1)
    @Measurement(iterations = 2)
    public void fewSamples(final Blackhole blackhole) {
        blackhole.consume(1);
    }

    /// No fork: it would run in the runner's own JVM.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @Fork(0)
    public void noFork(final Blackhole blackhole) {
        blackhole.consume(1);
    }
}
