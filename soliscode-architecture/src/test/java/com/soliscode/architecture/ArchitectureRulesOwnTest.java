/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.junit.ArchTests;

/** The shared rules on this jar's own main classes, as the gate runs them on a child's. */
@AnalyzeClasses(locations = SolisCodeClasses.class, importOptions = ExcludeGenerated.class)
final class ArchitectureRulesOwnTest {

    @ArchTest
    static final ArchTests SHARED_RULES = ArchTests.in(SolisCodeArchitectureTest.class);

    private ArchitectureRulesOwnTest() {
    }
}
