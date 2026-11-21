/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RunRecordsTest {

    @TempDir
    private Path basedir;

    @Test
    @DisplayName("A working copy that changed between the pending record and the first launch fails the run")
    void treeChangedInTheWait() throws Exception {
        Files.writeString(basedir.resolve(".gitignore"), "target/\n");
        Files.writeString(basedir.resolve("A.java"), "a\n");
        TestGit.init(basedir);
        TestGit.commit(basedir);
        RunRecords records = new RunRecords(Module.of("core", basedir, basedir.resolve("target"), List.of(),
            Map.of(), Map.of(), List.of(), List.of(), Map.of(), List.of(), false, false, Map.of(), Map.of(), ".",
            "0-test"), PerformanceProperties.read(Map.of(), Map.of()), new LogSink() {
                @Override
                public void info(final String line) {
                }

                @Override
                public void warn(final String line) {
                }
            }, "p: ");
        records.begin(new HostKey(Map.of("cpu.arch", "arm64")));
        records.unchangedSince(TreeState.of(basedir));

        Files.writeString(basedir.resolve("A.java"), "changed in the quiet wait\n");

        assertThatThrownBy(() -> records.unchangedSince(TreeState.of(basedir)))
            .isInstanceOf(RunFailureException.class)
            .hasMessageContaining("the working copy changed while the run waited for a quiet machine");
        assertThat(RunRecord.read(RunRecord.place(basedir).orElseThrow().directory())).singleElement()
            .satisfies(record -> assertThat(record.outcome()).isEqualTo(RunRecords.NOT_FINISHED));
    }
}
