/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.util.Collection;
import java.util.Optional;

import org.openjdk.jmh.infra.BenchmarkParams;
import org.openjdk.jmh.infra.IterationParams;
import org.openjdk.jmh.results.BenchmarkResult;
import org.openjdk.jmh.results.IterationResult;
import org.openjdk.jmh.results.RunResult;
import org.openjdk.jmh.runner.IterationType;
import org.openjdk.jmh.runner.format.OutputFormat;

/// JMH's output, which also opens a measurement at each fork's first measurement iteration, as the fork reports it
/// to the runner over JMH's link, and ends it at the result of its last one (or, for a fork that dies first, at the
/// next fork's first iteration or the benchmark's end), so that a comparison's freeze falls into every fork's
/// measured iterations and never into its warmup or its JVM's start or end (design.md, section 12.6).
final class MeasuredFormat implements OutputFormat {

    /// The header JMH's host prints before each measured fork's JVM starts.
    static final String FORK = "# Fork:";

    /// The header JMH's host prints before each warmup fork's JVM starts.
    static final String WARMUP_FORK = "# Warmup Fork:";

    private final OutputFormat out;
    private final Measurements measurements;
    private Optional<Measurements.Open> open = Optional.empty();
    private Optional<MeasurementException> failure = Optional.empty();
    private Optional<String> unfinishedFork = Optional.empty();

    MeasuredFormat(final OutputFormat jmh, final Measurements around) {
        this.out = jmh;
        this.measurements = around;
    }

    @Override
    public synchronized void iteration(final BenchmarkParams benchmark, final IterationParams params,
                                       final int iteration) {
        if (iteration == 1) {
            end();
            if (params.getType() == IterationType.MEASUREMENT) {
                open = Optional.of(measurements.open());
            }
        }
        out.iteration(benchmark, params, iteration);
    }

    @Override
    public synchronized void iterationResult(final BenchmarkParams benchmark, final IterationParams params,
                                             final int iteration, final IterationResult result) {
        if (params.getType() == IterationType.MEASUREMENT && iteration == params.getCount()) {
            // the fork's last measured iteration: its measurement ends before the fork's JVM does
            end();
            unfinishedFork = Optional.empty();
        }
        out.iterationResult(benchmark, params, iteration, result);
    }

    @Override
    public void startBenchmark(final BenchmarkParams benchmark) {
        out.startBenchmark(benchmark);
    }

    @Override
    public synchronized void endBenchmark(final BenchmarkResult result) {
        end();
        out.endBenchmark(result);
    }

    @Override
    public void startRun() {
        out.startRun();
    }

    @Override
    public void endRun(final Collection<RunResult> result) {
        out.endRun(result);
    }

    @Override
    public void print(final String text) {
        out.print(text);
    }

    /// JMH 1.37 prints each fork's header here, in the runner's JVM, before it starts the fork's JVM: a fork announced
    /// before that has not reached its last measured result ended without an error (a `System.exit(0)` in the
    /// benchmark, in its warmup or its measurement), so its measurement, if open, is ended, resumed if frozen, before
    /// the next fork starts, and the launch fails.
    @Override
    public synchronized void println(final String text) {
        if (text.startsWith(FORK) || text.startsWith(WARMUP_FORK)) {
            unfinished();
            unfinishedFork = Optional.of(text.strip());
        }
        out.println(text);
    }

    @Override
    public void flush() {
        out.flush();
    }

    @Override
    public void close() {
        out.close();
    }

    @Override
    public void verbosePrintln(final String text) {
        out.verbosePrintln(text);
    }

    @Override
    public void write(final int b) {
        out.write(b);
    }

    @Override
    public void write(final byte[] b) throws IOException {
        out.write(b);
    }

    /// Ends the open measurement, if one is, as `Runner.run` returns or throws, keeping any error for [#finish()].
    synchronized void endOpen() {
        end();
    }

    /// Ends the open measurement, if one is, as `Runner.run` returns, and fails with the first error of what ran
    /// around a measurement.
    synchronized void finish() throws MeasurementException {
        end();
        unfinished();
        if (failure.isPresent()) {
            throw failure.get();
        }
    }

    /// Fails the launch if the last fork announced has not reached its last measured result.
    private void unfinished() {
        if (unfinishedFork.isPresent()) {
            end();
            String fork = unfinishedFork.get();
            failure = failure.or(() -> Optional.of(new MeasurementException("a fork ended before its last measured "
                + "iteration, without an error: " + fork)));
            unfinishedFork = Optional.empty();
        }
    }

    private void end() {
        if (open.isPresent()) {
            try {
                open.get().end();
            } catch (final MeasurementException e) {
                failure = failure.or(() -> Optional.of(e));
            }
            open = Optional.empty();
        }
    }
}
