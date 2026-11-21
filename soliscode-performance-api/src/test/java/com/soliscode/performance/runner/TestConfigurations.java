/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.soliscode.performance.ComparisonConfiguration;
import com.soliscode.performance.ComparisonContext;

/// The comparison configurations the runner's tests run.
final class TestConfigurations {

    private TestConfigurations() {
    }

    /// Freezes nothing.
    public static class Quiet implements ComparisonConfiguration {

        @Override
        public void start(final ComparisonContext context) throws IOException {
            // nothing to start
        }

        @Override
        public void stop() throws IOException {
            // nothing to stop
        }
    }

    /// Freezes 5 ms into each measurement and resumes at 15 ms, and keys `freeze=on`.
    public static class Frozen extends Quiet {

        @Override
        public Optional<Duration> freezeAt() {
            return Optional.of(Duration.ofMillis(5));
        }

        @Override
        public Optional<Duration> resumeAt() {
            return Optional.of(Duration.ofMillis(15));
        }

        @Override
        public Map<String, String> hostFactors() {
            return Map.of("freeze", "on");
        }
    }

    /// Freezes at once and resumes only after a minute, past any measurement here.
    public static class Long extends Quiet {

        @Override
        public Optional<Duration> freezeAt() {
            return Optional.of(Duration.ZERO);
        }

        @Override
        public Optional<Duration> resumeAt() {
            return Optional.of(Duration.ofMinutes(1));
        }
    }

    /// Freezes 5 s into each measurement, after any here has ended: it never freezes.
    public static class Late extends Quiet {

        @Override
        public Optional<Duration> freezeAt() {
            return Optional.of(Duration.ofSeconds(5));
        }

        @Override
        public Optional<Duration> resumeAt() {
            return Optional.of(Duration.ofSeconds(6));
        }
    }

    /// Its freeze throws an Error, as configuration code might (an assertion, a class that will not load).
    public static class FreezeFails extends Frozen {

        @Override
        public void freeze() {
            throw new AssertionError("cannot freeze");
        }
    }

    /// Its start throws an Error, after which its stop must still be called.
    public static class StartErrs extends Quiet {

        @Override
        public void start(final ComparisonContext context) {
            throw new AssertionError("cannot start");
        }
    }

    /// Cannot start.
    public static class NoStart extends Quiet {

        @Override
        public void start(final ComparisonContext context) throws IOException {
            throw new IOException("cannot start");
        }
    }

    /// Cannot stop.
    public static class NoStop extends Quiet {

        @Override
        public void stop() throws IOException {
            throw new IOException("cannot stop");
        }
    }

    /// Freezes at once, and its resume throws, which leaves what it froze frozen.
    public static class ResumeFails extends Quiet {

        @Override
        public Optional<Duration> freezeAt() {
            return Optional.of(Duration.ZERO);
        }

        @Override
        public Optional<Duration> resumeAt() {
            return Optional.of(Duration.ofMinutes(1));
        }

        @Override
        public void resume() throws IOException {
            throw new IOException("cannot resume");
        }
    }

    /// Freezes at once, and its timed resume, 100 ms into the measurement, throws while the fork still runs.
    public static class TimedResumeFails extends ResumeFails {

        @Override
        public Optional<Duration> resumeAt() {
            return Optional.of(Duration.ofMillis(100));
        }
    }

    /// Freezes at once, and its freeze does not return for 5 s.
    public static class HangingFreeze extends Long {

        @Override
        public void freeze() throws InterruptedException {
            TimeUnit.SECONDS.sleep(5);
        }
    }

    /// Resumes three hundred years in, past what a timer can schedule.
    public static class Forever extends Quiet {

        @Override
        public Optional<Duration> freezeAt() {
            return Optional.of(Duration.ZERO);
        }

        @Override
        public Optional<Duration> resumeAt() {
            return Optional.of(Duration.ofDays(365 * 300L));
        }
    }

    /// Freezes at once, and its freeze throws an InterruptedException; its stop takes 200 ms, and says when it ended.
    public static class InterruptedFreeze extends Long {

        /// Whether a stop ran to its end.
        static final AtomicBoolean STOPPED = new AtomicBoolean();

        @Override
        public void freeze() throws InterruptedException {
            throw new InterruptedException("interrupted while freezing");
        }

        @Override
        public void stop() {
            try {
                TimeUnit.MILLISECONDS.sleep(200);
            } catch (final InterruptedException e) {
                // an interrupted stop did not run to its end, and the test sees so
                Thread.currentThread().interrupt();
                return;
            }
            STOPPED.set(true);
        }
    }

    /// Freezes at once and resumes 50 ms in, but its resume does not return for 5 s.
    public static class HangingResume extends Quiet {

        @Override
        public Optional<Duration> freezeAt() {
            return Optional.of(Duration.ZERO);
        }

        @Override
        public Optional<Duration> resumeAt() {
            return Optional.of(Duration.ofMillis(50));
        }

        @Override
        public void resume() throws IOException {
            try {
                TimeUnit.SECONDS.sleep(5);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /// Freezes after it resumes.
    public static class Backwards extends Quiet {

        @Override
        public Optional<Duration> freezeAt() {
            return Optional.of(Duration.ofMillis(20));
        }

        @Override
        public Optional<Duration> resumeAt() {
            return Optional.of(Duration.ofMillis(10));
        }
    }

    /// Freezes and never resumes.
    public static class NoResume extends Quiet {

        @Override
        public Optional<Duration> freezeAt() {
            return Optional.of(Duration.ofMillis(20));
        }
    }

    /// Keys a factor that holds an `=`.
    public static class BadFactor extends Quiet {

        @Override
        public Map<String, String> hostFactors() {
            return Map.of("mode", "a=b");
        }
    }
}
