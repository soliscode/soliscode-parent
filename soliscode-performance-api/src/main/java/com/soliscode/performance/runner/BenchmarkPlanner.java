/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.io.InputStream;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Group;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.runner.BenchmarkList;
import org.openjdk.jmh.runner.BenchmarkListEntry;
import org.openjdk.jmh.runner.options.TimeValue;

import com.soliscode.performance.AllocationBound;
import com.soliscode.performance.Factor;
import com.soliscode.performance.Tolerance;

/// Plans a module's JMH benchmarks: for each benchmark method, the settings it runs with, from the command line's
/// overrides, else its own annotations, else the module's defaults, else the plugin's; and refuses a plan that would
/// run a case in the runner's own JVM or measure fewer samples than an error needs (design.md, section 4.1).
final class BenchmarkPlanner {

    /// The fewest samples, forks times measurement iterations, whose error means anything.
    static final int MINIMUM_SAMPLES = 5;

    /// The declaration of an [AllocationBound], in [PlannedBenchmark#declared()].
    static final String ALLOCATION_BOUND = "allocationBound";

    private static final String RESOURCE = "META-INF/BenchmarkList";

    /// What a benchmark may declare once only, on one method of a group or on its class; its factors too, compared as
    /// one list, since one `@Factor` and two are different annotation types (`Factor`, `Factors`).
    private static final List<Class<? extends Annotation>> DECLARED = List.of(BenchmarkMode.class,
        AllocationBound.class, Tolerance.class);

    private final JmhSettings defaults;
    private final JmhSettings overrides;
    private final List<String> declaredOptions;
    private final ClassLoader loader;

    BenchmarkPlanner(final JmhSettings moduleDefaults, final JmhSettings commandLine, final List<String> jvmOptions,
                     final ClassLoader classLoader) throws ConfigurationException {
        refuseNoFork(moduleDefaults, "the module's defaults");
        refuseNoFork(commandLine, "the command line's overrides");
        this.defaults = moduleDefaults.over(JmhSettings.PLUGIN);
        this.overrides = commandLine;
        this.declaredOptions = List.copyOf(jvmOptions);
        this.loader = classLoader;
    }

    /// Reads the benchmarks JMH's annotation processor listed in the module's own output directories, and never a
    /// dependency's list, which the class path would find first if the module had none of its own.
    static List<BenchmarkListEntry> listed(final List<Path> moduleOutputs) throws ConfigurationException {
        List<BenchmarkListEntry> entries = new ArrayList<>();
        for (final Path output : moduleOutputs) {
            Path list = output.resolve(RESOURCE);
            if (Files.isRegularFile(list)) {
                try (InputStream stream = Files.newInputStream(list)) {
                    entries.addAll(BenchmarkList.readBenchmarkList(stream));
                } catch (final IOException e) {
                    throw new ConfigurationException("JMH's " + list + " cannot be read: " + e.getMessage());
                }
            }
        }
        return entries;
    }

    /// Plans each benchmark method whose name the filter accepts, in name order.
    List<PlannedBenchmark> plan(final Collection<BenchmarkListEntry> entries, final Predicate<String> include)
        throws ConfigurationException {
        Map<String, List<BenchmarkListEntry>> byName = new TreeMap<>();
        for (final BenchmarkListEntry entry : entries) {
            if (include.test(entry.getUsername())) {
                byName.computeIfAbsent(entry.getUsername(), name -> new ArrayList<>()).add(entry);
            }
        }
        List<PlannedBenchmark> planned = new ArrayList<>();
        for (final List<BenchmarkListEntry> modes : byName.values()) {
            planned.add(plan(modes));
        }
        return planned;
    }

    private PlannedBenchmark plan(final List<BenchmarkListEntry> modes) throws ConfigurationException {
        BenchmarkListEntry entry = modes.getFirst();
        String name = entry.getUsername();
        AnnotatedElement[] sources = annotated(entry);
        Choice<Mode> mode = choose(overrides.mode(), declaredMode(sources), defaults.mode());
        Choice<Integer> forks = choose(overrides.forks(), own(entry.getForks()), defaults.forks());
        Choice<Integer> warmup = choose(overrides.warmupIterations(), own(entry.getWarmupIterations()),
            defaults.warmupIterations());
        Choice<Integer> measurement = choose(overrides.measurementIterations(),
            own(entry.getMeasurementIterations()), defaults.measurementIterations());
        Choice<TimeValue> warmupTime = choose(overrides.warmupTime(), own(entry.getWarmupTime()),
            defaults.warmupTime());
        Choice<TimeValue> time = choose(overrides.time(), own(entry.getMeasurementTime()), defaults.time());
        Choice<Integer> threads = choose(overrides.threads(), own(entry.getThreads()), defaults.threads());
        Choice<TimeUnit> timeUnit = choose(overrides.timeUnit(), own(entry.getTimeUnit()), defaults.timeUnit());
        refuseTooFewSamples(name, forks.value(), measurement.value());
        List<Mode> runModes = mode.applied() ? List.of(mode.value())
            : modes.stream().map(BenchmarkListEntry::getMode).toList();
        JmhSettings effective = new JmhSettings(Optional.of(runModes.getFirst()), Optional.of(forks.value()),
            Optional.of(warmup.value()), Optional.of(measurement.value()), Optional.of(warmupTime.value()),
            Optional.of(time.value()), Optional.of(groupThreads(entry, threads.value())),
            Optional.of(timeUnit.value()));
        JmhSettings applied = new JmhSettings(mode.ifApplied(), forks.ifApplied(), warmup.ifApplied(),
            measurement.ifApplied(), warmupTime.ifApplied(), time.ifApplied(), threads.ifApplied(),
            timeUnit.ifApplied());
        List<String> append = new ArrayList<>(declaredOptions);
        append.addAll(own(entry.getJvmArgsAppend()).orElse(List.of()));
        return new PlannedBenchmark(name, runModes, effective, applied,
            List.copyOf(own(entry.getJvmArgs()).orElse(List.of())), append, declared(sources), points(entry));
    }

    private void refuseTooFewSamples(final String name, final int forks, final int measurement)
        throws ConfigurationException {
        if (forks < 1) {
            throw new ConfigurationException("the benchmark " + name + " runs with forks " + forks
                + ", which would run it in the runner's own JVM: every case needs at least one fork");
        }
        boolean overridden = overrides.forks().isPresent() || overrides.measurementIterations().isPresent();
        if (!overridden && forks * measurement < MINIMUM_SAMPLES) {
            throw new ConfigurationException("the benchmark " + name + " measures " + forks + " forks x "
                + measurement + " measurement iterations = " + forks * measurement + " samples, fewer than the "
                + MINIMUM_SAMPLES + " its error needs: raise its forks or measurement iterations");
        }
    }

    private static void refuseNoFork(final JmhSettings settings, final String source) throws ConfigurationException {
        if (settings.forks().filter(forks -> forks < 1).isPresent()) {
            throw new ConfigurationException(source + " set forks 0, which would run every case in the runner's own "
                + "JVM: every case needs at least one fork");
        }
    }

    /// The benchmark's methods, then its class: an annotation on a method wins. A benchmark is one method, or, for a
    /// JMH `@Group`, which JMH lists by the group's name, each method of the group; members that declare a setting
    /// or a limit differently are refused, since the group has one of each.
    private AnnotatedElement[] annotated(final BenchmarkListEntry entry) throws ConfigurationException {
        String name = entry.getUsername();
        String benchmarkName = name.substring(name.lastIndexOf('.') + 1);
        Class<?> type;
        try {
            type = load(entry.getUserClassQName());
        } catch (final ClassNotFoundException | LinkageError e) {
            throw new ConfigurationException("the benchmark " + name + " is listed by JMH, but its class "
                + entry.getUserClassQName() + " cannot be loaded: " + e);
        }
        List<Method> members = Stream.concat(Arrays.stream(type.getMethods()), Arrays.stream(type.getDeclaredMethods()))
            .distinct()
            .filter(candidate -> candidate.isAnnotationPresent(Benchmark.class))
            .filter(candidate -> benchmarkName.equals(groupOf(candidate)))
            .sorted(Comparator.comparing(Method::getName))
            .toList();
        refuseConflicts(name, members);
        List<AnnotatedElement> sources = new ArrayList<>(members);
        sources.add(type);
        return sources.toArray(AnnotatedElement[]::new);
    }

    /// The benchmark's `@Param` points: the product of each parameter's values.
    private static int points(final BenchmarkListEntry entry) {
        return own(entry.getParams()).map(params -> params.values().stream().mapToInt(values -> values.length)
            .reduce(1, Math::multiplyExact)).orElse(1);
    }

    /// The threads JMH measures with: for a group, the count rounded up to whole groups, each of its members'
    /// `@GroupThreads` (1 by default) together; otherwise, and for JMH's `Threads.MAX` (-1), the count itself.
    private static int groupThreads(final BenchmarkListEntry entry, final int threads) {
        int group = Arrays.stream(entry.getThreadGroups()).sum();
        return group > 1 && threads > 0 ? (threads + group - 1) / group * group : threads;
    }

    /// The name JMH lists a benchmark method under: its `@Group`'s, else its own.
    private static String groupOf(final Method method) {
        Group group = method.getAnnotation(Group.class);
        return group == null ? method.getName() : group.value();
    }

    private static void refuseConflicts(final String name, final List<Method> members) throws ConfigurationException {
        for (final Class<? extends Annotation> declared : DECLARED) {
            if (members.stream().map(member -> member.getAnnotation(declared)).filter(Objects::nonNull).distinct()
                .count() > 1) {
                throw conflict(name, declared.getSimpleName());
            }
        }
        if (members.stream().map(member -> List.of(member.getAnnotationsByType(Factor.class)))
            .filter(factors -> !factors.isEmpty()).distinct().count() > 1) {
            throw conflict(name, Factor.class.getSimpleName());
        }
    }

    private static ConfigurationException conflict(final String name, final String annotation) {
        return new ConfigurationException("the benchmark group " + name + " declares @" + annotation
            + " differently on its methods: declare it once, on one method or on the class");
    }

    /// Loads a class by JMH's name for it, its canonical name: a nested class is `Outer.Inner` there and
    /// `Outer$Inner` to the class loader, so each `.` from the right is tried as `$` in turn.
    private Class<?> load(final String canonicalName) throws ClassNotFoundException {
        String name = canonicalName;
        while (true) {
            try {
                return Class.forName(name, false, loader);
            } catch (final ClassNotFoundException e) {
                int dot = name.lastIndexOf('.');
                if (dot < 0) {
                    throw new ClassNotFoundException(canonicalName, e);
                }
                name = name.substring(0, dot) + '$' + name.substring(dot + 1);
            }
        }
    }

    /// A mark that the benchmark declares its own modes, which JMH applies: the entries then hold them, one each.
    private static Optional<Mode> declaredMode(final AnnotatedElement[] sources) {
        return Arrays.stream(sources).anyMatch(source -> source.isAnnotationPresent(BenchmarkMode.class))
            ? Optional.of(Mode.All) : Optional.empty();
    }

    private static Map<String, Object> declared(final AnnotatedElement[] sources) {
        Map<String, Object> declared = new LinkedHashMap<>();
        List<Map<String, Object>> factors = Arrays.stream(sources)
            .map(source -> source.getAnnotationsByType(Factor.class))
            .filter(found -> found.length > 0)
            .findFirst()
            .map(found -> Arrays.stream(found).map(BenchmarkPlanner::factor).toList())
            .orElse(List.of());
        declared.put("factors", factors);
        first(sources, AllocationBound.class)
            .ifPresent(bound -> declared.put(ALLOCATION_BOUND, bound.bytesPerOp()));
        first(sources, Tolerance.class).ifPresent(tolerance -> declared.put("tolerance", tolerance(tolerance)));
        return declared;
    }

    private static Map<String, Object> factor(final Factor factor) {
        Map<String, Object> declared = new LinkedHashMap<>();
        declared.put("reference", factor.reference());
        declared.put("max", factor.max());
        return declared;
    }

    private static Map<String, Object> tolerance(final Tolerance tolerance) {
        Map<String, Object> declared = new LinkedHashMap<>();
        declared.put("time", tolerance.time());
        declared.put("allocation", tolerance.allocation());
        declared.put("loss", tolerance.loss());
        return declared;
    }

    private static <A extends Annotation> Optional<A> first(final AnnotatedElement[] sources,
                                                                               final Class<A> type) {
        return Arrays.stream(sources).map(source -> source.getAnnotation(type)).filter(found -> found != null)
            .findFirst();
    }

    private static <T> Optional<T> own(final org.openjdk.jmh.util.Optional<T> value) {
        return value.hasValue() ? Optional.of(value.get()) : Optional.empty();
    }

    /// The override, else the benchmark's own (which JMH applies itself, so the runner does not), else the default.
    private static <T> Choice<T> choose(final Optional<T> override, final Optional<T> own, final Optional<T> fallback) {
        if (override.isPresent()) {
            return new Choice<>(override.get(), true);
        }
        if (own.isPresent()) {
            return new Choice<>(own.get(), false);
        }
        return new Choice<>(fallback.orElseThrow(), true);
    }

    /// A setting's effective value, and whether the runner gives it to JMH.
    private record Choice<T>(T value, boolean applied) {

        Optional<T> ifApplied() {
            return applied ? Optional.of(value) : Optional.empty();
        }
    }
}
