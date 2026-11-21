/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;

/// Measures building a greeting. JMH's annotation processor writes its classes for this benchmark under
/// `target/generated-sources/annotations`, with no doc comments.
@State(Scope.Benchmark)
public class GreetingBenchmark {

    /// The name to greet.
    private String name = "Ada";

    /// Creates the benchmark's state.
    public GreetingBenchmark() {
        // nothing to set up
    }

    /// Builds one greeting.
    ///
    /// @return the greeting
    @Benchmark
    public String greet() {
        return "Hello, " + name;
    }

    /// Builds one farewell. No test calls it, so the module's own code is below its floor.
    ///
    /// @return the farewell
    @Benchmark
    public String farewell() {
        final String farewell = "Goodbye, " + name;
        return farewell;
    }
}
