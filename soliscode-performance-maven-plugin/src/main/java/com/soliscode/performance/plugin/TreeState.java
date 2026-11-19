package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/// The state of the module's git working copy when it was measured: its commit, whether its tree was clean, and the
/// tree's hash as `scripts/lib/records.sh` computes it (design.md, sections 5.2 and 12.3). A module outside a git
/// working copy has none of them.
///
/// @param commit `HEAD`'s commit, or empty outside git
/// @param clean whether `git status` lists no path but under a `target/` directory; false outside git
/// @param tree the working copy's tree hash, or empty outside git
record TreeState(Optional<String> commit, boolean clean, Optional<String> tree) {

    /// The state of a module outside a git working copy.
    static final TreeState NONE = new TreeState(Optional.empty(), false, Optional.empty());

    /// Reads the state of the working copy the directory is in.
    static TreeState of(final Path directory) {
        try {
            Optional<String> commit = git(directory, Map.of(), "rev-parse", "--verify", "-q", "HEAD")
                .map(String::strip);
            if (commit.isEmpty()) {
                return NONE;
            }
            Optional<String> status = git(directory, Map.of(), "status", "--porcelain", "-z",
                "--untracked-files=all");
            boolean clean = status.isPresent() && Arrays.stream(status.get().split("\0"))
                .filter(entry -> !entry.isEmpty()).allMatch(TreeState::buildOutput);
            return new TreeState(commit, clean, tree(directory));
        } catch (final IOException e) {
            return NONE;
        }
    }

    /// Whether a status entry is an untracked file under a `target/` directory, a build's output; a tracked file that
    /// changed, wherever it is, dirties the tree.
    static boolean buildOutput(final String entry) {
        return entry.startsWith("?? ") && entry.substring(3).matches("(.*/)?target/.*");
    }

    /// Whether the other state is this one's commit, as clean or as dirty: a tree clean before a run and dirty after
    /// it, or on another commit, changed while the run measured it. The tree hash is not compared, since a run's own
    /// output is in it where `target/` is not ignored.
    boolean sameCommitAndState(final TreeState other) {
        return commit.equals(other.commit) && clean == other.clean;
    }

    /// Whether the module is in a git working copy.
    boolean inGit() {
        return commit.isPresent();
    }

    /// The tree of every tracked file and every untracked file `.gitignore` does not exclude, built in a temporary
    /// index so that the real one is not touched.
    private static Optional<String> tree(final Path directory) throws IOException {
        Path index = Files.createTempFile("soliscode-performance-index", "");
        try {
            Files.delete(index);
            Map<String, String> environment = Map.of("GIT_INDEX_FILE", index.toString());
            Optional<String> top = git(directory, Map.of(), "rev-parse", "--show-toplevel").map(String::strip);
            if (top.isEmpty() || git(Path.of(top.get()), environment, "read-tree", "HEAD").isEmpty()
                || git(Path.of(top.get()), environment, "add", "-A").isEmpty()) {
                return Optional.empty();
            }
            return git(Path.of(top.get()), environment, "write-tree").map(String::strip);
        } finally {
            Files.deleteIfExists(index);
        }
    }

    /// Runs git in the directory, and returns its output as it is, or empty if it failed.
    private static Optional<String> git(final Path directory, final Map<String, String> environment,
                                        final String... arguments) throws IOException {
        List<String> command = new ArrayList<>(List.of("git", "-C", directory.toString()));
        command.addAll(List.of(arguments));
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(false);
        builder.environment().putAll(environment);
        builder.redirectError(ProcessBuilder.Redirect.DISCARD);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            return process.waitFor() == 0 ? Optional.of(output) : Optional.empty();
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }
}
