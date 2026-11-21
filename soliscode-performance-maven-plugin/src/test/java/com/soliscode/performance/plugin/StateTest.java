/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.soliscode.performance.plugin.fixture.MachineReading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StateTest {

    @TempDir
    private Path directory;

    @Test
    @DisplayName("A load above a quarter of the cores, battery or low power is noisy; an unmeasured reading is not")
    void machine() {
        assertThat(new MachineReading("before", 2.5, 8, false, false, true).noisy()).isTrue();
        assertThat(new MachineReading("before", 2.0, 8, false, false, true).noisy()).isFalse();
        assertThat(new MachineReading("during", 0, 8, true, false, true).noisy()).isTrue();
        assertThat(new MachineReading("after", 0, 8, false, true, true).noisy()).isTrue();
        assertThat(new MachineReading("after", 99, 8, false, false, false).noisy()).isFalse();
        QuietWait.Result quiet = new QuietWait.Result(0, true, "quiet");
        assertThat(MachineState.fixture(List.of(), quiet).unmeasured()).isTrue();
        assertThat(MachineState.fixture(List.of(new MachineReading("before", 1, 8, false, false, true)), quiet)
            .unmeasured()).isFalse();
    }

    @Test
    @DisplayName("Outside git a module has no tree; in git, untracked files dirty it but those under target/ do not")
    void tree() throws Exception {
        assertThat(TreeState.of(directory)).isEqualTo(TreeState.NONE);
        git("init", "-q");
        Files.writeString(directory.resolve("a.txt"), "a");
        git("add", "a.txt");
        git("commit", "-q", "-m", "a");
        TreeState clean = TreeState.of(directory);
        assertThat(clean.inGit()).isTrue();
        assertThat(clean.clean()).isTrue();
        assertThat(clean.commit().orElseThrow()).matches("[0-9a-f]{40}");
        assertThat(clean.tree().orElseThrow()).matches("[0-9a-f]{40}");
        Files.createDirectories(directory.resolve("m/target"));
        Files.writeString(directory.resolve("m/target/x"), "x");
        assertThat(TreeState.of(directory).clean()).isTrue();
        Files.createDirectories(directory.resolve("src/target"));
        Files.writeString(directory.resolve("src/target/Foo.java"), "a");
        git("add", "src/target/Foo.java");
        git("commit", "-q", "-m", "a tracked file under a directory named target");
        Files.writeString(directory.resolve("src/target/Foo.java"), "changed");
        assertThat(TreeState.of(directory).clean()).isFalse();
        git("checkout", "-q", "--", "src/target/Foo.java");
        assertThat(TreeState.of(directory).clean()).isTrue();
        Files.writeString(directory.resolve("b.txt"), "b");
        TreeState dirty = TreeState.of(directory);
        assertThat(dirty.clean()).isFalse();
        assertThat(dirty.tree()).isNotEqualTo(clean.tree());
    }

    @Test
    @DisplayName("Only an untracked file under target/ is a build's output")
    void buildOutput() {
        assertThat(TreeState.buildOutput("?? m/target/x")).isTrue();
        assertThat(TreeState.buildOutput("?? xtarget/a")).isFalse();
        assertThat(TreeState.buildOutput(" M src/target/Foo.java")).isFalse();
        assertThat(TreeState.buildOutput("R  sub/target/A.java")).isFalse();
    }

    @Test
    @DisplayName("Thresholds are read from the module's file; one without a limit is refused")
    void thresholds() throws Exception {
        assertThat(Threshold.read(directory)).isEmpty();
        Files.createDirectories(directory.resolve("src/performance"));
        Files.writeString(directory.resolve(Threshold.FILE), "{\"thresholds\":[{\"case\":\"a[]\",\"metric\":\"p99\","
            + "\"limit\":20000000,\"hostKeys\":[\"k\"]}]}");
        assertThat(Threshold.read(directory)).containsExactly(new Threshold("a[]", "p99", 2e7, List.of("k")));
        Files.writeString(directory.resolve(Threshold.FILE),
            "{\"thresholds\":[{\"case\":\"a[]\",\"metric\":\"p99\"}]}");
        assertThatThrownBy(() -> Threshold.read(directory)).isInstanceOf(GateException.class)
            .hasMessageContaining("is not a case, a metric, a numeric limit");
        Files.writeString(directory.resolve(Threshold.FILE), "{");
        assertThatThrownBy(() -> Threshold.read(directory)).hasMessageContaining("cannot be read");
        Files.writeString(directory.resolve(Threshold.FILE), "{\"threshold\":[]}");
        assertThatThrownBy(() -> Threshold.read(directory)).hasMessageContaining("holding a thresholds array alone");
        Files.writeString(directory.resolve(Threshold.FILE), "[]");
        assertThatThrownBy(() -> Threshold.read(directory)).hasMessageContaining("holding a thresholds array alone");
        Files.writeString(directory.resolve(Threshold.FILE), "{\"thresholds\":[{\"case\":\"a[]\",\"metric\":\"p99\","
            + "\"limit\":1}]}");
        assertThatThrownBy(() -> Threshold.read(directory)).hasMessageContaining("non-empty list of host keys");
        Files.writeString(directory.resolve(Threshold.FILE), "{\"thresholds\":[{\"case\":\"a[]\",\"metric\":\"p99\","
            + "\"limit\":1,\"hostkeys\":[\"k\"],\"hostKeys\":[\"k\"]}]}");
        assertThatThrownBy(() -> Threshold.read(directory)).hasMessageContaining("with no other key");
        Files.writeString(directory.resolve(Threshold.FILE), "{\"thresholds\":[{\"case\":\"a[]\",\"metric\":\"p99\","
            + "\"limit\":1,\"hostKeys\":{\"k\":\"a description\"}}]}");
        assertThatThrownBy(() -> Threshold.read(directory)).hasMessageContaining("non-empty list of host keys");
    }

    private void git(final String... arguments) throws Exception {
        List<String> command = new ArrayList<>(List.of("git", "-C", directory.toString(), "-c",
            "user.name=t", "-c", "user.email=t@t", "-c", "commit.gpgsign=false"));
        command.addAll(List.of(arguments));
        ProcessBuilder builder = new ProcessBuilder(command).inheritIO();
        Git.isolate(builder.environment());
        assertThat(builder.start().waitFor()).isZero();
    }
}
