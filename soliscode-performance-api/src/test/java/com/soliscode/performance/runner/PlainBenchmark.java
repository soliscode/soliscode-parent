/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.infra.Blackhole;

/// A benchmark that declares nothing: the runner gives it every default.
public class PlainBenchmark {

    /// Consumes a little CPU.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    public void noop(final Blackhole blackhole) {
        blackhole.consume(1);
    }
}
