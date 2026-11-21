/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ArchitectureRulesTest {

    private static final String FIXTURE = "com.soliscode.architecture.fixture.";

    private static JavaClasses fixture(final String... packages) {
        String[] names = new String[packages.length];
        for (int i = 0; i < packages.length; i++) {
            names[i] = packages[i].startsWith("com.") ? packages[i] : FIXTURE + packages[i];
        }
        return new ClassFileImporter().importPackages(names);
    }

    private static EvaluationResult evaluate(final ArchRule rule, final String... packages) {
        return rule.evaluate(fixture(packages));
    }

    @Test
    @DisplayName("Two packages that use each other are a cycle")
    void cycleBetweenTwoPackagesIsReported() {
        EvaluationResult result = evaluate(ArchitectureRules.NO_PACKAGE_CYCLES, "cycles.bad");
        assertThat(result.hasViolation()).isTrue();
        assertThat(result.getFailureReport().toString())
            .contains(FIXTURE + "cycles.bad.a").contains(FIXTURE + "cycles.bad.b");
    }

    @Test
    @DisplayName("Packages that depend one way only are no cycle")
    void oneWayDependencyIsNoCycle() {
        assertThat(evaluate(ArchitectureRules.NO_PACKAGE_CYCLES, "cycles.good").hasViolation()).isFalse();
    }

    @Test
    @DisplayName("A class outside the SolisCode packages is in no slice")
    void classOutsideSolisCodeIsInNoSlice() {
        JavaClasses classes = new ClassFileImporter().importClasses(String.class, Integer.class);
        assertThatThrownBy(() -> ArchitectureRules.NO_PACKAGE_CYCLES.check(classes))
            .isInstanceOf(AssertionError.class)
            .hasMessageContaining("failed to check any classes");
    }

    @Test
    @DisplayName("System.out read through a variable is reported")
    void standardStreamThroughVariableIsReported() {
        EvaluationResult result = evaluate(ArchitectureRules.NO_STANDARD_STREAMS, "streams.bad");
        assertThat(result.getFailureReport().toString()).contains("Printer").contains("java.lang.System.out");
    }

    @Test
    @DisplayName("A stream that is passed in is no standard stream")
    void givenStreamIsAllowed() {
        assertThat(evaluate(ArchitectureRules.NO_STANDARD_STREAMS, "streams.good").hasViolation()).isFalse();
    }

    @Test
    @DisplayName("java.util.logging is reported")
    void javaUtilLoggingIsReported() {
        EvaluationResult result = evaluate(ArchitectureRules.NO_JAVA_UTIL_LOGGING, "logging.bad");
        assertThat(result.getFailureReport().toString()).contains("Logs").contains("java.util.logging");
    }

    @Test
    @DisplayName("A generic exception thrown is reported")
    void genericExceptionIsReported() {
        EvaluationResult result = evaluate(ArchitectureRules.NO_GENERIC_EXCEPTIONS, "exceptions.bad");
        assertThat(result.getFailureReport().toString()).contains("Thrower").contains("RuntimeException");
    }

    @Test
    @DisplayName("A field annotated @Inject is reported")
    void fieldInjectionIsReported() {
        EvaluationResult result = evaluate(ArchitectureRules.NO_FIELD_INJECTION, "injection.bad");
        assertThat(result.getFailureReport().toString()).contains("Injected.name");
    }

    @Test
    @DisplayName("Joda-Time is reported")
    void jodaTimeIsReported() {
        EvaluationResult result = evaluate(ArchitectureRules.NO_JODA_TIME, "joda.bad");
        assertThat(result.getFailureReport().toString()).contains("Dates").contains("org.joda.time");
    }

    @Test
    @DisplayName("A class that keeps the general coding rules passes each of them")
    void cleanClassPassesGeneralCodingRules() {
        JavaClasses classes = fixture("clean", "cycles.good");
        for (final ArchRule rule : new ArchRule[] {ArchitectureRules.NO_STANDARD_STREAMS,
            ArchitectureRules.NO_JAVA_UTIL_LOGGING, ArchitectureRules.NO_GENERIC_EXCEPTIONS,
            ArchitectureRules.NO_FIELD_INJECTION, ArchitectureRules.NO_JODA_TIME}) {
            assertThat(rule.evaluate(classes).hasViolation()).as(rule.getDescription()).isFalse();
        }
    }

    @Test
    @DisplayName("A class with no field is checked for field injection, and passes")
    void classWithoutFieldsPassesFieldInjection() {
        assertThat(evaluate(ArchitectureRules.NO_FIELD_INJECTION, "cycles.good").hasViolation()).isFalse();
    }

    @Test
    @DisplayName("An internal package is used from its own tree only")
    void internalPackageUsedFromOutsideIsReported() {
        EvaluationResult result = evaluate(ArchitectureRules.NO_INTERNAL_USE_FROM_OUTSIDE, "access");
        String report = result.getFailureReport().toString();
        assertThat(report).contains("Outsider").doesNotContain("Owner.").doesNotContain("Sub.");
        assertThat(result.getFailureReport().getDetails()).hasSize(2);
    }

    @Test
    @DisplayName("A module with no internal package passes the internal rule")
    void noInternalPackagePasses() {
        assertThat(evaluate(ArchitectureRules.NO_INTERNAL_USE_FROM_OUTSIDE, "clean").hasViolation()).isFalse();
    }

    @Test
    @DisplayName("The tree that holds an internal package is the name before its internal part")
    void internalOwnerIsThePackageBeforeInternal() {
        assertThat(ArchitectureRules.internalOwner("a.b.internal.c")).isEqualTo("a.b");
        assertThat(ArchitectureRules.internalOwner("a.b.internal")).isEqualTo("a.b");
        assertThat(ArchitectureRules.internalOwner("a.b.c")).isEmpty();
        assertThat(ArchitectureRules.internalOwner("internal.c")).isEmpty();
        assertThat(ArchitectureRules.internalOwner("a.internals.b")).isEmpty();
    }

    @Test
    @DisplayName("Main code that uses the test frameworks or a test class is reported")
    void testCodeInMainIsReported() {
        EvaluationResult result = evaluate(ArchitectureRules.NO_TEST_CODE_IN_MAIN, "testcode.bad");
        String report = result.getFailureReport().toString();
        assertThat(report).contains("org.assertj").contains("org.junit").contains("org.mockito")
            .contains("is a test class");
    }

    @Test
    @DisplayName("Main code that uses the JDK alone passes the test-code rule")
    void jdkOnlyPassesTestCode() {
        assertThat(evaluate(ArchitectureRules.NO_TEST_CODE_IN_MAIN, "testcode.good").hasViolation()).isFalse();
    }

    @Test
    @DisplayName("A test package may use JUnit, and may not use a test class")
    void testPackageMayUseFrameworksNotTestClasses() {
        EvaluationResult result = evaluate(ArchitectureRules.NO_TEST_CODE_IN_MAIN,
            "com.soliscode.architecture.test.fixture");
        String report = result.getFailureReport().toString();
        assertThat(report).doesNotContain("org.junit");
        assertThat(result.getFailureReport().getDetails()).isNotEmpty()
            .allSatisfy(detail -> assertThat(detail).contains("SupportUsingTestClass.clean()"));
    }

    @Test
    @DisplayName("Every rule fails on no classes")
    void everyRuleFailsOnNoClasses() {
        JavaClasses none = new ClassFileImporter().importClasses(String.class);
        for (final ArchRule rule : new ArchRule[] {ArchitectureRules.NO_PACKAGE_CYCLES,
            ArchitectureRules.NO_STANDARD_STREAMS, ArchitectureRules.NO_JAVA_UTIL_LOGGING,
            ArchitectureRules.NO_GENERIC_EXCEPTIONS, ArchitectureRules.NO_FIELD_INJECTION,
            ArchitectureRules.NO_JODA_TIME, ArchitectureRules.NO_INTERNAL_USE_FROM_OUTSIDE,
            ArchitectureRules.NO_TEST_CODE_IN_MAIN}) {
            assertThatThrownBy(() -> rule.check(none)).as(rule.getDescription())
                .hasMessageContaining("failed to check any classes");
        }
    }
}
