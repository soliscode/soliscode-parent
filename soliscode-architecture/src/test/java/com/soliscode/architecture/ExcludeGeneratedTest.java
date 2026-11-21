/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture;

import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.tngtech.archunit.core.importer.Location;

import static org.assertj.core.api.Assertions.assertThat;

class ExcludeGeneratedTest {

    private static final String PROPERTY = SolisCodeClasses.CLASSES_PROPERTY;

    private static final String CLASSES = "/builds/generated/library/target/classes";

    private final String saved = System.getProperty(PROPERTY, "");

    @AfterEach
    void restore() {
        System.setProperty(PROPERTY, saved);
    }

    private static boolean includes(final String classFile) {
        System.setProperty(PROPERTY, CLASSES);
        return new ExcludeGenerated().includes(Location.of(Path.of(CLASSES, classFile)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"com/soliscode/a/sbe/generated/Codec.class", "com/soliscode/a/artiogen/Fix.class",
        "com/soliscode/a/jmh_generated/Bench_jmhTest.class", "generated/Top.class"})
    @DisplayName("Classes in the generated packages are left out")
    void generatedPackagesAreLeftOut(final String classFile) {
        assertThat(includes(classFile)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"com/soliscode/a/Codec.class", "com/soliscode/generatedcode/X.class"})
    @DisplayName("Other classes are imported, though the classes directory is under a directory named generated")
    void otherClassesAreImported(final String classFile) {
        assertThat(includes(classFile)).isTrue();
    }

    @Test
    @DisplayName("Without the property, the whole location is matched")
    void withoutPropertyWholeLocationIsMatched() {
        System.clearProperty(PROPERTY);
        ExcludeGenerated option = new ExcludeGenerated();
        assertThat(option.includes(Location.of(Path.of("/x/com/soliscode/a/generated/B.class")))).isFalse();
        assertThat(option.includes(Location.of(Path.of("/x/com/soliscode/a/B.class")))).isTrue();
    }
}
