/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.tngtech.archunit.core.importer.Location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SolisCodeClassesTest {

    private static final String PROPERTY = SolisCodeClasses.CLASSES_PROPERTY;

    @TempDir
    private Path directory;

    private final String saved = System.getProperty(PROPERTY, "");

    @AfterEach
    void restore() {
        System.setProperty(PROPERTY, saved);
        System.clearProperty("archunit.junit.testFilter");
    }

    @Test
    @DisplayName("The location is the directory the property names")
    void locationIsTheNamedDirectory() {
        System.setProperty(PROPERTY, directory.toString());
        assertThat(new SolisCodeClasses().get(SolisCodeClassesTest.class))
            .containsExactly(Location.of(directory));
    }

    @Test
    @DisplayName("An unset property fails the import")
    void unsetPropertyFails() {
        System.clearProperty(PROPERTY);
        assertThatThrownBy(() -> new SolisCodeClasses().get(SolisCodeClassesTest.class))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("the system property " + PROPERTY + " is not set");
    }

    @Test
    @DisplayName("A property that names no directory fails the import")
    void missingDirectoryFails() {
        System.setProperty(PROPERTY, directory.resolve("none").toString());
        assertThatThrownBy(() -> new SolisCodeClasses().get(SolisCodeClassesTest.class))
            .hasMessageContaining("which is not a directory");
    }

    @Test
    @DisplayName("An ArchUnit system property fails the import")
    void archUnitSystemPropertyFails() {
        System.setProperty(PROPERTY, directory.toString());
        System.setProperty("archunit.junit.testFilter", "noJodaTime");
        assertThatThrownBy(() -> new SolisCodeClasses().get(SolisCodeClassesTest.class))
            .hasMessageContaining("found the system property archunit.junit.testFilter");
    }

    @Test
    @DisplayName("ArchUnit and JUnit Platform configuration on the class path is found")
    void configurationOnClassPathIsFound() throws IOException {
        Files.writeString(directory.resolve("archunit.properties"), "junit.testFilter=noJodaTime\n");
        Files.writeString(directory.resolve("archunit_ignore_patterns.txt"), ".*\n");
        Path services = Files.createDirectories(directory.resolve("META-INF/services"));
        Files.writeString(services.resolve("org.junit.platform.launcher.PostDiscoveryFilter"), "a.Filter\n");
        try (URLClassLoader loader = new URLClassLoader(new URL[] {directory.toUri().toURL()}, null)) {
            assertThat(SolisCodeClasses.configurationFound(loader)).hasSize(3)
                .anySatisfy(found -> assertThat(found).endsWith("archunit.properties"))
                .anySatisfy(found -> assertThat(found).endsWith("archunit_ignore_patterns.txt"))
                .anySatisfy(found -> assertThat(found).endsWith("PostDiscoveryFilter"));
        }
    }

    @Test
    @DisplayName("This module's own class path holds no such configuration")
    void ownClassPathIsClean() {
        assertThat(SolisCodeClasses.configurationFound(SolisCodeClassesTest.class.getClassLoader())).isEmpty();
    }
}
