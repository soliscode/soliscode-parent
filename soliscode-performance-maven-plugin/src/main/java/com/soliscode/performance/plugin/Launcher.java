/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/// Starts the runner's JVM and waits for it: a real process in a goal, a stand-in in a test.
@FunctionalInterface
interface Launcher {

    /// Runs the command, its output and errors to the log file, and returns its exit code.
    int run(List<String> command, Path log) throws IOException, InterruptedException;

    /// The real launcher: a process of its own, killed with its descendants (a JMH fork, a scenario JVM, what a
    /// comparison's configuration started) if the wait for it is interrupted, so that a cancelled build leaves
    /// nothing running.
    @SuppressFBWarnings(value = "COMMAND_INJECTION",
        justification = "Runs the command the gate builds, as a list of arguments, no shell")
    static Launcher process() {
        return (command, log) -> {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile())
                .start();
            try {
                return process.waitFor();
            } catch (final InterruptedException e) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                throw e;
            }
        };
    }
}
