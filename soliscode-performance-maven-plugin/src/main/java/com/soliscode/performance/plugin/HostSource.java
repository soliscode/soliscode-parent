/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/// What the host key, the recorded values and the power are read from: commands, files and directories, so that their
/// readers run in the tests against captured outputs of each platform (design.md, sections 8.1 and 12.4, R-64).
interface HostSource {

    /// The time a command is given before it is killed and its factor is `unknown`.
    long TIMEOUT_SECONDS = 10;

    /// The exit code a command that timed out is given.
    int TIMED_OUT = -1;

    /// The exit code a command that exists but could not be started is given (not executable, say).
    int NOT_STARTED = -2;

    /// Returns the OS: `macos`, `linux`, or another's `os.name`, lower case.
    String os();

    /// Returns `os.arch`, as the JVM names it.
    String arch();

    /// Runs a command in the C locale and returns its exit code and what it printed; empty if it is missing,
    /// [#NOT_STARTED] if it could not be started otherwise, [#TIMED_OUT] if it was killed past [#TIMEOUT_SECONDS].
    Optional<Output> command(String... command);

    /// Returns a file's contents; empty if it cannot be read.
    Optional<String> file(String path);

    /// Returns the names of a directory's entries, sorted; empty if it cannot be listed.
    List<String> directory(String path);

    /// Returns a directory's entries: none where it does not exist; empty where it exists and cannot be listed, so
    /// that an unreadable source is told apart from an absent one.
    default Optional<List<String>> listing(final String path) {
        return Optional.of(directory(path));
    }

    /// Returns a command's output if it exited 0.
    default Optional<String> succeeded(final String... command) {
        return command(command).filter(output -> output.exit() == 0).map(Output::text);
    }

    /// Returns the OS name as the source names it, from `os.name`.
    static String osOf(final String osName) {
        String name = osName.toLowerCase(Locale.ROOT);
        if (name.startsWith("mac")) {
            return "macos";
        }
        return name.startsWith("linux") ? "linux" : name;
    }

    /// The real host: this JVM's OS, its commands and files.
    static HostSource real() {
        return new Real();
    }

    /// A command's exit code, its standard output and its standard error.
    ///
    /// @param exit its exit code
    /// @param text what it printed
    /// @param errors what it printed to its standard error
    record Output(int exit, String text, String errors) {

        /// Returns a command's output with nothing on its standard error.
        static Output of(final int exit, final String text) {
            return new Output(exit, text, "");
        }
    }

    /// Runs the host's commands, each with [#TIMEOUT_SECONDS], and reads its files.
    final class Real implements HostSource {

        @Override
        public String os() {
            return osOf(System.getProperty("os.name", HostKey.UNKNOWN));
        }

        @Override
        public String arch() {
            return System.getProperty("os.arch", HostKey.UNKNOWN);
        }

        @Override
        public Optional<Output> command(final String... command) {
            if (!exists(command[0])) {
                return Optional.empty();
            }
            Path out;
            Path err;
            try {
                out = Files.createTempFile("soliscode-performance-", ".out");
                err = Files.createTempFile("soliscode-performance-", ".err");
            } catch (final IOException e) {
                // the command exists, so it did not run: never read as a missing one
                return Optional.of(new Output(NOT_STARTED, "", "its output cannot be kept: " + e.getMessage()));
            }
            try {
                return run(command, out, err);
            } finally {
                delete(out);
                delete(err);
            }
        }

        @SuppressFBWarnings(value = "COMMAND_INJECTION",
            justification = "Runs the gate's own commands with a list of arguments, no shell")
        private static Optional<Output> run(final String[] command, final Path out, final Path err) {
            Process process;
            try {
                ProcessBuilder builder = new ProcessBuilder(command).redirectOutput(out.toFile())
                    .redirectError(err.toFile()).redirectInput(ProcessBuilder.Redirect.from(
                        Path.of("/dev/null").toFile()));
                // the C locale, so that no command translates what it prints (lscpu's field names)
                builder.environment().put("LC_ALL", "C");
                process = builder.start();
            } catch (final IOException e) {
                // the command exists (it was found first), so it is one that did not run, not a missing one
                return Optional.of(new Output(NOT_STARTED, "", String.valueOf(e.getMessage())));
            }
            try {
                if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    return Optional.of(new Output(TIMED_OUT, "", "timed out after " + TIMEOUT_SECONDS + " s"));
                }
                return Optional.of(new Output(process.exitValue(), Files.readString(out, StandardCharsets.UTF_8),
                    Files.readString(err, StandardCharsets.UTF_8)));
            } catch (final IOException e) {
                return Optional.of(new Output(NOT_STARTED, "", String.valueOf(e.getMessage())));
            } catch (final InterruptedException e) {
                process.destroyForcibly();
                Thread.currentThread().interrupt();
                return Optional.of(new Output(NOT_STARTED, "", "interrupted"));
            }
        }

        @Override
        public Optional<String> file(final String path) {
            try {
                return Optional.of(Files.readString(Path.of(path), StandardCharsets.UTF_8));
            } catch (final IOException | RuntimeException e) {
                return Optional.empty();
            }
        }

        @Override
        public Optional<List<String>> listing(final String path) {
            if (!Files.exists(Path.of(path))) {
                return Optional.of(List.of());
            }
            List<String> entries = directory(path);
            return entries.isEmpty() && !Files.isReadable(Path.of(path)) ? Optional.empty() : Optional.of(entries);
        }

        @Override
        public List<String> directory(final String path) {
            try (Stream<Path> entries = Files.list(Path.of(path))) {
                return entries.map(entry -> String.valueOf(entry.getFileName())).sorted().toList();
            } catch (final IOException | RuntimeException e) {
                return List.of();
            }
        }

        /// Whether a command exists: its path, or a file of its name in a directory of `PATH`.
        private static boolean exists(final String command) {
            if (command.contains("/")) {
                return Files.exists(Path.of(command));
            }
            String path = Optional.ofNullable(System.getenv("PATH")).orElse("");
            return Arrays.stream(path.split(File.pathSeparator, -1)).filter(directory -> !directory.isEmpty())
                .anyMatch(directory -> Files.exists(Path.of(directory, command)));
        }

        private static void delete(final Path file) {
            try {
                Files.deleteIfExists(file);
            } catch (final IOException e) {
                file.toFile().deleteOnExit();
            }
        }
    }
}
