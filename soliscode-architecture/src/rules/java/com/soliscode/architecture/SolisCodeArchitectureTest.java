/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;

/**
 * The architecture gate: the shared rules, which the parent's Surefire execution {@code soliscode-architecture}
 * runs on each module's main classes. Each method is one test, which checks one rule of {@link ArchitectureRules}
 * and is named after it, so that the build log and the Surefire report name the rule that failed.
 */
@AnalyzeClasses(locations = SolisCodeClasses.class, importOptions = ExcludeGenerated.class)
@ArchTag(SolisCodeArchitectureTest.TAG)
public final class SolisCodeArchitectureTest {

    /** The tag the gate's execution selects, so that a project's own filters for its tests leave the rules alone. */
    public static final String TAG = "soliscode-architecture";

    private SolisCodeArchitectureTest() {
    }

    /**
     * {@link ArchitectureRules#NO_PACKAGE_CYCLES}.
     *
     * @param classes the module's main classes
     */
    @ArchTest
    static void noPackageCycles(final JavaClasses classes) {
        ArchitectureRules.NO_PACKAGE_CYCLES.check(classes);
    }

    /**
     * {@link ArchitectureRules#NO_STANDARD_STREAMS}.
     *
     * @param classes the module's main classes
     */
    @ArchTest
    static void noStandardStreams(final JavaClasses classes) {
        ArchitectureRules.NO_STANDARD_STREAMS.check(classes);
    }

    /**
     * {@link ArchitectureRules#NO_JAVA_UTIL_LOGGING}.
     *
     * @param classes the module's main classes
     */
    @ArchTest
    static void noJavaUtilLogging(final JavaClasses classes) {
        ArchitectureRules.NO_JAVA_UTIL_LOGGING.check(classes);
    }

    /**
     * {@link ArchitectureRules#NO_GENERIC_EXCEPTIONS}.
     *
     * @param classes the module's main classes
     */
    @ArchTest
    static void noGenericExceptions(final JavaClasses classes) {
        ArchitectureRules.NO_GENERIC_EXCEPTIONS.check(classes);
    }

    /**
     * {@link ArchitectureRules#NO_FIELD_INJECTION}.
     *
     * @param classes the module's main classes
     */
    @ArchTest
    static void noFieldInjection(final JavaClasses classes) {
        ArchitectureRules.NO_FIELD_INJECTION.check(classes);
    }

    /**
     * {@link ArchitectureRules#NO_JODA_TIME}.
     *
     * @param classes the module's main classes
     */
    @ArchTest
    static void noJodaTime(final JavaClasses classes) {
        ArchitectureRules.NO_JODA_TIME.check(classes);
    }

    /**
     * {@link ArchitectureRules#NO_INTERNAL_USE_FROM_OUTSIDE}.
     *
     * @param classes the module's main classes
     */
    @ArchTest
    static void noInternalUseFromOutside(final JavaClasses classes) {
        ArchitectureRules.NO_INTERNAL_USE_FROM_OUTSIDE.check(classes);
    }

    /**
     * {@link ArchitectureRules#NO_TEST_CODE_IN_MAIN}.
     *
     * @param classes the module's main classes
     */
    @ArchTest
    static void noTestCodeInMain(final JavaClasses classes) {
        ArchitectureRules.NO_TEST_CODE_IN_MAIN.check(classes);
    }
}
