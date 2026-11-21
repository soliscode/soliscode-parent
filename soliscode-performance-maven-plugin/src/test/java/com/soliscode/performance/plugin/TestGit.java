/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/// Git for the tests' temporary repositories, apart from the user's configuration.
final class TestGit {

    private TestGit() {
    }

    static void init(final Path directory) throws IOException, InterruptedException {
        run(directory, "init", "-q");
    }

    /// Commits every change.
    static void commit(final Path directory) throws IOException, InterruptedException {
        run(directory, "add", "-A");
        run(directory, "commit", "-q", "--allow-empty", "-m", "c");
    }

    /// Runs git, and returns its output; fails if git does.
    static String run(final Path directory, final String... arguments) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("git", "-C", directory.toString(), "-c", "user.name=t", "-c",
            "user.email=t@t", "-c", "commit.gpgsign=false", "-c", "core.hooksPath=/dev/null"));
        command.addAll(List.of(arguments));
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        Git.isolate(builder.environment());
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new IllegalStateException("git " + List.of(arguments) + " failed: " + output);
        }
        return output;
    }
}
