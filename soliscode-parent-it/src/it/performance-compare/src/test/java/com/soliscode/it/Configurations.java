/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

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

/// The comparison's configurations: each logs its calls, with the wall clock, into its own scratch directory.
public final class Configurations {

    private Configurations() {
    }

    /// Starts and stops nothing but its log.
    public static class Quiet implements ComparisonConfiguration {

        private Path log = Path.of("calls.log");

        @Override
        public void start(final ComparisonContext context) throws IOException {
            log = context.scratchDirectory().resolve("calls.log");
            append("start");
        }

        @Override
        public void stop() throws IOException {
            append("stop");
        }

        /// Appends a call to the log, and returns how many starts it holds.
        long append(final String call) throws IOException {
            Files.writeString(log, call + " " + System.currentTimeMillis() + "\n", StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            return Files.readAllLines(log).stream().filter(line -> line.startsWith("start ")).count();
        }
    }

    /// Freezes 10 ms into each fork's measurement and resumes at 30 ms, and keys slow=on; work sleeps under it.
    public static class Slow extends Quiet {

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
            append("freeze");
        }

        @Override
        public void resume() throws IOException {
            append("resume");
        }

        @Override
        public Map<String, String> hostFactors() {
            return Map.of("slow", "on");
        }
    }

    /// Its second start fails, after which its stop succeeds.
    public static class Flaky extends Quiet {

        @Override
        public void start(final ComparisonContext context) throws IOException {
            super.start(context);
            if (append("started") == 2) {
                throw new IOException("the second start fails");
            }
        }
    }
}
