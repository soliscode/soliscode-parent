/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.openjdk.jmh.infra.BenchmarkParams;
import org.openjdk.jmh.infra.IterationParams;
import org.openjdk.jmh.profile.InternalProfiler;
import org.openjdk.jmh.results.IterationResult;
import org.openjdk.jmh.results.Result;

/// A JMH profiler the runner adds to every benchmark, which runs in each fork: before the fork's first iteration it
/// writes the names of the fork's collectors to `<prefix>-<fork pid>.gc`, so the plugin knows the GC each case's JVM
/// chose, which a fork's options or the JVM's ergonomics decide (design.md, sections 8.1 and 12.4). It reports no
/// result, so JMH's output and the measurement are as they were.
public final class ForkMark implements InternalProfiler {

    private static final AtomicBoolean WRITTEN = new AtomicBoolean();

    private final String prefix;

    /// Creates the mark, as JMH does in each fork, with the prefix of the file it writes.
    ///
    /// @param initLine the file's path but its `-<pid>.gc`
    public ForkMark(final String initLine) {
        this.prefix = initLine;
    }

    @Override
    public void beforeIteration(final BenchmarkParams benchmarkParams, final IterationParams iterationParams) {
        if (WRITTEN.compareAndSet(false, true)) {
            write(Path.of(prefix + "-" + ProcessHandle.current().pid() + ".gc"));
        }
    }

    /// Writes this JVM's collectors' names, a line each.
    static void write(final Path file) {
        List<String> names = ManagementFactory.getGarbageCollectorMXBeans().stream()
            .map(GarbageCollectorMXBean::getName).toList();
        try {
            Files.write(file, names);
        } catch (final IOException e) {
            throw new UncheckedIOException("the fork's collectors cannot be written to " + file, e);
        }
    }

    @Override
    public Collection<? extends Result> afterIteration(final BenchmarkParams benchmarkParams,
                                                       final IterationParams iterationParams,
                                                       final IterationResult result) {
        return List.of();
    }

    @Override
    public String getDescription() {
        return "Writes the collectors of each fork, for soliscode-performance";
    }
}
