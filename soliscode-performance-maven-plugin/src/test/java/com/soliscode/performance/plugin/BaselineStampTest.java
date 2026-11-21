/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/// The baseline goal's stamps, in temporary git repositories (design.md, section 12.8).
class BaselineStampTest {

    @TempDir
    private Path root;

    @Test
    @DisplayName("A stamp holds each baseline its run wrote by its path from the top, with the blob git gives it")
    void stamps() throws Exception {
        Path core = root.resolve("core");
        Path first = Baseline.file(core, "k");
        Path second = Baseline.file(core, "j");
        Files.createDirectories(first.getParent());
        Files.writeString(first, "one\n");
        Files.writeString(second, "two\n");
        TestGit.init(root);

        Path file = BaselineStamp.stamp(core, "r", first).orElseThrow();
        BaselineStamp.stamp(core, "r", second);
        Files.writeString(first, "again\n");
        BaselineStamp.stamp(core, "r", first);

        Path stamps = RunRecord.place(core, BaselineStamp.STAMPS).orElseThrow().directory();
        assertThat(file).isEqualTo(stamps.resolve("r.json"));
        assertThat(BaselineStamp.read(stamps, "r").orElseThrow().blobs()).isEqualTo(Map.of(
            "core/src/performance/baselines/k.json", TestGit.run(root, "hash-object", first.toString()).strip(),
            "core/src/performance/baselines/j.json", TestGit.run(root, "hash-object", second.toString()).strip()));
        assertThat(BaselineStamp.read(stamps, "other")).isEmpty();
    }

    @Test
    @DisplayName("A stamp holds the blob git stages for the file at its path, a clean filter of its attributes applied")
    void filtered() throws Exception {
        Path core = root.resolve("core");
        Path file = Baseline.file(core, "k");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"value\": \"lower\"}\n");
        TestGit.init(root);
        TestGit.run(root, "config", "filter.upper.clean", "tr a-z A-Z");
        Files.writeString(root.resolve(".gitattributes"), "core/src/performance/baselines/*.json filter=upper\n");
        String path = "core/src/performance/baselines/k.json";

        BaselineStamp.stamp(core, "r", file);
        TestGit.run(root, "add", "--", path);

        String staged = TestGit.run(root, "rev-parse", ":" + path).strip();
        assertThat(staged).isNotEqualTo(TestGit.run(root, "hash-object", "--no-filters", file.toString()).strip());
        assertThat(BaselineStamp.read(RunRecord.place(core, BaselineStamp.STAMPS).orElseThrow().directory(), "r")
            .orElseThrow().blobs()).containsEntry(path, staged);
    }

    @Test
    @DisplayName("A baseline at the top of the working copy is stamped by its path from the top")
    void top() throws Exception {
        Path file = Baseline.file(root, "k");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "one\n");
        TestGit.init(root);

        BaselineStamp.stamp(root, "r", file);

        assertThat(BaselineStamp.read(RunRecord.place(root, BaselineStamp.STAMPS).orElseThrow().directory(), "r")
            .orElseThrow().blobs()).containsOnlyKeys("src/performance/baselines/k.json");
    }

    @Test
    @DisplayName("Outside a git working copy no stamp is written")
    void outside() throws Exception {
        Path file = Baseline.file(root, "k");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "one\n");

        assertThat(BaselineStamp.stamp(root, "r", file)).isEmpty();
    }

    @Test
    @DisplayName("A stamp that is not one, or not the run's, fails, naming it")
    void refused() throws Exception {
        Files.writeString(root.resolve("r.json"), "{\"format\": 2, \"run\": \"r\", \"blobs\": {}}\n");
        assertThatThrownBy(() -> BaselineStamp.read(root, "r")).isInstanceOf(GateException.class)
            .hasMessageContaining("is not a stamp of format 1 of the run r");
        Files.writeString(root.resolve("r.json"), "{\"format\": 1, \"run\": \"r\", \"blobs\": []}\n");
        assertThatThrownBy(() -> BaselineStamp.read(root, "r")).hasMessageContaining("is not a stamp");
        Files.writeString(root.resolve("r.json"), "");
        assertThatThrownBy(() -> BaselineStamp.read(root, "r")).hasMessageContaining("is not a stamp");
        Files.writeString(root.resolve("r.json"), "{");
        assertThatThrownBy(() -> BaselineStamp.read(root, "r")).hasMessageContaining("cannot be read");
    }
}
