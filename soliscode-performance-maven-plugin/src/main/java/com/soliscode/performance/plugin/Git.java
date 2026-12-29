/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/// Git, as the gate runs it: in a directory, its output as it is, or empty where git failed or is not there.
final class Git {

    private Git() {
    }

    /// Runs git in the directory, and returns its output, or empty if it failed.
    static Optional<String> run(final Path directory, final String... arguments) {
        return run(directory, Map.of(), arguments);
    }

    /// Runs git in the directory with the environment added, and returns its output, or empty if it failed.
    @SuppressFBWarnings(value = "COMMAND_INJECTION",
        justification = "Runs git with a list of arguments, no shell")
    static Optional<String> run(final Path directory, final Map<String, String> environment,
                                final String... arguments) {
        List<String> command = new ArrayList<>(List.of("git", "-C", directory.toString()));
        command.addAll(List.of(arguments));
        ProcessBuilder builder = new ProcessBuilder(command);
        isolate(builder.environment());
        builder.environment().putAll(environment);
        builder.redirectError(ProcessBuilder.Redirect.DISCARD);
        try {
            Process process = builder.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return process.waitFor() == 0 ? Optional.of(output) : Optional.empty();
        } catch (final IOException e) {
            return Optional.empty();
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    /// Removes from an environment the variables that tell git which repository to use, so that git finds it
    /// from the directory `-C` names. Git sets them for its hooks: a build started from a commit in a worktree
    /// would otherwise run every git command against the committing repository.
    static void isolate(final Map<String, String> environment) {
        environment.keySet().removeAll(List.of("GIT_DIR", "GIT_WORK_TREE", "GIT_INDEX_FILE", "GIT_COMMON_DIR",
            "GIT_OBJECT_DIRECTORY", "GIT_ALTERNATE_OBJECT_DIRECTORIES", "GIT_PREFIX", "GIT_NAMESPACE"));
    }

    /// The entries of a `-z` listing, each ended by a NUL.
    static List<String> entries(final String listing) {
        return Arrays.stream(listing.split("\0")).filter(entry -> !entry.isEmpty()).toList();
    }
}
