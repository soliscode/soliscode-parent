/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture;

import java.util.regex.Pattern;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.GeneralCodingRules;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.conditions.ArchConditions.never;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * The architecture rules every SolisCode library keeps, which the parent's architecture gate runs on each module's
 * main classes, and the building blocks a library's own rules may use.
 *
 * <p>Each rule checks the classes in the SolisCode packages ({@code com.soliscode} and {@code org.soliscode}), and
 * fails if there are none: none of them allows an empty {@code should}.
 */
public final class ArchitectureRules {

    /** The packages every rule checks: the SolisCode packages, under both prefixes the libraries use. */
    public static final DescribedPredicate<JavaClass> SOLISCODE_CLASSES =
        resideInAnyPackage("com.soliscode..", "org.soliscode..").as("classes in the SolisCode packages");

    /** The test frameworks, which main code does not use. */
    public static final DescribedPredicate<JavaClass> TEST_FRAMEWORKS =
        resideInAnyPackage("org.junit..", "org.assertj..", "org.mockito..").as("JUnit, AssertJ or Mockito");

    /**
     * Test classes: classes compiled from a module's test sources, found in a {@code test-classes} directory or a
     * test jar ({@code -tests.jar}), as another module's test classes are when it is a dependency.
     */
    public static final DescribedPredicate<JavaClass> TEST_CLASSES =
        DescribedPredicate.describe("test classes", ArchitectureRules::isTestClass);

    /** No cycles between packages: each package is a slice, and no two depend on each other, even through others. */
    public static final ArchRule NO_PACKAGE_CYCLES = slices()
        .assignedFrom(new PackageSlices())
        .should().beFreeOfCycles()
        .because(reason("no package cycles"))
        .allowEmptyShould(false);

    /** No use of {@code System.out} or {@code System.err}, nor of {@code Throwable.printStackTrace()}. */
    public static final ArchRule NO_STANDARD_STREAMS = noClasses().that(SOLISCODE_CLASSES)
        .should(GeneralCodingRules.ACCESS_STANDARD_STREAMS)
        .because(reason("no standard streams"))
        .allowEmptyShould(false);

    /**
     * No use of {@code java.util.logging}: no dependency on any of its classes. ArchUnit's own
     * {@code USE_JAVA_UTIL_LOGGING} sees only a field of its types set, not a call such as {@code Logger.getLogger}.
     */
    public static final ArchRule NO_JAVA_UTIL_LOGGING = noClasses().that(SOLISCODE_CLASSES)
        .should().dependOnClassesThat().resideInAPackage("java.util.logging..")
        .because(reason("no java.util.logging"))
        .allowEmptyShould(false);

    /** No {@code Throwable}, {@code Exception} or {@code RuntimeException} thrown: a specific exception says more. */
    public static final ArchRule NO_GENERIC_EXCEPTIONS = noClasses().that(SOLISCODE_CLASSES)
        .should(GeneralCodingRules.THROW_GENERIC_EXCEPTIONS)
        .because(reason("no generic exceptions"))
        .allowEmptyShould(false);

    /** No field injection: a field annotated {@code @Inject}, {@code @Autowired} or {@code @Resource}. */
    public static final ArchRule NO_FIELD_INJECTION = classes().that(SOLISCODE_CLASSES)
        .should(new NoFieldInjection())
        .because(reason("no field injection"))
        .allowEmptyShould(false);

    /** No use of Joda-Time: {@code java.time} replaces it. */
    public static final ArchRule NO_JODA_TIME = noClasses().that(SOLISCODE_CLASSES)
        .should(GeneralCodingRules.USE_JODATIME)
        .because(reason("no Joda-Time"))
        .allowEmptyShould(false);

    /**
     * An {@code internal} package is used only from within the package tree that holds it: a class in
     * {@code a.b.internal.c} only from {@code a.b} and its subpackages.
     */
    public static final ArchRule NO_INTERNAL_USE_FROM_OUTSIDE = classes().that(SOLISCODE_CLASSES)
        .should(new UseInternalPackagesOfOwnTreeOnly())
        .because(reason("internal packages"))
        .allowEmptyShould(false);

    /**
     * Test packages: a package whose part after {@code com.soliscode} or {@code org.soliscode}, or whose second part
     * after it, is {@code test}, such as {@code com.soliscode.test} or {@code com.soliscode.quant.test}. A test
     * library's support code lives there, and may use the test frameworks.
     */
    public static final DescribedPredicate<JavaClass> TEST_PACKAGES = resideInAnyPackage(
        "com.soliscode.test..", "com.soliscode.*.test..", "org.soliscode.test..", "org.soliscode.*.test..")
        .as("classes in a test package");

    /**
     * Main classes depend on no test classes, and, outside a test package ({@link #TEST_PACKAGES}), not on JUnit,
     * AssertJ or Mockito.
     */
    public static final ArchRule NO_TEST_CODE_IN_MAIN = classes().that(SOLISCODE_CLASSES)
        .should(new KeepTestCodeOut())
        .because(reason("main code apart from tests"))
        .allowEmptyShould(false);

    private static final Pattern TEST_LOCATION = Pattern.compile(".*(/test-classes/|-tests\\.jar!/).*");

    private static final String INTERNAL = "internal";

    private ArchitectureRules() {
    }

    private static String reason(final String section) {
        return "it is a rule of every SolisCode library (soliscode-parent's user guide, the architecture gate, \""
            + section + "\")";
    }

    private static boolean isTestClass(final JavaClass javaClass) {
        return javaClass.getSource()
            .map(source -> TEST_LOCATION.matcher(source.getUri().toString()).matches())
            .orElse(false);
    }

    /**
     * The package tree that holds an {@code internal} package: the part of the name before its first
     * {@code internal} part, or an empty string if it has none.
     *
     * @param packageName a package's name
     * @return the name of the package that holds its {@code internal} part, or {@code ""}
     */
    static String internalOwner(final String packageName) {
        String[] parts = packageName.split("\\.", -1);
        StringBuilder owner = new StringBuilder();
        for (final String part : parts) {
            if (INTERNAL.equals(part)) {
                return owner.toString();
            }
            if (owner.length() > 0) {
                owner.append('.');
            }
            owner.append(part);
        }
        return "";
    }

    private static boolean isInTree(final String packageName, final String tree) {
        return packageName.equals(tree) || packageName.startsWith(tree + ".");
    }

    /** Each SolisCode package is a slice of its own; other classes are in none. */
    private static final class PackageSlices implements SliceAssignment {

        @Override
        public SliceIdentifier getIdentifierOf(final JavaClass javaClass) {
            return SOLISCODE_CLASSES.test(javaClass)
                ? SliceIdentifier.of(javaClass.getPackageName())
                : SliceIdentifier.ignore();
        }

        @Override
        public String getDescription() {
            return "the SolisCode packages";
        }
    }

    /** No field of the class is annotated for injection, by ArchUnit's own list of injection annotations. */
    private static final class NoFieldInjection extends ArchCondition<JavaClass> {

        private final ArchCondition<JavaField> notInjected =
            never(GeneralCodingRules.BE_ANNOTATED_WITH_AN_INJECTION_ANNOTATION);

        NoFieldInjection() {
            super("not use field injection");
        }

        @Override
        public void check(final JavaClass javaClass, final ConditionEvents events) {
            for (final JavaField field : javaClass.getFields()) {
                notInjected.check(field, events);
            }
        }
    }

    /** No dependency on a test class, and none on a test framework outside a test package. */
    private static final class KeepTestCodeOut extends ArchCondition<JavaClass> {

        KeepTestCodeOut() {
            super("depend on no test classes, and outside a test package not on JUnit, AssertJ or Mockito");
        }

        @Override
        public void check(final JavaClass javaClass, final ConditionEvents events) {
            boolean testPackage = TEST_PACKAGES.test(javaClass);
            for (final Dependency dependency : javaClass.getDirectDependenciesFromSelf()) {
                JavaClass target = dependency.getTargetClass().getBaseComponentType();
                if (TEST_CLASSES.test(target)) {
                    events.add(SimpleConditionEvent.violated(dependency,
                        dependency.getDescription() + ", and " + target.getName() + " is a test class"));
                } else if (!testPackage && TEST_FRAMEWORKS.test(target)) {
                    events.add(SimpleConditionEvent.violated(dependency,
                        dependency.getDescription() + ", and " + target.getName() + " is in a test framework"));
                }
            }
        }
    }

    /** Every dependency on an {@code internal} package comes from within the tree that holds it. */
    private static final class UseInternalPackagesOfOwnTreeOnly extends ArchCondition<JavaClass> {

        UseInternalPackagesOfOwnTreeOnly() {
            super("use only the internal packages of their own package tree");
        }

        @Override
        public void check(final JavaClass javaClass, final ConditionEvents events) {
            String origin = javaClass.getPackageName();
            for (final Dependency dependency : javaClass.getDirectDependenciesFromSelf()) {
                String target = dependency.getTargetClass().getBaseComponentType().getPackageName();
                String owner = internalOwner(target);
                if (!owner.isEmpty() && !isInTree(origin, owner)) {
                    events.add(SimpleConditionEvent.violated(dependency, dependency.getDescription()
                        + ", and " + target + " is internal to " + owner));
                }
            }
        }
    }
}
