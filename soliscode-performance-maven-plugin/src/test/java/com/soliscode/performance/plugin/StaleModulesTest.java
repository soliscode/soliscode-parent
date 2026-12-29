/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class StaleModulesTest {

    @TempDir
    private Path root;

    private Map<String, StaleModules.ReactorModule> reactor;

    @BeforeEach
    void modules() throws IOException {
        reactor = Map.of("g:lib", module("lib", 100, 200), "g:util", module("util", 100, 200),
            "g:bench", module("bench", 100, 200));
    }

    @Test
    @DisplayName("A sibling built in this build, resolved to its own output, is fresh; another jar is not a module")
    void freshSibling() {
        assertThat(find(reactor, Set.of("g:lib", "g:bench"), Map.of(
            "g:lib", Optional.of(root.resolve("lib/target/classes")),
            "org.x:other", Optional.of(Path.of("/m2/org/x/other.jar"))))).isEmpty();
    }

    @Test
    @DisplayName("A sibling this build did not build, or that resolved elsewhere, is stale")
    void staleSiblings() {
        assertThat(find(reactor, Set.of("g:bench", "g:util"), Map.of(
            "g:lib", Optional.of(root.resolve("lib/target/classes")),
            "g:util", Optional.of(Path.of("/m2/g/util/1/util-1.jar"))))).containsExactly("g:lib", "g:util");
    }

    @Test
    @DisplayName("A sibling with no file is stale")
    void noFile() {
        assertThat(find(reactor, Set.of("g:lib"), Map.of("g:lib", Optional.empty())))
            .containsExactly("g:lib");
    }

    @Test
    @DisplayName("A sibling built here whose classes are older than its sources, a compile skipped, is stale")
    void olderClasses() throws IOException {
        Map<String, StaleModules.ReactorModule> skipped = Map.of("g:lib", module("old", 300, 200));

        assertThat(find(skipped, Set.of("g:lib"), Map.of(
            "g:lib", Optional.of(root.resolve("old/target/classes"))))).containsExactly("g:lib");
    }

    @Test
    @DisplayName("A resource copied at every build does not make old classes fresh")
    void freshResourceOldClasses() throws IOException {
        Map<String, StaleModules.ReactorModule> skipped = Map.of("g:lib", module("resource", 300, 200));
        Files.setLastModifiedTime(Files.writeString(root.resolve("resource/target/classes/app.properties"), "a=1"),
            FileTime.fromMillis(400_000));

        assertThat(find(skipped, Set.of("g:lib"), Map.of(
            "g:lib", Optional.of(root.resolve("resource/target/classes"))))).containsExactly("g:lib");
    }

    @Test
    @DisplayName("A sibling whose classes were never compiled is stale")
    void noClasses() throws IOException {
        Path sources = Files.createDirectories(root.resolve("empty/src/main/java"));
        Files.writeString(sources.resolve("A.java"), "class A {}");
        Map<String, StaleModules.ReactorModule> empty = Map.of("g:lib", new StaleModules.ReactorModule(
            root.resolve("empty/target"), root.resolve("empty/target/classes"), List.of(sources),
            root.resolve("empty/target/test-classes"), List.of()));

        assertThat(find(empty, Set.of("g:lib"), Map.of(
            "g:lib", Optional.of(root.resolve("empty/target/classes"))))).containsExactly("g:lib");
    }

    @Test
    @DisplayName("A sibling's main artifact from this build does not hide its tests artifact from the repository")
    void eachFileChecked() {
        assertThat(StaleModules.find(reactor, Set.of("g:lib"), List.of(
            new SimpleImmutableEntry<>("g:lib", Optional.of(root.resolve("lib/target/classes"))),
            new SimpleImmutableEntry<>("g:lib", Optional.of(Path.of("/m2/g/lib/1/lib-1-tests.jar"))))))
            .containsExactly("g:lib");
    }

    @Test
    @DisplayName("A sibling's tests artifact is judged by its test sources, whatever its main classes")
    void testsArtifact() throws IOException {
        Path testSources = Files.createDirectories(root.resolve("lib/src/test/java"));
        Path testClasses = Files.createDirectories(root.resolve("lib/target/test-classes"));
        Files.setLastModifiedTime(Files.writeString(testClasses.resolve("H.class"), "x"), FileTime.fromMillis(300_000));
        Files.setLastModifiedTime(Files.writeString(testSources.resolve("H.java"), "class H {}"),
            FileTime.fromMillis(500_000));

        assertThat(find(reactor, Set.of("g:lib"), Map.of("g:lib", Optional.of(testClasses))))
            .containsExactly("g:lib");
        assertThat(find(reactor, Set.of("g:lib"), Map.of(
            "g:lib", Optional.of(root.resolve("lib/target/lib-1-tests.jar"))))).containsExactly("g:lib");
        assertThat(find(reactor, Set.of("g:lib"), Map.of("g:lib", Optional.of(root.resolve("lib/target/classes")))))
            .isEmpty();
    }

    private static List<String> find(final Map<String, StaleModules.ReactorModule> modules, final Set<String> built,
                                     final Map<String, Optional<Path>> classpath) {
        return StaleModules.find(modules, built, classpath.entrySet());
    }

    /// A module whose one source and one class were last modified at the given seconds.
    private StaleModules.ReactorModule module(final String name, final long sourceTime, final long classTime)
        throws IOException {
        Path sources = Files.createDirectories(root.resolve(name + "/src/main/java"));
        Path classes = Files.createDirectories(root.resolve(name + "/target/classes"));
        Files.setLastModifiedTime(Files.writeString(sources.resolve("A.java"), "class A {}"),
            FileTime.fromMillis(sourceTime * 1000));
        Files.setLastModifiedTime(Files.writeString(classes.resolve("A.class"), "x"),
            FileTime.fromMillis(classTime * 1000));
        return new StaleModules.ReactorModule(root.resolve(name + "/target"), classes, List.of(sources),
            root.resolve(name + "/target/test-classes"), List.of(root.resolve(name + "/src/test/java")));
    }
}
