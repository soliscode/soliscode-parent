/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Threads;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;

import com.soliscode.performance.AllocationBound;
import com.soliscode.performance.Factor;
import com.soliscode.performance.Tolerance;

/// A benchmark that sets every JMH setting and declares every limit, on the method and the class.
@Tolerance(time = 0.05)
public class AnnotatedBenchmark {

    /// The reference of [#declared(Blackhole)]'s factor.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    public void reference(final Blackhole blackhole) {
        blackhole.consume(1);
    }

    /// Declares its own settings.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @BenchmarkMode({Mode.AverageTime, Mode.SampleTime})
    @Fork(value = 2, jvmArgs = "-Xmx64m", jvmArgsAppend = "-Dannotated=true")
    @Warmup(iterations = 1, time = 20, timeUnit = TimeUnit.MILLISECONDS)
    @Measurement(iterations = 3, time = 30, timeUnit = TimeUnit.MILLISECONDS)
    @Threads(2)
    @OutputTimeUnit(TimeUnit.MICROSECONDS)
    @Factor(reference = "reference", max = 1.5)
    @Factor(reference = "other", max = 2.0)
    @AllocationBound(bytesPerOp = 1.0)
    public void declared(final Blackhole blackhole) {
        blackhole.consume(2);
    }
}
