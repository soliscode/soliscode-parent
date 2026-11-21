/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
        Optional<String> commit = Git.run(directory, "rev-parse", "--verify", "-q", "HEAD").map(String::strip);
        if (commit.isEmpty()) {
            return NONE;
        }
        try {
            return new TreeState(commit, dirtying(directory).map(List::isEmpty).orElse(false), tree(directory));
        } catch (final IOException e) {
            return NONE;
        }
    }

    /// The status entries that dirty the working copy the directory is in, every one but a build's output; empty
    /// where `git status` fails.
    static Optional<List<String>> dirtying(final Path directory) {
        // no renames, so that every entry is one path after its status, never a rename's source on its own
        return Git.run(directory, "status", "--porcelain", "-z", "--untracked-files=all", "--no-renames",
            "--ignore-submodules=none")
            .map(status -> Git.entries(status).stream().filter(entry -> !buildOutput(entry)).toList());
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
            Optional<String> top = Git.run(directory, "rev-parse", "--show-toplevel").map(String::strip);
            if (top.isEmpty() || Git.run(Path.of(top.get()), environment, "read-tree", "HEAD").isEmpty()
                || Git.run(Path.of(top.get()), environment, "add", "-A").isEmpty()) {
                return Optional.empty();
            }
            return Git.run(Path.of(top.get()), environment, "write-tree").map(String::strip);
        } finally {
            Files.deleteIfExists(index);
        }
    }
}
