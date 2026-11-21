/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;

/// Measures building a greeting. JMH's annotation processor writes its classes for this benchmark under
/// `target/generated-test-sources/test-annotations`, and the list of benchmarks into `target/test-classes`.
@State(Scope.Benchmark)
public class GreeterBenchmark {

    /// The greeter measured.
    private final Greeter greeter = new Greeter();

    /// Builds one greeting.
    ///
    /// @return the greeting
    @Benchmark
    public String greet() {
        return greeter.greet("Ada");
    }
}
