package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/// Starts the runner's JVM and waits for it: a real process in a goal, a stand-in in a test.
@FunctionalInterface
interface Launcher {

    /// Runs the command, its output and errors to the log file, and returns its exit code.
    int run(List<String> command, Path log) throws IOException, InterruptedException;

    /// The real launcher: a process of its own.
    static Launcher process() {
        return (command, log) -> new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile())
            .start().waitFor();
    }
}
