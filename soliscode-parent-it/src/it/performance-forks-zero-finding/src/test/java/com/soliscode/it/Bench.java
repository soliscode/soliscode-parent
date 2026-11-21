/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.infra.Blackhole;

/// A benchmark the gate would measure.
public class Bench {

    /// Spins for a few hundred nanoseconds.
    @Benchmark
    public void get() {
        Blackhole.consumeCPU(100);
    }
}
