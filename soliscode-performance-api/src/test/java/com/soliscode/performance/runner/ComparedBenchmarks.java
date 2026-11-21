/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

/// Benchmarks the comparison's tests run under a configuration: one that fails while its measurement is open, one
/// whose fork exits with status 0 while it is, and one that reports the configuration it runs under.
@State(Scope.Benchmark)
public class ComparedBenchmarks {

    /// Sleeps a little into the measurement, then throws, so that the fork fails while frozen.
    ///
    /// @throws InterruptedException never
    @Benchmark
    public void fails() throws InterruptedException {
        TimeUnit.MILLISECONDS.sleep(100);
        throw new IllegalStateException("fails on purpose");
    }

    /// Sleeps a little into the measurement, then ends its fork's JVM with status 0, without an error.
    ///
    /// @throws InterruptedException never
    @Benchmark
    public void exits() throws InterruptedException {
        TimeUnit.MILLISECONDS.sleep(100);
        Runtime.getRuntime().halt(0);
    }

    /// Ends its first fork's JVM with status 0 in its warmup, and runs in the others: a file in the scratch directory
    /// says whether a fork ran before.
    ///
    /// @throws IOException if the mark cannot be written
    @Benchmark
    public void exitsOnce() throws IOException {
        Path mark = Path.of(System.getProperty("soliscode.performance.scratch"), "ran");
        if (!Files.exists(mark)) {
            Files.createDirectories(mark.getParent());
            Files.createFile(mark);
            Runtime.getRuntime().halt(0);
        }
    }

    /// Runs in its first fork and ends its second fork's JVM with status 0 in its warmup: a file in the scratch
    /// directory says whether a fork ran before.
    ///
    /// @throws IOException if the mark cannot be written
    @Benchmark
    public void exitsLast() throws IOException {
        Path mark = Path.of(System.getProperty("soliscode.performance.scratch"), "ran-last");
        Files.createDirectories(mark.getParent());
        if (Files.exists(mark) && !Files.readString(mark).equals(String.valueOf(ProcessHandle.current().pid()))) {
            Runtime.getRuntime().halt(0);
        }
        Files.writeString(mark, String.valueOf(ProcessHandle.current().pid()));
    }

    /// Writes its fork's pid into the scratch directory, then sleeps 3 s, so that a test sees the fork killed: without
    /// the kill it would live on until the invocation ends.
    ///
    /// @throws IOException if the pid cannot be written
    /// @throws InterruptedException never
    @Benchmark
    public void lingers() throws IOException, InterruptedException {
        Path pid = Path.of(System.getProperty("soliscode.performance.scratch"), "fork.pid");
        Files.createDirectories(pid.getParent());
        Files.writeString(pid, String.valueOf(ProcessHandle.current().pid()));
        // one invocation of 3 s: a fork inside it does not notice a broken link to the runner until it ends
        TimeUnit.SECONDS.sleep(3);
    }

    /// Fails unless the fork runs under the configuration `frozen`, which the runner names in a system property.
    @Setup(Level.Trial)
    public void configured() {
        if (!"frozen".equals(System.getProperty("soliscode.performance.configuration"))
            && !"quiet".equals(System.getProperty("soliscode.performance.configuration"))) {
            throw new IllegalStateException("no configuration named in the fork's system properties");
        }
    }

    /// Consumes a little CPU, after a warmup fork whose results JMH discards.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @Fork(value = 1, warmups = 1)
    public void warmed(final Blackhole blackhole) {
        blackhole.consume(1);
    }

    /// Consumes a little CPU.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    public void noop(final Blackhole blackhole) {
        blackhole.consume(1);
    }
}
