/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import com.soliscode.performance.ComparisonConfiguration;
import com.soliscode.performance.ComparisonContext;

/// The comparison configurations the tests run: each appends its calls to `calls.log` in its scratch directory, so
/// that a test sees their order across the launches.
final class CallLog {

    private CallLog() {
    }

    /// Appends a line to the configuration's log, and returns how many starts it holds after.
    static long append(final Path scratch, final String line) throws IOException {
        Path log = scratch.resolve("calls.log");
        Files.writeString(log, line + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
            StandardOpenOption.APPEND);
        return Files.readAllLines(log).stream().filter(entry -> entry.equals("start")).count();
    }

    /// A configuration that freezes nothing.
    public static class Quiet implements ComparisonConfiguration {

        private Path scratch = Path.of(".");

        @Override
        public void start(final ComparisonContext context) throws IOException {
            scratch = context.scratchDirectory();
            append(scratch, "start");
        }

        @Override
        public void stop() throws IOException {
            append(scratch, "stop");
        }
    }

    /// A configuration that freezes 10 ms into each measurement, resumes at 30 ms, and keys `freeze=on`.
    public static class Frozen extends Quiet {

        @Override
        public Optional<Duration> freezeAt() {
            return Optional.of(Duration.ofMillis(10));
        }

        @Override
        public Optional<Duration> resumeAt() {
            return Optional.of(Duration.ofMillis(30));
        }

        @Override
        public void freeze() throws IOException {
            append(scratchOf(this), "freeze");
        }

        @Override
        public void resume() throws IOException {
            append(scratchOf(this), "resume");
        }

        @Override
        public Map<String, String> hostFactors() {
            return Map.of("freeze", "on");
        }
    }

    /// A configuration whose second start throws.
    public static class Flaky extends Quiet {

        @Override
        public void start(final ComparisonContext context) throws IOException {
            super.start(context);
            if (append(context.scratchDirectory(), "checked") == 2) {
                throw new IOException("the second start fails");
            }
        }
    }

    /// A configuration whose freeze comes after its resume, which the plan refuses.
    public static class Backwards extends Quiet {

        @Override
        public Optional<Duration> freezeAt() {
            return Optional.of(Duration.ofMillis(30));
        }

        @Override
        public Optional<Duration> resumeAt() {
            return Optional.of(Duration.ofMillis(10));
        }
    }

    private static Path scratchOf(final Quiet configuration) {
        return configuration.scratch;
    }
}
