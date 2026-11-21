/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.profile.GCProfiler;
import org.openjdk.jmh.results.format.ResultFormatType;
import org.openjdk.jmh.runner.options.ChainedOptionsBuilder;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import org.openjdk.jmh.runner.options.TimeValue;

/// One benchmark method, planned: its effective settings, the settings the runner gives JMH (each one the benchmark
/// does not set itself, or an override), its JVM arguments, and what it declares (design.md, sections 4.1 to 4.4).
///
/// @param name the benchmark's full name, `class.method`
/// @param modes the modes it runs in
/// @param effective its effective settings, every one set
/// @param applied the settings given to JMH, which replace the benchmark's annotations
/// @param jvmArgs the fork's `jvmArgs`: the benchmark's own `@Fork(jvmArgs)`, or none
/// @param jvmArgsAppend the fork's `jvmArgsAppend`: the module's declared options, then the benchmark's own
/// @param declared what the benchmark declares with the API's annotations, for [RunnerFiles#DECLARATIONS]
/// @param points its `@Param` points: the product of each parameter's values, 1 without one
record PlannedBenchmark(String name, List<Mode> modes, JmhSettings effective, JmhSettings applied,
                        List<String> jvmArgs, List<String> jvmArgsAppend, Map<String, Object> declared, int points) {

    /// The time a fork takes beyond its iterations, in design.md's section 8.3's estimate.
    static final double FORK_SECONDS = 1;

    PlannedBenchmark {
        modes = List.copyOf(modes);
        jvmArgs = List.copyOf(jvmArgs);
        jvmArgsAppend = List.copyOf(jvmArgsAppend);
        declared = Map.copyOf(declared);
    }

    boolean profilesAllocation() {
        return declared.containsKey(BenchmarkPlanner.ALLOCATION_BOUND);
    }

    int forks() {
        return effective.forks().orElseThrow();
    }

    /// Returns JMH's options for this benchmark alone, writing its JSON result and its output to the given files.
    ChainedOptionsBuilder options(final Path result, final Path output) {
        return options(result, output, List.of());
    }

    /// Returns JMH's options for this benchmark alone, each fork's JVM given the extra arguments last: a comparison's
    /// system properties (design.md, section 12.6).
    ChainedOptionsBuilder options(final Path result, final Path output, final List<String> extra) {
        List<String> append = new ArrayList<>(jvmArgsAppend);
        append.addAll(extra);
        ChainedOptionsBuilder options = new OptionsBuilder()
            .include("^" + Pattern.quote(name) + "$")
            .shouldFailOnError(true)
            .resultFormat(ResultFormatType.JSON)
            .result(result.toString())
            .output(output.toString())
            .jvmArgs(jvmArgs.toArray(String[]::new))
            .jvmArgsAppend(append.toArray(String[]::new));
        applied.mode().ifPresent(options::mode);
        applied.forks().ifPresent(options::forks);
        applied.warmupIterations().ifPresent(options::warmupIterations);
        applied.measurementIterations().ifPresent(options::measurementIterations);
        applied.warmupTime().ifPresent(options::warmupTime);
        applied.time().ifPresent(options::measurementTime);
        applied.threads().ifPresent(options::threads);
        applied.timeUnit().ifPresent(options::timeUnit);
        // each fork writes its collectors beside the result (design.md, section 12.4); registered first, so that
        // JMH runs it before the gc profiler's snapshot, and its allocations are never in a measured iteration
        options.addProfiler(ForkMark.class, result.toString().replaceFirst("\\.json$", ""));
        if (profilesAllocation()) {
            options.addProfiler(GCProfiler.class);
        }
        return options;
    }

    /// Returns the estimated time of every case, in seconds: per point, `forks x (warmup x warmup time +
    /// measurement x time) + forks x 1 s`, times its modes and its points (design.md, sections 8.3 and 12.4).
    double estimateSeconds() {
        double iterations = effective.warmupIterations().orElseThrow() * seconds(effective.warmupTime().orElseThrow())
            + effective.measurementIterations().orElseThrow() * seconds(effective.time().orElseThrow());
        return (forks() * iterations + forks() * FORK_SECONDS) * modes.size() * points;
    }

    private static double seconds(final TimeValue time) {
        return time.convertTo(TimeUnit.NANOSECONDS) / 1e9;
    }

    /// Returns what [RunnerFiles#DECLARATIONS] holds for this benchmark.
    Map<String, Object> declaration(final String result) {
        Map<String, Object> declaration = new LinkedHashMap<>();
        declaration.put("name", name);
        declaration.put("modes", modes.stream().map(Mode::shortLabel).toList());
        declaration.put("settings", settings(effective));
        declaration.put("overridden", settings(applied));
        declaration.put("jvmArgs", jvmArgs);
        declaration.put("jvmArgsAppend", jvmArgsAppend);
        declaration.putAll(new TreeMap<>(declared));
        declaration.put("result", result);
        return declaration;
    }

    private static Map<String, Object> settings(final JmhSettings settings) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("mode", settings.mode().map(Mode::shortLabel));
        values.put("forks", settings.forks());
        values.put("warmupIterations", settings.warmupIterations());
        values.put("measurementIterations", settings.measurementIterations());
        values.put("warmupTime", settings.warmupTime().map(TimeValue::toString));
        values.put("time", settings.time().map(TimeValue::toString));
        values.put("threads", settings.threads());
        values.put("timeUnit", settings.timeUnit().map(TimeUnit::name));
        return values;
    }
}
