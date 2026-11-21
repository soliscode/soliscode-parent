/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/// Git's isolation from the committing repository: the variables git sets for its hooks are removed (#33).
class GitTest {

    @TempDir
    private Path directory;

    @Test
    @DisplayName("isolate removes the variables git sets for its hooks, and keeps the rest")
    void isolateRemovesTheHookVariables() {
        Map<String, String> environment = new HashMap<>(Map.of("GIT_DIR", "/elsewhere/.git", "GIT_INDEX_FILE",
            "/elsewhere/.git/index", "GIT_WORK_TREE", "/elsewhere", "GIT_COMMON_DIR", "/elsewhere/.git",
            "GIT_AUTHOR_NAME", "a", "PATH", "/usr/bin"));
        Git.isolate(environment);
        assertThat(environment).containsOnlyKeys("GIT_AUTHOR_NAME", "PATH");
    }

    @Test
    @DisplayName("a GIT_DIR the caller gives still wins, and a run without one uses the directory given")
    void callersGitDirStillWins() throws Exception {
        TestGit.init(directory);
        Files.writeString(directory.resolve("a.txt"), "a\n");
        TestGit.commit(directory);
        Path other = Files.createDirectory(directory.resolve("other"));
        TestGit.init(other);
        assertThat(Git.run(directory, Map.of("GIT_DIR", other.resolve(".git").toString()), "ls-files"))
            .as("an added GIT_DIR still wins, as the caller asked for it")
            .hasValue("");
        assertThat(Git.run(directory, "ls-files")).hasValue("a.txt\n");
    }
}
