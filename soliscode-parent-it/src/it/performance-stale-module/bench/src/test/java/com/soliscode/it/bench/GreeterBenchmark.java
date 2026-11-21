/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.bench;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;

import com.soliscode.it.lib.Greeter;

/// Measures lib's greeting.
@State(Scope.Benchmark)
public class GreeterBenchmark {

    private final Greeter greeter = new Greeter();

    /// Greets.
    ///
    /// @return the greeting, which JMH consumes
    @Benchmark
    public String greet() {
        return greeter.greet("bench");
    }
}
