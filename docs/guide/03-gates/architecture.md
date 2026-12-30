# Architecture

This page helps you fix a build that failed on one of the shared architecture rules, and add architecture rules of your own.

**Since 0.1.9:** the architecture gate is new. A library on 0.1.8 or earlier does not have it.

## What it checks

Eight rules that every SolisCode library keeps, written with [ArchUnit](https://www.archunit.org/), a library that reads compiled classes and checks how they depend on each other. The [parent](../09-glossary.md#parent) runs them on the main classes of each module with `src/main/java`:

| Rule | It fails on | How to fix it |
|------|-------------|---------------|
| `noPackageCycles` | Two packages that depend on each other, directly or through others | Move the class that closes the loop, or put what both need in a third package that depends on neither |
| `noStandardStreams` | `System.out` or `System.err` used in any way, even `PrintStream out = System.out`; `printStackTrace()` with no argument; or Java 25's `IO.println` and the rest of `java.lang.IO` | Use `System.Logger` (`System.getLogger(…)`) or the logging API your library already uses, or take the stream as a parameter |
| `noJavaUtilLogging` | Any use of `java.util.logging` | Use `System.Logger`, or the logging API your library already uses |
| `noGenericExceptions` | `new Throwable(…)`, `new Exception(…)` or `new RuntimeException(…)`: creating one, thrown or not. A `throws Exception` clause, and rethrowing a caught exception, are fine | Create a specific exception, such as `IllegalArgumentException`, or one of your own |
| `noFieldInjection` | A field annotated `@Inject`, `@Autowired`, `@Value` or `@Resource` | Take the value in the constructor |
| `noJodaTime` | Any use of Joda-Time (`org.joda.time`). **Since 0.1.19:** the [enforcer](enforcer.md#a-banned-artifact) refuses the `joda-time` artifact first; this rule still catches the classes arriving another way | Use `java.time` |
| `noInternalUseFromOutside` | A class that uses a package named `internal` from outside the package that holds it: `com.soliscode.a.internal` may be used from `com.soliscode.a` and its subpackages only. A dependency's or the JDK's internal package counts too (`jdk.internal`) | Use the public API of `com.soliscode.a`, or move your class into that package tree; for a dependency, use its public API |
| `noTestCodeInMain` | Main code that uses JUnit, AssertJ, Mockito or a class compiled from test sources (another module's test jar) | Move the code to `src/test/java`, or, for a test library, into a test package (below) |

A failure message ends with the rule's reason, such as `(soliscode-parent's user guide, the architecture gate, "internal packages")`: the quoted name is the rule's row in this table ("internal packages" is `noInternalUseFromOutside`, "main code apart from tests" is `noTestCodeInMain`).

The rules check only:

- **Your module's own main classes.** Not your tests, which may print, throw `Exception` and use JUnit. Not the classes of the libraries you depend on.
- **Classes in the SolisCode packages**, `com.soliscode` and `org.soliscode`. A module with main code and no class there fails the gate: put your code in one of them.
- **Hand-written code.** Classes in a package with a part named `generated`, `artiogen` or `jmh_generated` are left out, as the [coverage gate](coverage.md#generated-code-is-not-counted) leaves them out. Don't put code you write in such a package.

**A test library** (a library of test support, such as soliscode-test) keeps that code in a test package: one whose part after `com.soliscode` or `org.soliscode`, or the part after that, is `test`. Examples are `com.soliscode.test.assertions` and `com.soliscode.quant.test`. Classes there may use JUnit, AssertJ and Mockito. Every other rule still checks them, and so does the test-class half of `noTestCodeInMain`. Keep only test support in a test package.

No rule can be turned off for one class or one module, and no finding can be recorded and kept, so you fix each one in the code.

## When it runs

At `prepare-package`, after your own tests have passed and before the jar is made, in an execution of its own, `soliscode-architecture`. So `mvn test` runs your tests and not the rules; `mvn package`, `mvn verify` and `mvn install` run both.

From a library that keeps every rule (the `passing` [child project](../09-glossary.md#child-project)), built on `main`, not yet released:

```text
[INFO] --- surefire:3.6.1:test (soliscode-architecture) @ passing ---
[WARNING]  Parameter 'skipExec' (user property 'maven.test.skip.exec') is deprecated: use skipTests instead
[INFO] Using auto detected provider org.apache.maven.surefire.junitplatform.JUnitPlatformProvider
[INFO]
[INFO] -------------------------------------------------------
[INFO]  T E S T S
[INFO] -------------------------------------------------------
[INFO] ---com.soliscode.architecture.SolisCodeArchitectureTest - 0.408 s
[INFO]    +-- [OK] noPackageCycles - 0.397 s
[INFO]    +-- [OK] noStandardStreams - 0.002 s
[INFO]    +-- [OK] noJavaUtilLogging - 0.001 s
[INFO]    +-- [OK] noFieldInjection - 0 s
[INFO]    +-- [OK] noJodaTime - 0 s
[INFO]    +-- [OK] noTestCodeInMain - 0.001 s
[INFO]    +-- [OK] noGenericExceptions - 0 s
[INFO]    '-- [OK] noInternalUseFromOutside - 0.001 s
```

The `skipExec` warning is the parent's: it sets that deprecated switch in the gate's execution, so that `-Dmaven.test.skip.exec` cannot skip the rules. You can ignore it.

Your own `-Dtest=…`, `-Dgroups=…` and `-DexcludedGroups=…` filter only your own tests: the shared rules always run in full. `-DskipTests` skips them with your tests. Don't use it in a build that is meant to check your code.

## What a failure looks like

From a library with one finding for each of five rules (the `architecture-coding-finding` [child project](../09-glossary.md#child-project)):

```text
[INFO] ---com.soliscode.architecture.SolisCodeArchitectureTest - 0.334 s
[INFO]    +-- [OK] noPackageCycles - 0.318 s
[INFO]    +-- [XX] noStandardStreams - 0.004 s
[INFO]    +-- [XX] noJavaUtilLogging - 0.002 s
[INFO]    +-- [XX] noFieldInjection - 0.002 s
[INFO]    +-- [XX] noJodaTime - 0.001 s
[INFO]    +-- [OK] noTestCodeInMain - 0.001 s
[INFO]    +-- [XX] noGenericExceptions - 0.002 s
[INFO]    '-- [OK] noInternalUseFromOutside - 0 s
[INFO]
[INFO] Results:
[INFO]
[ERROR] Failures:
…
[ERROR]   SolisCodeArchitectureTest.noJavaUtilLogging:55 Architecture Violation [Priority: MEDIUM] - Rule 'no classes that classes in the SolisCode packages should depend on classes that reside in a package 'java.util.logging..', because it is a rule of every SolisCode library (soliscode-parent's user guide, the architecture gate, "no java.util.logging")' was violated (3 times):
Field <com.soliscode.it.Logs.LOG> has type <java.util.logging.Logger> in (Logs.java:0)
Method <com.soliscode.it.Logs.log(java.lang.String)> calls method <java.util.logging.Logger.info(java.lang.String)> in (Logs.java:21)
Static Initializer <com.soliscode.it.Logs.<clinit>()> calls method <java.util.logging.Logger.getLogger(java.lang.String)> in (Logs.java:13)
…
[ERROR]   SolisCodeArchitectureTest.noStandardStreams:45 Architecture Violation [Priority: MEDIUM] - Rule 'no classes that classes in the SolisCode packages should access standard streams, because it is a rule of every SolisCode library (soliscode-parent's user guide, the architecture gate, "no standard streams")' was violated (1 times):
Method <com.soliscode.it.Report.print(java.lang.String)> gets field <java.lang.System.out> in (Report.java:19)
[INFO]
[ERROR] Tests run: 8, Failures: 5, Errors: 0, Skipped: 0
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-surefire-plugin:3.6.1:test (soliscode-architecture) on project architecture-coding-finding: There are test failures.
```

`[XX]` marks each rule that failed. Under `Failures:`, each one gives the rule, how many times it was broken, and one line per place: the class, the member, and the source file and line. A line number of `0` means the member's declaration, such as a field's type or a method's return type.

The full message is also in `target/surefire-reports/`, in the file for `SolisCodeArchitectureTest`.

## Adding rules of your own

Rules that only your library has, such as its layers, are ordinary tests in `src/test/java`. Add ArchUnit as two test dependencies, with no version (the parent manages them).

On 1.1.0 and earlier, name one instead, `archunit-junit5`. **From the next release:** it is these two, since `archunit-junit5` holds no classes and the [dependency analysis](dependency-analysis.md) reports it as unused:

```xml
<dependency>
  <groupId>com.tngtech.archunit</groupId>
  <artifactId>archunit</artifactId>
  <scope>test</scope>
</dependency>
<dependency>
  <groupId>com.tngtech.archunit</groupId>
  <artifactId>archunit-junit5-api</artifactId>
  <scope>test</scope>
</dependency>
```

The parent brings the engine that runs the rules, in a module with `src/main/java`. In a module with tests alone, name `archunit-junit5` as well, and list it in [`usedDependencies`](dependency-analysis.md#a-library-that-only-looks-unused). Without it nothing runs your rules.

Then write a test class (from the `architecture-own-rule` [child project](../09-glossary.md#child-project)):

```java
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
```

They run with your other tests, before the shared rules. `ImportOption.DoNotIncludeTests` leaves your test classes out, as the shared rules do. When your rule fails, the build fails in your tests, with your rule's message:

```text
[ERROR] Failures:
[ERROR]   OwnArchitectureTest.API_APART_FROM_IMPL Architecture Violation [Priority: MEDIUM] - Rule 'no classes that reside in a package '..api..' should depend on classes that reside in a package '..impl..', because this library's api is apart from its implementation' was violated (2 times):
Static Initializer <com.soliscode.it.api.Greeting.<clinit>()> calls constructor <com.soliscode.it.impl.Greeter.<init>()> in (Greeting.java:14)
Static Initializer <com.soliscode.it.api.Greeting.<clinit>()> calls method <com.soliscode.it.impl.Greeter.word()> in (Greeting.java:14)
[INFO]
[ERROR] Tests run: 2, Failures: 1, Errors: 0, Skipped: 0
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-surefire-plugin:3.6.1:test (default-test) on project architecture-own-rule-finding: There are test failures.
```

It fails in `default-test`, your tests, so the shared rules do not run in that build.

Your rules may also use the shared ones as building blocks. The rules jar is already on your tests' class path, from the parent: don't declare it. `com.soliscode.architecture.ArchitectureRules` holds each shared rule as a constant (`NO_PACKAGE_CYCLES`, `NO_STANDARD_STREAMS` and the rest), and the predicates they use, such as `SOLISCODE_CLASSES` and `TEST_PACKAGES`.

You may freeze your own rules, with ArchUnit's `FreezingArchRule`, and configure ArchUnit for them in `src/test/resources/archunit.properties`. The shared rules never see that file: they run with neither your test classes nor your main classes on their class path.

## What you cannot change

- **ArchUnit configuration in a dependency, or in the tests' JVM.** The gate fails when it finds, on its class path, an `archunit.properties`, an `archunit_ignore_patterns.txt` (which would hide findings) or a JUnit Platform extension that could drop rules. It also fails on a system property whose name starts `archunit.`. Its message names what it found. Keep ArchUnit configuration in your own `src/test/resources`.
- **The gate's execution and versions.** The [gate guard](../09-glossary.md#gate-guard) fails your build at `validate` if you change Surefire's version or plugin dependencies, the `soliscode-architecture` execution, the version of the rules jar, or ArchUnit's version (`archunit.version`). Surefire settings for your own tests, at plugin level, are fine, except those [Ground rules](../07-ground-rules.md#dont-narrow-what-a-gate-checks) lists: the gate's execution sets its own.
- **slf4j.** ArchUnit brings `slf4j-api` 2.0.19 into your test dependencies. If you use another version, manage it in your POM, or the [enforcer](enforcer.md) fails on two versions of it.

`-P '!architecture'` would turn the gate's profile off, and is on the list of what never to do ([Ground rules](../07-ground-rules.md)).

## See also

- [The gates](README.md)
- [Coverage](coverage.md): the same generated packages are left out.
- [build-and-test.md, "Architecture"](../../design/reference/build-and-test.md#architecture): how the gate runs, every setting the parent fixes, and what each child had to fix.
