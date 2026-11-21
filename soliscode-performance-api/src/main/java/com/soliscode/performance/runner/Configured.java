/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

import com.soliscode.performance.ComparisonConfiguration;
import com.soliscode.performance.ComparisonContext;

/// A configuration of an A/B comparison as the runner runs it: loaded and checked in the plan mode, and in the
/// measure mode started before the cases, frozen and resumed at its times into each measurement, and stopped after,
/// each call recorded in [RunnerFiles#CALLS] (design.md, section 12.6).
final class Configured implements Measurements {

    /// What a comparison's ids are: a path segment, a part of the comparison's id and a request's key.
    static final Pattern ID = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");

    /// How long a freeze or resume that is under way when its measurement ends may take before the launch is aborted.
    static final Duration CALL_TIMEOUT = Duration.ofSeconds(60);

    private final String id;
    private final String className;
    private final ComparisonConfiguration configuration;
    private final Optional<Duration> freezeAt;
    private final Optional<Duration> resumeAt;
    private final Map<String, String> hostFactors;
    private final List<Map<String, Object>> calls = Collections.synchronizedList(new ArrayList<>());
    private final long started = System.nanoTime();
    private final IntConsumer halt;
    private final Duration callTimeout;
    private final Object aborting = new Object();
    private final ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "soliscode-performance-watchdog");
        thread.setDaemon(true);
        return thread;
    });
    private boolean aborted;
    private int measurements;
    private Optional<Path> callsFile = Optional.empty();

    private Configured(final String configurationId, final String configurationClass,
                       final ComparisonConfiguration instance, final IntConsumer exit, final Duration timeout)
        throws ConfigurationException {
        this.halt = exit;
        this.callTimeout = timeout;
        this.id = configurationId;
        this.className = configurationClass;
        this.configuration = instance;
        this.freezeAt = instance.freezeAt();
        this.resumeAt = instance.resumeAt();
        this.hostFactors = factors(configurationId, configurationClass, instance.hostFactors());
        if (freezeAt.isPresent() != resumeAt.isPresent()) {
            throw new ConfigurationException("the comparison configuration " + id + " (" + className + ") gives "
                + (freezeAt.isPresent() ? "freezeAt" : "resumeAt") + " without "
                + (freezeAt.isPresent() ? "resumeAt" : "freezeAt") + ": a freeze is always resumed");
        }
        if (freezeAt.isPresent()
            && (freezeAt.get().isNegative() || resumeAt.orElseThrow().compareTo(freezeAt.get()) <= 0
                || !schedulable(resumeAt.orElseThrow()))) {
            throw new ConfigurationException("the comparison configuration " + id + " (" + className + ") freezes at "
                + freezeAt.get() + " and resumes at " + resumeAt.orElseThrow() + ": freezeAt is at least 0, "
                + "resumeAt after it, and both within a day");
        }
    }

    /// Whether a time can be scheduled: within a day, far past any measurement, and so in nanoseconds.
    private static boolean schedulable(final Duration time) {
        return time.compareTo(Duration.ofDays(1)) <= 0;
    }

    /// The configuration's host factors, refusing a name or value that is null or blank, or holds `=` or a line break,
    /// which the key's canonical form, `name=value` lines, could not hold.
    private static Map<String, String> factors(final String id, final String className,
                                               final Map<String, String> declared) throws ConfigurationException {
        Map<String, String> factors = new TreeMap<>();
        for (final Map.Entry<String, String> entry : declared.entrySet()) {
            if (!factorText(entry.getKey()) || !factorText(entry.getValue())) {
                throw new ConfigurationException("the comparison configuration " + id + " (" + className + ") gives "
                    + "the host factor " + entry.getKey() + "=" + entry.getValue() + ": a factor's name and value are "
                    + "not blank and hold no = or line break");
            }
            factors.put(entry.getKey(), entry.getValue());
        }
        return factors;
    }

    private static boolean factorText(final String text) {
        return text != null && !text.isBlank() && text.chars().noneMatch(c -> c == '=' || c == '\n' || c == '\r');
    }

    /// Loads and checks a configuration.
    static Configured load(final ClassLoader loader, final String id, final String className)
        throws ConfigurationException {
        return load(loader, id, className, status -> Runtime.getRuntime().halt(status), CALL_TIMEOUT);
    }

    /// Loads and checks a configuration whose abort ends with the given exit, and whose freeze and resume may take
    /// the given time past their measurement's end: the tests', which must not halt their own JVM.
    static Configured load(final ClassLoader loader, final String id, final String className, final IntConsumer exit,
                           final Duration timeout) throws ConfigurationException {
        ComparisonConfiguration instance;
        try {
            instance = Class.forName(className, true, loader).asSubclass(ComparisonConfiguration.class)
                .getConstructor().newInstance();
        } catch (final ReflectiveOperationException | ClassCastException | LinkageError e) {
            throw new ConfigurationException("the comparison configuration " + id + " names " + className + ", which "
                + "is not a class of the module's test class path implementing " + ComparisonConfiguration.class
                .getName() + " with a public no-argument constructor: " + e);
        } catch (final RuntimeException e) {
            throw new ConfigurationException("the comparison configuration " + id + " (" + className + ") failed in "
                + "its constructor: " + e);
        }
        if (!ID.matcher(id).matches()) {
            throw new ConfigurationException("the comparison configuration's id " + id + " does not match " + ID);
        }
        try {
            return new Configured(id, className, instance, exit, timeout);
        } catch (final RuntimeException e) {
            throw new ConfigurationException("the comparison configuration " + id + " (" + className + ") failed to "
                + "give its times or host factors: " + e);
        }
    }

    /// Loads and checks every configuration of a request, for the plan, and returns each one's declaration.
    static List<Map<String, Object>> declarations(final ClassLoader loader, final Map<String, String> configurations)
        throws ConfigurationException {
        List<Map<String, Object>> declarations = new ArrayList<>();
        for (final Map.Entry<String, String> entry : new TreeMap<>(configurations).entrySet()) {
            declarations.add(load(loader, entry.getKey(), entry.getValue()).declaration());
        }
        return declarations;
    }

    /// The configuration a measure launch runs: the one its request names, or none for a gate run.
    static Optional<Configured> single(final ClassLoader loader, final Map<String, String> configurations)
        throws ConfigurationException {
        if (configurations.size() > 1) {
            throw new ConfigurationException("a launch runs under one comparison configuration, and the request names "
                + configurations.keySet());
        }
        for (final Map.Entry<String, String> entry : configurations.entrySet()) {
            return Optional.of(load(loader, entry.getKey(), entry.getValue()));
        }
        return Optional.empty();
    }

    /// The system properties every JMH fork and scenario JVM of the launch gets, so that a case can find what its
    /// configuration started (design.md, section 12.6).
    List<String> systemProperties(final Path scratch) {
        return List.of("-Dsoliscode.performance.configuration=" + id, "-Dsoliscode.performance.scratch=" + scratch);
    }

    /// The calls made so far, each entry as `calls.json` holds it: each copied under its own lock, since another
    /// thread (a stop that outlived the abort's deadline) may still add its outcome while they are written.
    List<Map<String, Object>> calls() {
        List<Map<String, Object>> copies = new ArrayList<>();
        synchronized (calls) {
            for (final Map<String, Object> entry : calls) {
                synchronized (entry) {
                    copies.add(new LinkedHashMap<>(entry));
                }
            }
        }
        return copies;
    }

    /// What the plan says of the configuration: its id, class, host factors and times.
    Map<String, Object> declaration() {
        Map<String, Object> declaration = new LinkedHashMap<>();
        declaration.put("id", id);
        declaration.put("class", className);
        declaration.put("hostFactors", hostFactors);
        declaration.put("freezeAtMillis", freezeAt.map(Duration::toMillis));
        declaration.put("resumeAtMillis", resumeAt.map(Duration::toMillis));
        return declaration;
    }

    /// Starts the configuration, runs the cases under it, and stops it whatever happened, a failed start included, then
    /// writes the calls into the file; a call that throws, or a case that fails, fails the launch after the
    /// configuration is stopped. Each call's entry holds its own outcome, so the plugin sees a stop that failed
    /// after a case did, which ends the comparison.
    void around(final Path scratch, final Path file, final Measurement cases) throws MeasurementException, IOException {
        Optional<String> error = Optional.empty();
        MeasurementException failure = null;
        synchronized (this) {
            callsFile = Optional.of(file);
        }
        try {
            Files.createDirectories(scratch);
            call("start", () -> configuration.start(new ComparisonContext(id, scratch)), "did not start");
            cases.run();
        } catch (final MeasurementException e) {
            failure = e;
        } catch (final RuntimeException | Error e) {
            // whatever a case or the runner throws, the configuration is still stopped (design.md, section 12.6)
            failure = new MeasurementException("the runner failed: " + e, e);
        }
        try {
            call("stop", configuration::stop, "did not stop");
        } catch (final MeasurementException e) {
            failure = failure == null ? e : failure;
        }
        if (failure != null) {
            error = Optional.of(String.valueOf(failure.getMessage()));
        }
        writeCalls(file, error);
        if (failure != null) {
            throw failure;
        }
    }

    private void writeCalls(final Path file, final Optional<String> error) throws IOException {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("format", 1);
        json.put("configuration", declaration());
        json.put("calls", calls());
        json.put("error", error);
        Files.writeString(file, Json.write(json));
    }

    /// A freeze or resume that has not returned within the timeout of its own start: its entry holds the error, so
    /// that the plugin ends the comparison, and the launch is aborted without waiting on it.
    private void hung(final Map<String, Object> entry, final String name, final int measurement) {
        MeasurementException hung = new MeasurementException("the comparison configuration " + id + "'s " + name
            + " in measurement " + measurement + " did not return within " + callTimeout.toSeconds() + " s");
        entry.put("error", hung.getMessage());
        abort(hung);
    }

    /// Aborts the launch at once, from whichever thread a `freeze()` or `resume()` failed on: what it acted on may be
    /// changed in part, or frozen, so no later fork or measurement may start beside it. Stops the configuration,
    /// writes the calls and the error, kills the runner's descendants, and halts its JVM with
    /// [RunnerFiles#EXIT_FAILURE] before control goes back to JMH (design.md, 12.6).
    private void abort(final MeasurementException failure) {
        // one owner: a second abort (the measurement's end, when the timer's abort outlasts the timeout) waits here
        // until the first halts the JVM, so that it never returns control to JMH
        synchronized (aborting) {
            if (aborted) {
                return;
            }
            aborted = true;
            abortOnce(failure);
        }
    }

    private void abortOnce(final MeasurementException failure) {
        // stop, within the same deadline: a hung freeze or resume may hold what stop needs, and the failure is
        // recorded, the descendants killed and the JVM halted whether stop returns or not
        Thread stopping = new Thread(() -> {
            try {
                call("stop", configuration::stop, "did not stop");
            } catch (final MeasurementException e) {
                // its outcome is in its entry; the freeze's or resume's failure is the launch's
            }
        }, "soliscode-performance-abort-stop");
        stopping.setDaemon(true);
        stopping.start();
        // the whole window, though this thread was interrupted (a freeze or resume that threw an InterruptedException
        // set the flag again): an interrupt must not cut stop's cleanup short, and the JVM halts after it anyway
        Thread.interrupted();
        long deadline = System.nanoTime() + callTimeout.toNanos();
        while (stopping.isAlive() && System.nanoTime() < deadline) {
            try {
                stopping.join(Math.max(1, TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())));
            } catch (final InterruptedException e) {
                // interrupted again: the window still holds
            }
        }
        if (stopping.isAlive()) {
            record("stop", 0).put("error", "the comparison configuration " + id + "'s stop did not return within "
                + callTimeout.toSeconds() + " s of the abort");
        }
        Optional<Path> file;
        synchronized (this) {
            file = callsFile;
        }
        String message = String.valueOf(failure.getMessage()) + "; the launch was aborted, since a freeze or "
            + "resume failed, so what it acts on may be left frozen";
        try {
            if (file.isPresent()) {
                writeCalls(file.get(), Optional.of(message));
                Files.writeString(file.get().resolveSibling(RunnerFiles.ERROR), message + "\n");
            }
        } catch (final IOException e) {
            // the exit code alone says the launch failed
        } finally {
            // whatever writing the report threw: a running fork or scenario JVM would otherwise outlive the runner,
            // and the runner must never return control to JMH
            ProcessHandle.current().descendants().forEach(ProcessHandle::destroyForcibly);
            halt.accept(RunnerFiles.EXIT_FAILURE);
        }
    }

    /// Opens one measurement under the freeze schedule: `freeze()` at `freezeAt` after now and `resume()` at
    /// `resumeAt`, neither if it ends before `freezeAt`, and `resume()` as it ends if it ends frozen.
    @Override
    public Open open() {
        int number;
        synchronized (this) {
            number = ++measurements;
        }
        if (freezeAt.isEmpty()) {
            return Open.NONE;
        }
        Schedule schedule = new Schedule(number);
        ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "soliscode-performance-freeze");
            thread.setDaemon(true);
            return thread;
        });
        ScheduledFuture<?> freeze = timer.schedule(schedule::freeze, freezeAt.get().toNanos(), TimeUnit.NANOSECONDS);
        ScheduledFuture<?> resume = timer.schedule(schedule::resume, resumeAt.orElseThrow().toNanos(),
            TimeUnit.NANOSECONDS);
        return () -> {
            freeze.cancel(false);
            resume.cancel(false);
            // the last resume runs on the timer too, after any call under way, so that a call that hangs is bounded
            timer.execute(schedule::end);
            timer.shutdown();
            if (!awaitTimer(timer)) {
                // a freeze or resume that does not return is never waited on: the launch is aborted without it
                MeasurementException hung = new MeasurementException("the comparison configuration " + id + "'s "
                    + "freeze or resume in measurement " + number + " did not return within "
                    + callTimeout.toSeconds() + " s of the measurement's end");
                // in the hung call's own entry, so that the plugin ends the comparison as for a failed one
                // (or, where the call returned just as the wait gave up, in an entry of its own)
                schedule.underWay().orElseGet(() -> record("resume", number)).put("error", hung.getMessage());
                abort(hung);
                throw hung;
            }
            schedule.failure();
        };
    }

    /// Waits for the timer's calls, and returns whether they ended within the timeout.
    private boolean awaitTimer(final ScheduledExecutorService timer) {
        try {
            return timer.awaitTermination(callTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private void call(final String name, final Call call, final String failed) throws MeasurementException {
        Map<String, Object> entry = record(name, 0);
        try {
            call.run();
        } catch (final Exception | Error e) {
            // an Error from the configuration's code too, so that it is recorded and nothing is left frozen
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            MeasurementException failure = new MeasurementException("the comparison configuration " + id + " "
                + failed + ": " + e, e);
            entry.put("error", failure.getMessage());
            throw failure;
        }
    }

    /// Records a call as it is made; its outcome, an error, is added to the returned entry if it throws.
    private Map<String, Object> record(final String name, final int measurement) {
        Map<String, Object> call = Collections.synchronizedMap(new LinkedHashMap<>());
        call.put("call", name);
        call.put("atMillis", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        if (measurement > 0) {
            call.put("measurement", measurement);
        }
        calls.add(call);
        return call;
    }

    /// A configuration's call, which may throw what it likes.
    @FunctionalInterface
    private interface Call {
        void run() throws Exception;
    }

    /// One measurement's freeze and resume, from the timer's thread and at its end.
    private final class Schedule {

        private final int measurement;
        private boolean frozen;
        private boolean ended;
        private Optional<MeasurementException> failure = Optional.empty();
        private volatile Optional<Map<String, Object>> underWay = Optional.empty();

        Schedule(final int number) {
            this.measurement = number;
        }

        synchronized void freeze() {
            if (!ended && failure.isEmpty()) {
                act("freeze", configuration::freeze);
                frozen = failure.isEmpty();
            }
        }

        synchronized void resume() {
            if (frozen && failure.isEmpty()) {
                act("resume", configuration::resume);
                frozen = false;
            }
        }

        synchronized void end() {
            resume();
            ended = true;
        }

        synchronized void failure() throws MeasurementException {
            if (failure.isPresent()) {
                throw failure.get();
            }
        }

        /// The entry of the freeze or resume under way, read without the lock the call holds.
        Optional<Map<String, Object>> underWay() {
            return underWay;
        }

        private void act(final String name, final Call call) {
            Map<String, Object> entry = record(name, measurement);
            underWay = Optional.of(entry);
            // bounded from its own start, whatever the measurement does meanwhile: a scenario may wait on the very
            // service a hung resume left frozen, so the measurement's end alone would never come (design.md, 12.6)
            ScheduledFuture<?> guard = watchdog.schedule(() -> hung(entry, name, measurement),
                callTimeout.toNanos(), TimeUnit.NANOSECONDS);
            try {
                call.run();
                guard.cancel(false);
                underWay = Optional.empty();
            } catch (final Exception | Error e) {
                // disarmed first: the call returned, with its own error, which a slow abort must not see overwritten
                guard.cancel(false);
                // an Error too: a freeze or resume that fails must abort, whatever it threw
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                MeasurementException error = new MeasurementException("the comparison configuration " + id
                    + " failed to " + name + " in measurement " + measurement + ": " + e, e);
                entry.put("error", error.getMessage());
                failure = Optional.of(error);
                // a freeze or a resume that failed may have changed what it acts on in part: no later fork or
                // measurement may start beside it (design.md, section 12.6)
                abort(error);
            }
        }
    }
}
