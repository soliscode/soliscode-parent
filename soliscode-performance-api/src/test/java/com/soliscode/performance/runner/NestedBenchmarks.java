/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.infra.Blackhole;

/// A benchmark in a static nested class, which JMH names by its canonical name, `NestedBenchmarks.Inner`.
public class NestedBenchmarks {

    /// The nested benchmarks.
    public static class Inner {

        /// Consumes a little CPU.
        ///
        /// @param blackhole JMH's sink
        @Benchmark
        public void run(final Blackhole blackhole) {
            blackhole.consume(1);
        }
    }
}
