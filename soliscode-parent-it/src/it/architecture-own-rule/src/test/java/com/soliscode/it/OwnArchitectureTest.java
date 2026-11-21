/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/** This library's own rule, beside the shared ones: its api package never depends on its impl package. */
@AnalyzeClasses(packages = "com.soliscode.it", importOptions = ImportOption.DoNotIncludeTests.class)
final class OwnArchitectureTest {

    @ArchTest
    static final ArchRule API_APART_FROM_IMPL = noClasses().that().resideInAPackage("..api..")
        .should().dependOnClassesThat().resideInAPackage("..impl..")
        .because("this library's api is apart from its implementation");

    private OwnArchitectureTest() {
    }
}
