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

/// Git, as the gate runs it: in a directory, its output as it is, or empty where git failed or is not there.
final class Git {

    private Git() {
    }

    /// Runs git in the directory, and returns its output, or empty if it failed.
    static Optional<String> run(final Path directory, final String... arguments) {
        return run(directory, Map.of(), arguments);
    }

    /// Runs git in the directory with the environment added, and returns its output, or empty if it failed.
    static Optional<String> run(final Path directory, final Map<String, String> environment,
                                final String... arguments) {
        List<String> command = new ArrayList<>(List.of("git", "-C", directory.toString()));
        command.addAll(List.of(arguments));
        ProcessBuilder builder = new ProcessBuilder(command);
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

    /// The entries of a `-z` listing, each ended by a NUL.
    static List<String> entries(final String listing) {
        return Arrays.stream(listing.split("\0")).filter(entry -> !entry.isEmpty()).toList();
    }
}
