# Troubleshooting

This page helps you fix a build that failed: find the message, then its cause and its fix.

## Find the message

Look for the first `[ERROR] Failed to execute goal` line near the end of the output. It names the plugin and the step that failed. Then find the entry below.

| The `[ERROR]` line names | When it runs | Entries |
|--------------------------|--------------|---------|
| `maven-enforcer-plugin … (soliscode-enforcer)` (`enforce` on 0.1.3 and earlier) | `validate` | [Wrong JDK or Maven](#the-jdk-or-maven-is-too-old), [convergence](#dependency-convergence-error), [system scope](#a-system-scope-dependency-is-not-allowed); a class in two jars (Rule 4, `BanDuplicateClasses`) is on [The enforcer](03-gates/enforcer.md). **Since 0.1.19:** so are [a version older than a dependency needs](03-gates/enforcer.md#a-dependency-older-than-another-one-needs) (Rule 5), [a version range](03-gates/enforcer.md#a-version-range) (Rule 6) and [a banned artifact](03-gates/enforcer.md#a-banned-artifact) (Rules 7 to 11) |
| `maven-enforcer-plugin … (soliscode-coverage-minimum)` (`enforce-coverage-minimum` on 0.1.3 and earlier) | `validate` | [No coverage minimum](#jacocominimumcoverage-is-not-set) |
| `maven-enforcer-plugin … (soliscode-mutation-minimum)` | `validate` | **Since 1.2.0:** set `mutation.minimum.score` in the module ([Mutation](03-gates/mutation.md#setting-the-minimum)) |
| `maven-enforcer-plugin … (soliscode-api-baseline)` | `validate` | **Since 1.2.0:** set `soliscode.api.baseline` in the module, or correct it ([API compatibility](03-gates/api-compatibility.md#setting-the-release-to-compare-with)) |
| `maven-enforcer-plugin … (soliscode-guard-fuzz)` | `validate` | **Since 1.2.0:** add `soliscode-iterate` to `-P` ([Property tests](04-everyday-work.md#property-tests)) |
| `maven-enforcer-plugin … (soliscode-guard…)` | `validate` | [A gate was changed by your POM](#a-gate-was-changed-by-your-pom) |
| `maven-checkstyle-plugin` | `validate` | [Checkstyle](#a-checkstyle-finding), [test method names](#a-test-method-name-is-refused), [a method too complex or too long](#a-method-is-too-complex-or-too-long), `no viable alternative at input 'module'` ([module-info.java](03-gates/checkstyle.md#module-infojava)) |
| `license-maven-plugin` | `validate` | [Licence refused](#a-licence-is-refused), [no licence](#a-dependency-names-no-licence); **since 0.1.19**, [strong copyleft in what you ship](#a-shipped-dependency-is-under-strong-copyleft), when the line names `(soliscode-license-shipped)` |
| `Non-resolvable parent POM`, naming `com.soliscode:soliscode-parent` | before anything runs | [The parent cannot be found](#the-parent-cannot-be-found) |
| `Could not resolve dependencies` | `validate` | [`mvn validate` in several modules](#mvn-validate-cannot-resolve-a-sibling-module) |
| `maven-compiler-plugin … (default-compile)` | `compile` | [IllegalAccessError](#illegalaccesserror-while-compiling), [ErrorProne](#-werror-warnings-found), [NullAway](#a-nullaway-error) |
| `maven-surefire-plugin … (default-test)` | `test` | [A test fails](#there-are-test-failures) |
| `maven-surefire-plugin … (soliscode-architecture)` | `prepare-package` | **Since 0.1.9:** [An architecture rule is broken](#an-architecture-rule-is-broken), [no class to check](#an-architecture-rule-failed-to-check-any-classes), [the gate cannot check this module](#the-architecture-gate-cannot-check-this-module) |
| `maven-javadoc-plugin` | `verify` | [No comment](#javadoc-warning-no-comment), `@inheritDoc used but … does not override` ([a module named in its jar's manifest](03-gates/javadoc.md#a-module-named-in-its-jars-manifest)) |
| `jacoco-maven-plugin … (soliscode-coverage-check)` (`check` on 0.1.3 and earlier) | `verify` | [Coverage below the minimum](#coverage-checks-have-not-been-met), **Since 0.1.9:** [a method misses too much complexity](#a-method-misses-too-much-complexity) |
| `maven-dependency-plugin … (soliscode-dependency-analysis)` | `verify` | **Since 1.2.0:** `Dependency problems found` ([Dependency analysis](03-gates/dependency-analysis.md#how-to-fix-it)) |
| `spotbugs-maven-plugin … (soliscode-spotbugs)` | `verify` | **Since 1.2.0:** `failed with <n> bugs` ([SpotBugs](03-gates/spotbugs.md#how-to-fix-it)) |
| `japicmp-maven-plugin … (soliscode-api-compatibility)` | `verify` | **Since 1.2.0:** `There is at least one incompatibility` ([API compatibility](03-gates/api-compatibility.md#how-to-fix-it)); `could not be resolved`: `soliscode.api.baseline` names a version that is not on Maven Central, or not yet ([Moving it](03-gates/api-compatibility.md#setting-the-release-to-compare-with)), or the build is offline |
| `mutastic-maven-plugin … (soliscode-mutation)` | `verify` | **Since 1.2.0:** `the mutation score is below the threshold` ([Mutation](03-gates/mutation.md#how-to-fix-it)); `mutastic run stopped` ([a test it cannot run](03-gates/mutation.md#a-test-the-tool-cannot-run), or no `main` or `master` branch to [compare with](03-gates/mutation.md#what-each-build-measures), or [a path with a space](03-gates/mutation.md#a-path-with-a-space)) |
| No such line, but one that starts `checks.sh:` | outside Maven | **Since 1.2.0:** a check your library copied: [which one](03-gates/README.md#the-checks-you-copy) |
| Anything else | | The gate's page in [The gates](03-gates/README.md) |

**Since 0.1.4:** the executions have new names. On 0.1.3 and earlier the `[ERROR]` line shows `(enforce)` for `(soliscode-enforcer)`, `(enforce-coverage-minimum)` for `(soliscode-coverage-minimum)`, `(validate)` for `(soliscode-checkstyle)`, `(license)` for `(soliscode-license)`, `(javadoc)` for `(soliscode-javadoc)` and `(check)` for `(soliscode-coverage-check)`. The samples below that were built before 0.1.4 show the old names.

The samples are real. Most come from the parent's [child projects](09-glossary.md#child-project), small libraries that exist to show each [gate](09-glossary.md#gate) fail; the rest from a trial library broken on purpose.

## The parent cannot be found

Maven stops before any gate runs, with `Non-resolvable parent POM` and the parent's coordinates, `com.soliscode:soliscode-parent` and the version in your `<parent>`.

**Cause.** The version is not in your local repository, and Maven could not get it anywhere else. Maven downloads the parent from [Maven Central](09-glossary.md#maven-central), so the cause is one of these: the build ran offline (`-o`) before the parent was downloaded; your Maven settings send every download to a mirror that does not have Central's artifacts; or the version is not on Central: a typo in the version, a release not yet published, or the [snapshot](09-glossary.md#snapshot), which never is. Check the version against [`RELEASES.md`](../../RELEASES.md), and build once with the network. If Maven says the failure was cached in your local repository, build once with `-U`, which makes it ask Central again.

On 0.1.19 or earlier, the cause is different: a 0.1.N release is not on Central, and is only ever in a local repository. It was installed on the machine where it was made, and on yours only if someone installed it there. Install it on your machine ([Installing a release on another machine](08-maintainers.md#installing-a-release-on-another-machine)), or move to 1.1.0 ([Moving from 0.1.19 to 1.1.0](05-new-release.md#moving-from-0119-to-110)).

## The JDK or Maven is too old

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (enforce) on project soliscode-greeter: 
[ERROR] Rule 0: org.apache.maven.enforcer.rules.version.RequireJavaVersion failed with message:
[ERROR] Detected JDK …/openjdk-24.0.1/Contents/Home is version 24.0.1 which is not in the allowed range [25,).
```

**Cause.** Maven ran on a JDK older than 25: here `JAVA_HOME` pointed at JDK 24. Rule 1, `RequireMavenVersion`, refuses a Maven older than 3.9 the same way.

**Fix.** Set `JAVA_HOME` to a JDK 25, or put one first on your `PATH`, and use Maven 3.9 or later. `mvn -v` shows the Java and Maven the build uses. See [The enforcer](03-gates/enforcer.md).

## `jacoco.minimum.coverage` is not set

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (enforce-coverage-minimum) on project enforcer-finding: 
[ERROR] Rule 0: org.apache.maven.enforcer.rules.property.RequireProperty failed with message:
[ERROR] A module with main code sets jacoco.minimum.coverage, the line coverage its tests
[ERROR]                         must keep (docs/design/reference/build-and-test.md in soliscode-parent, "What a child adds").
```

**Cause.** A module with `src/main/java` has no `jacoco.minimum.coverage`. The parent sets no default.

**Fix.** Set it in that module's POM, as a ratio from 0 to 1:

```xml
<properties>
  <jacoco.minimum.coverage>0.80</jacoco.minimum.coverage>
</properties>
```

See [The enforcer](03-gates/enforcer.md) and [Coverage](03-gates/coverage.md).

## Dependency convergence error

```text
[ERROR] Rule 2: org.apache.maven.enforcer.rules.dependency.DependencyConvergence failed with message:
[ERROR] Failed while enforcing releasability.
[ERROR] 
[ERROR] Dependency convergence error for com.google.errorprone:error_prone_annotations:jar:2.41.0. Paths to dependency are:
[ERROR] +-com.soliscode:soliscode-greeter:jar:1.0-SNAPSHOT
[ERROR]   +-com.google.guava:guava:jar:33.5.0-jre:compile
[ERROR]     +-com.google.errorprone:error_prone_annotations:jar:2.41.0:compile
[ERROR] and
[ERROR] +-com.soliscode:soliscode-greeter:jar:1.0-SNAPSHOT
[ERROR]   +-com.github.ben-manes.caffeine:caffeine:jar:3.3.1:compile
[ERROR]     +-com.google.errorprone:error_prone_annotations:jar:2.50.0:compile
```

**Cause.** Two of your dependencies bring different versions of a third. Maven would pick one without telling you, and the other dependency may break on it. Here Guava and Caffeine each bring `error_prone_annotations`, at 2.41.0 and 2.50.0. A library the parent manages always resolves to the parent's version, so the conflict is in one it does not manage.

The trial library names Guava and Caffeine with versions of its own only to show the message; a library should not ([Everyday work](04-everyday-work.md)). A real library meets this through what its dependencies bring: a SolisCode library, or a managed library, that depends on something the parent does not manage.

**Fix.**

- If the conflict is between SolisCode libraries, name versions of them that agree: the versions each library you use was built with.
- If it is in third-party libraries, exclude the older version from the dependency that brings it, so that one version is left, and ask for the libraries to be managed in the parent ([Everyday work](04-everyday-work.md) says how). Don't set a version of your own. Here, with this exclusion on Guava, `mvn -B validate` passes:

  ```xml
  <exclusions>
    <exclusion>
      <groupId>com.google.errorprone</groupId>
      <artifactId>error_prone_annotations</artifactId>
    </exclusion>
  </exclusions>
  ```

  Remove the exclusion when you move to the release that manages the library.

To see every path, and which version Maven left out:

```bash
mvn -B dependency:tree -Dverbose
```

```text
[INFO] +- com.google.guava:guava:jar:33.5.0-jre:compile
…
[INFO] |  +- com.google.errorprone:error_prone_annotations:jar:2.41.0:compile
…
[INFO] +- com.github.ben-manes.caffeine:caffeine:jar:3.3.1:compile
…
[INFO] |  \- (com.google.errorprone:error_prone_annotations:jar:2.50.0:compile - omitted for conflict with 2.41.0)
```

See [The enforcer](03-gates/enforcer.md).

## A system-scope dependency is not allowed

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (enforce) on project system-scope-finding: 
[ERROR] Rule 3: org.apache.maven.enforcer.rules.dependency.BannedDependencies failed with message:
[ERROR] A system-scope dependency is not allowed: the licence gate cannot check it
[ERROR]                     (docs/design/reference/build-and-test.md in soliscode-parent, "Licenses"). Depend on an artifact
[ERROR]                     from a repository instead.
[ERROR] com.soliscode.it:system-scope-finding:jar:1
[ERROR]    com.soliscode.it:system-scoped:jar:1 <--- banned via the exclude/include list
```

**Cause.** A dependency has `<scope>system</scope>`, and names a jar by its path. That jar has no POM, so the licence gate cannot read its licence. The rule refuses a transitive one too.

**Fix.** Depend on the artifact from a repository instead, at a normal scope. If it is in no repository, ask the parent's maintainer. See [The enforcer](03-gates/enforcer.md) and [Licences](03-gates/licences.md).

## A gate was changed by your POM

**Since 0.1.4:** the [gate guard](09-glossary.md#gate-guard) fails the build at `validate` with this error.

**Cause.** Your library sets its own version or dependencies for a gate's plugin, a setting the parent fixes in an execution with the gate's id, or a setting that narrows a gate. Each message names the gate and what to remove. From `guard-checkstyle-finding`, which brings its own Checkstyle as a library moved from an older build might:

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (soliscode-guard-checkstyle) on project guard-checkstyle-finding: 
[ERROR] Rule 0: org.apache.maven.enforcer.rules.property.RequireProperty failed with message:
[ERROR] The Checkstyle gate's plugin version was changed: soliscode-parent sets maven-checkstyle-plugin 3.6.0, and this build has 3.3.1. Remove the version from this project's POM, its plugin entry or a property of the same name (docs/design/reference/build-and-test.md in soliscode-parent, "What a child cannot change").
[ERROR] Rule 1: org.apache.maven.enforcer.rules.property.RequireProperty failed with message:
[ERROR] The Checkstyle gate's plugin dependencies were changed: soliscode-parent gives maven-checkstyle-plugin Checkstyle 13.4.2 and soliscode-build-tools alone, and this build gives it others, or other versions. Remove the dependencies this project adds to the plugin, or their versions (docs/design/reference/build-and-test.md in soliscode-parent, "What a child cannot change").
[ERROR] Rule 2: org.apache.maven.enforcer.rules.property.RequireProperty failed with message:
[ERROR] The Checkstyle gate's execution soliscode-checkstyle was changed by this project's configuration of maven-checkstyle-plugin: soliscode-parent fixes configLocation, failsOnError, includeTestSourceDirectory, the source directories, skip, skipExec, failOnViolation and maxAllowedViolations there, and refuses includes, excludes, suppressionsLocation, suppressionsFileExpression, violationIgnore and checkstyleRules. Remove this project's setting, at plugin level or in an execution of that id (docs/design/reference/build-and-test.md in soliscode-parent, "What a child cannot change").
…
```

**Since 0.1.6:** the guard also refuses a setting the parent fixes that appears twice in a gate's execution. Your POM can do that with a second element, such as a second `<skip>`, or with `combine.children="append"` on the execution's `<configuration>`. Maven keeps both elements, and the plugin reads the last one, yours. From `guard-javadoc-repeated-finding`, which turns the Javadoc gate off with a second `<skip>true</skip>`:

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (soliscode-guard) on project guard-javadoc-repeated-finding: 
[ERROR] Rule 8: org.apache.maven.enforcer.rules.property.RequireProperty failed with message:
[ERROR] The Javadoc gate's execution soliscode-javadoc repeats a setting soliscode-parent fixes there: one of skip, show, doclint, failOnWarnings, failOnError, useStandardDocletOptions, nodeprecated, sourceFileExcludes, additionalOptions appears twice in this project's configuration. Maven keeps both elements and the plugin reads the last, so the parent's value would be lost. Remove the second element, or the combine.children="append" on the execution's configuration; to add to a list, put combine.children="append" on the list element, such as <compilerArgs combine.children="append"> (docs/design/reference/build-and-test.md in soliscode-parent, "What a child cannot change").
```

**From the next release:** the guard also refuses a setting the parent fixes that stands inside another element in a gate's execution. A plugin reads a setting only directly under `<configuration>`, so the parent's value would be lost, and the plugin's default, or a property such as `checkstyle.failOnViolation`, would decide instead. The `checkstyle` module of `guard-misplaced-finding` does it like this. `combine.self` tells Maven to drop or replace what the parent set:

```xml
<configuration>
  <failOnViolation combine.self="remove"/>
  <moved>
    <failOnViolation>true</failOnViolation>
  </moved>
</configuration>
```

Its build fails with:

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (soliscode-guard-checkstyle) on project checkstyle: 
[ERROR] Rule 4: org.apache.maven.enforcer.rules.property.RequireProperty failed with message:
[ERROR] The Checkstyle gate's execution soliscode-checkstyle has a setting soliscode-parent fixes there out of its place: one of skip, skipExec, failOnViolation, maxAllowedViolations, configLocation, failsOnError, includeTestSourceDirectory, sourceDirectories, testSourceDirectories stands inside another element in this project's configuration, where the plugin does not read it, so the parent's value would be lost. Remove this project's setting, at plugin level or in an execution of that id, and any combine.self on it or on the configuration (docs/design/reference/build-and-test.md in soliscode-parent, "What a child cannot change").
```

**From the next release:** the guard also refuses a second `error_prone_core` or `nullaway` in the `annotationProcessorPaths` of the compiler's `default-compile` execution. Maven takes the newer of two versions, so the gate could run on one the parent did not choose. The `nullaway-appended` module of `guard-error-prone-second-version-finding` adds one there:

```xml
<annotationProcessorPaths combine.children="append">
  <path>
    <groupId>com.uber.nullaway</groupId>
    <artifactId>nullaway</artifactId>
    <version>0.14.4</version>
  </path>
</annotationProcessorPaths>
```

Its build fails with:

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (soliscode-guard-error-prone) on project nullaway-appended: 
[ERROR] Rule 6: org.apache.maven.enforcer.rules.property.RequireProperty failed with message:
[ERROR] The ErrorProne gate's execution default-compile has a second entry of com.uber.nullaway:nullaway in annotationProcessorPaths, or an entry the guard cannot read: soliscode-parent sets 0.14.3 there, and Maven takes the newer of two versions, so the gate could run on one the parent did not choose. Remove this project's entry, and keep the parent's (docs/design/reference/build-and-test.md in soliscode-parent, "What a child cannot change").
```

**From the next release:** the guard also refuses these in the compiler's arguments for `default-compile`, each with a message of its own:

- a processor path (`-processorpath`, `--processor-path` or `--processor-module-path`): the compiler uses the last one it is given, so yours would replace the parent's, with its ErrorProne and NullAway;
- an argument file (`@file`): the guard can't read what is in it;
- text directly in `<compilerArgs>`: Maven reads it in place of the parent's arguments, so ErrorProne would not run.

The `text-plugin-level` module of `guard-error-prone-processor-path-finding` has the last one at plugin level, `<compilerArgs>-parameters,--processor-path=${own.processors}</compilerArgs>`, and its build fails with:

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (soliscode-guard-error-prone) on project text-plugin-level: 
[ERROR] Rule 9: org.apache.maven.enforcer.rules.property.RequireProperty failed with message:
[ERROR] The ErrorProne gate's execution default-compile has text directly in compilerArgs: Maven splits it at commas and reads it in place of the parent's arguments, so ErrorProne would not run. Remove it, at plugin level or in an execution of that id, and write each option as an <arg>, with combine.children="append" on compilerArgs in an execution of that id (docs/design/reference/build-and-test.md in soliscode-parent, "What a child cannot change").
```

**Since 1.1.0:** the guard also fails an `outputDirectory` of your own in the Javadoc gate's execution, and, as `soliscode-guard-publish`, a POM that sets `autoPublish`, `waitForPublishCompletion` or `waitUntil` for `central-publishing-maven-plugin`, or declares its own execution of it, which would let a deploy publish without stopping at the Central Portal ([Deploying to Maven Central](04-everyday-work.md#deploying-to-maven-central)).

**Fix.** Remove what the message names from your POM: the plugin's `<version>` (or the property, such as `maven-checkstyle-plugin.version`), its `<dependencies>`, the setting at plugin level or in an execution with the gate's id, or the property. To run extra checks of your own, add an execution with an id of your own, with everything it needs inside it ([Ground rules](07-ground-rules.md#dont-configure-a-gates-plugin-yourself)). If you need the gate itself changed, ask for it ([Ground rules](07-ground-rules.md#asking-for-a-change)).

**Since 0.1.6:** for a repeated setting, remove the second element. If `combine.children="append"` is on `<configuration>`, remove it, or put it on the list you add to (`<compilerArgs combine.children="append">`).

**From the next release:** for a setting out of its place, remove both the element that holds it (`<moved>` above) and the `combine.self`, on the setting or on `<configuration>`. For a second `error_prone_core` or `nullaway`, remove your entry and keep the parent's.

**From the next release:** for a processor path, remove the argument, at plugin level too, and add your annotation processor to `annotationProcessorPaths`, appended ([Ground rules](07-ground-rules.md#dont-configure-a-gates-plugin-yourself) shows how). For an argument file or text in `<compilerArgs>`, remove it, at plugin level too, and write each option as an `<arg>`, appended, in the compiler's `default-compile` execution. Where there was text, ErrorProne did not run before, so fix what it now finds. An argument meant for your tests alone goes in an execution of `default-testCompile` instead.

```xml
<compilerArgs combine.children="append">
  <arg>-parameters</arg>
</compilerArgs>
```

## Failsafe's argLine counts integration tests for coverage

**Since 0.1.19:** the [gate guard](09-glossary.md#gate-guard) fails the build at `validate`. From the `guard-coverage-failsafe-argline-finding` [child project](09-glossary.md#child-project), built on `main` before 0.1.19:

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (soliscode-guard-coverage) on project guard-coverage-failsafe-argline-finding: 
[ERROR] Rule 12: org.apache.maven.enforcer.rules.property.RequireProperty failed with message:
[ERROR] The coverage gate was changed by this project's Failsafe configuration: its argLine is missing or empty (Failsafe then takes ${argLine}), or holds @{argLine}, ${argLine} or JaCoCo's agent, which would count the integration tests for coverage. Put the integration tests' JVM options in the property soliscode.failsafe.argLine, without JaCoCo's agent (docs/design/reference/categories.md in soliscode-parent, section 3).
…
```

**Cause.** Your POM gives Failsafe an `argLine` with `@{argLine}` or `${argLine}`, or JaCoCo's agent: integration tests would then count for coverage. **Fix.** Remove Failsafe's `argLine` and put the options in the `soliscode.failsafe.argLine` property ([Integration tests](04-everyday-work.md#integration-tests)).

## This build ran the iteration category (or the pre-merge category)

**Since 0.1.19:** `mvn -B -P soliscode-iterate install` (or `-P soliscode-merge`, or `deploy`) fails at `install`, and installs nothing: a lighter build can't stand in for the full one ([Lighter builds](04-everyday-work.md#lighter-builds)). **Fix.** Install without the profile, `mvn -B install`.

## A Checkstyle finding

```text
[INFO] --- checkstyle:3.6.0:check (validate) @ checkstyle-finding ---
[INFO] Starting audit...
[ERROR] …/src/main/java/com/soliscode/it/Greeter.java:8:17: Using the '.*' form of import should be avoided - java.util.*. [AvoidStarImport]
Audit done.
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check (validate) on project checkstyle-finding: Failed during checkstyle execution: There is 1 error reported by Checkstyle 13.4.2 with soliscode/checkstyle.xml ruleset. -> [Help 1]
```

**Cause.** The code breaks one of the style rules. Each `[ERROR]` line gives the file, line and column, the message, and the rule in brackets: here a star import, at line 8.

**Fix.** Change the code at that place, then run the check again: `mvn -B validate` takes a few seconds in a library with one module. In a library with several modules, where one depends on another, run `mvn -B compile` instead ([below](#mvn-validate-cannot-resolve-a-sibling-module)). [Checkstyle](03-gates/checkstyle.md) has the fix for each common rule.

## A method is too complex or too long

**Since 0.1.9:** a library on 0.1.8 or earlier does not have these rules.

```text
[ERROR] …/src/main/java/com/soliscode/it/Scores.java:20:5: NPath Complexity is 512 (max allowed is 500). [NPathComplexity]
```

**Cause.** The method at that line is over one of three limits: `[CyclomaticComplexity]` (a complexity over 15: 1 plus one for each decision, so 15 decisions are too many), `[NPathComplexity]` (more than 500 paths) or `[MethodLength]` (more than 200 lines). The line is the method's first annotation or modifier.

**Fix.** Split the method, or replace a long chain of conditions with a lookup. Changing one line is rarely enough. [Checkstyle](03-gates/checkstyle.md#complexity-and-method-length) says what each rule counts and shows the fixes.

## A test method name is refused

```text
[ERROR] …/src/test/java/com/soliscode/it/GreeterTest.java:15:10: Test method name 'greet_name_returnsGreeting' must be plain camelCase, with no underscores (JUnit style: put the sentence in @DisplayName). [TestMethodName]
[ERROR] …/src/test/java/com/soliscode/it/GreeterTest.java:20:10: Test method name 'greet_otherName_returnsGreeting' must be plain camelCase, with no underscores (JUnit style: put the sentence in @DisplayName). [TestMethodName]
[ERROR] …/src/test/java/com/soliscode/it/GreeterTest.java:25:27: Method name 'greet_helper' must be camelCase. [MethodName]
```

**Cause.** A method's name has an underscore. `[TestMethodName]` is a test method (`@Test`, `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory` or `@TestTemplate`); `[MethodName]` is any other method, a helper in test code included.

**Fix.** Rename it in camelCase, and put the readable sentence of a test in `@DisplayName`:

```java
@Test
@DisplayName("greet puts the name after Hello")
void greetReturnsGreeting() {
```

See [Checkstyle](03-gates/checkstyle.md).

## A licence is refused

```text
[WARNING] There are 1 forbidden licenses used:
[WARNING] License: 'SolisCode Test Licence, not OSI-approved' used by 1 dependencies:
 -License Non-OSI (com.soliscode.it:license-non-osi:1 - https://soliscode.com/license-non-osi)
…
[ERROR] Failed to execute goal org.codehaus.mojo:license-maven-plugin:2.6.0:add-third-party (license) on project license-finding: There are some forbidden licenses used, please check your dependencies. -> [Help 1]
```

**Cause.** A dependency's POM names a licence that is not on the allowed list: one that is not OSI-approved, or a spelling of an open-source licence that the gate does not recognise. The `License:` line names the licence, and the line under it the dependency.

**Fix.** Use another dependency under an open-source licence, or ask for an exception in the parent. Never add a licence list or file of your own. [Licences](03-gates/licences.md) has the steps.

## A shipped dependency is under strong copyleft

**Since 0.1.19:** the licence gate's second check, which a library on 0.1.18 or earlier does not have.

```text
[WARNING] There are 3 forbidden licenses used:
[WARNING] License: 'AGPL-3.0-only' used by 1 dependencies:
 -License AGPL (com.soliscode.it:license-agpl:1 - https://soliscode.com/license-agpl)
…
[ERROR] Failed to execute goal org.codehaus.mojo:license-maven-plugin:2.6.0:add-third-party (soliscode-license-shipped) on project license-shipped-finding: There are some forbidden licenses used, please check your dependencies. -> [Help 1]
```

**Cause.** A dependency at `compile` or `runtime` scope is under a strong-copyleft licence, such as the GPL or the AGPL. The licence is OSI-approved, so `test` scope allows it, but your library would ship it. The execution's name, `soliscode-license-shipped`, tells this failure from the one above.

**Fix.** Move the dependency to `test` scope if only your tests use it, or replace it. A dependency listed in the warning that also offers an allowed licence passes, and needs no change. [Licences](03-gates/licences.md#strong-copyleft-in-what-you-ship) has the steps.

## A dependency names no licence

```text
[WARNING] There is 1 dependency with no license :
[WARNING]  - com.soliscode.it--license-none--1
…
[WARNING] There are 1 forbidden licenses used:
[WARNING] License: 'Unknown license' used by 1 dependencies:
 -License None (com.soliscode.it:license-none:1 - no url defined)
…
[ERROR] Failed to execute goal org.codehaus.mojo:license-maven-plugin:2.6.0:add-third-party (license) on project license-missing-finding: There are some forbidden licenses used, please check your dependencies. -> [Help 1]
```

**Cause.** The dependency's POM has no `<licenses>`. The gate calls its licence `Unknown license`, which is not on the list.

**Fix.** Find the licence the dependency is really under, from its source repository, and ask for an exception in the parent, with where you found it. [Licences](03-gates/licences.md) has the steps.

## `mvn validate` cannot resolve a sibling module

In a library with several modules, where `greetings-app` depends on `greetings-core`:

```bash
mvn -B validate
```

<!-- Maven prints a tab here. -->
<!-- markdownlint-disable MD010 -->

```text
[INFO] soliscode-greetings ................................ SUCCESS [  0.431 s]
[INFO] greetings-core ..................................... SUCCESS [  3.168 s]
[INFO] greetings-app ...................................... FAILURE [  0.011 s]
[INFO] ------------------------------------------------------------------------
[INFO] BUILD FAILURE
…
[ERROR] Failed to execute goal on project greetings-app: Could not resolve dependencies for project com.soliscode:greetings-app:jar:1.0-SNAPSHOT
[ERROR] dependency: com.soliscode:greetings-core:jar:1.0-SNAPSHOT (compile)
[ERROR] 	Could not find artifact com.soliscode:greetings-core:jar:1.0-SNAPSHOT
```

<!-- markdownlint-enable MD010 -->

**Cause.** The licence gate runs at `validate`, and needs each module's dependencies. `greetings-core` has no jar until it compiles, and `mvn validate` stops before that. Your code is fine.

**Fix.** Run `mvn -B compile`, or anything later, such as `mvn -B verify`; in the same library, `mvn -B compile` passes. A module that depends on a sibling's `test-jar` needs `test-compile`. Don't install the sibling just to make `validate` pass: the build would then check against an old copy. See [Licences](03-gates/licences.md).

## IllegalAccessError while compiling

```text
[INFO] --- compiler:3.16.0:compile (default-compile) @ soliscode-greeter ---
…
java.lang.IllegalAccessError: class com.google.errorprone.BaseErrorProneJavaCompiler (in unnamed module @0xce24a98) cannot access class com.sun.tools.javac.api.BasicJavacTask (in module jdk.compiler) because module jdk.compiler does not export com.sun.tools.javac.api to unnamed module @0xce24a98
…
[ERROR] COMPILATION ERROR : 
…
[ERROR] An unknown compilation problem occurred
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-compiler-plugin:3.16.0:compile (default-compile) on project soliscode-greeter: Compilation failure
[ERROR] An unknown compilation problem occurred
```

**Cause.** Your library has no `.mvn/jvm.config` at its root, or the file is missing lines. ErrorProne runs inside the compiler, in Maven's own JVM, and needs packages of the JDK's compiler that the JDK does not open by default.

**Fix.** Create `.mvn/jvm.config` at the library's root, with exactly the lines in [Getting started](02-getting-started.md). In a library with several modules it goes in the root, not in each module.

The error shows only when a module is compiled. A build with nothing to recompile can pass without the file, so check from clean: `mvn -B clean verify`. See [ErrorProne and NullAway](03-gates/errorprone-nullaway.md).

## `-Werror`: warnings found

```text
[WARNING] COMPILATION WARNING : 
[INFO] -------------------------------------------------------------
[WARNING] …/src/main/java/com/soliscode/it/Greeter.java:[21,18] [ReferenceEquality] Comparison using reference equality instead of value equality
    (see https://errorprone.info/bugpattern/ReferenceEquality)
  Did you mean 'if ("".equals(name)) {'?
…
[ERROR] COMPILATION ERROR : 
[INFO] -------------------------------------------------------------
[ERROR] warnings found and -Werror specified
```

**Cause.** ErrorProne found a bug pattern. The parent makes every ErrorProne warning fail the build. The real finding is the `[WARNING]` above the error, with its pattern in brackets.

**Fix.** Fix the code at the line given; ErrorProne often suggests how (`Did you mean`). The link explains the pattern. See [ErrorProne and NullAway](03-gates/errorprone-nullaway.md).

## A NullAway error

```text
[ERROR] COMPILATION ERROR : 
[INFO] -------------------------------------------------------------
[ERROR] …/src/main/java/com/soliscode/it/Greeter.java:[22,13] [NullAway] returning @Nullable expression from method with @NonNull return type
    (see http://t.uber.com/nullaway )
```

**Cause.** Code in a `com.soliscode` or `org.soliscode` package may pass `null` where nothing says it can be `null`: here a method returns a value that can be `null`, and its return type is not marked `@Nullable`.

**Since 0.1.19:** the same message for a lambda that returns `null` into a `Function<String, String>`, and a new one, `Writing @Nullable expression into array with @NonNull contents.`, for `null` written into an array whose elements are not `@Nullable`, and `incompatible types: … cannot be converted to …` for a generic value whose type argument's nullability differs from the one expected.

**Fix.** Return a value that is never `null`, or mark the return type with JSpecify's `@Nullable` so that callers must check. [ErrorProne and NullAway](03-gates/errorprone-nullaway.md) has the fix for each common message.

## There are test failures

```text
[INFO] ---com.soliscode.greeter.GreeterTest - 0.215 s
[INFO]    '-- [XX] greet puts the name after Hello - 0.186 s
[INFO] 
[INFO] Results:
[INFO] 
[ERROR] Failures: 
[ERROR]   GreeterTest.greetReturnsGreeting:13 
expected: "Hi, Ada"
 but was: "Hello, Ada"
[INFO] 
[ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-surefire-plugin:3.6.1:test (default-test) on project soliscode-greeter: There are test failures.
[ERROR] 
[ERROR] See …/target/surefire-reports for the individual test results.
```

**Cause.** A test failed. `[XX]` marks it in the tree, by its `@DisplayName`; the `Failures:` list gives its class, method and line, and what it expected.

**Fix.** Fix the code or the test, then run that test alone ([Everyday work](04-everyday-work.md) shows how). `target/surefire-reports/` has each test's full output. If the message is `No tests matching pattern … were executed!`, you gave `-Dtest` in a library with several modules; [Everyday work](04-everyday-work.md) has the fix.

## An architecture rule is broken

**Since 0.1.9:** this gate is new.

From the `architecture-cycles-finding` [child project](09-glossary.md#child-project), whose packages `a` and `b` use each other:

```text
[ERROR]   SolisCodeArchitectureTest.noPackageCycles:35 Architecture Violation [Priority: MEDIUM] - Rule 'slices assigned from the SolisCode packages should be free of cycles, because it is a rule of every SolisCode library (soliscode-parent's user guide, the architecture gate, "no package cycles")' was violated (1 times):
Cycle detected: Slice com.soliscode.it.a ->
                Slice com.soliscode.it.b ->
                Slice com.soliscode.it.a
  1. Dependencies of Slice com.soliscode.it.a
    - Method <com.soliscode.it.a.Alpha.beta()> has return type <com.soliscode.it.b.Beta> in (Alpha.java:0)
    - Method <com.soliscode.it.a.Alpha.beta()> calls constructor <com.soliscode.it.b.Beta.<init>()> in (Alpha.java:19)
  2. Dependencies of Slice com.soliscode.it.b
    - Method <com.soliscode.it.b.Beta.alpha()> has return type <com.soliscode.it.a.Alpha> in (Beta.java:0)
    - Method <com.soliscode.it.b.Beta.alpha()> calls constructor <com.soliscode.it.a.Alpha.<init>()> in (Beta.java:19)
[INFO]
[ERROR] Tests run: 8, Failures: 1, Errors: 0, Skipped: 0
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-surefire-plugin:3.6.1:test (soliscode-architecture) on project architecture-cycles-finding: There are test failures.
```

A cycle lists each package in it (a slice is one package), then the dependencies from each to the next.

**Cause.** Your main code breaks one of the shared [architecture](03-gates/architecture.md) rules. The test's name is the rule's, and each line under it names a class and the line that broke it.

**Fix.** Change the code: [Architecture](03-gates/architecture.md#what-it-checks) has a fix for each rule. There is no switch for one class or one module.

## An architecture rule failed to check any classes

**Since 0.1.9:** this gate is new.

From the `architecture-empty-finding` [child project](09-glossary.md#child-project), whose one class is in `com.example.greeting`; all eight rules fail the same way:

```text
[ERROR] Failures: 
[ERROR]   SolisCodeArchitectureTest.noFieldInjection:75 Rule 'classes that classes in the SolisCode packages should not use field injection, because it is a rule of every SolisCode library (soliscode-parent's user guide, the architecture gate, "no field injection")' failed to check any classes. This means either that no classes have been passed to the rule at all, or that no classes passed to the rule matched the `that()` clause. To allow rules being evaluated without checking any classes you can either use `ArchRule.allowEmptyShould(true)` on a single rule or set the configuration property `archRule.failOnEmptyShould = false` to change the behavior globally.
…
```

**Cause.** The module has main code, but no class in the `com.soliscode` or `org.soliscode` packages, which are the only ones the [architecture](03-gates/architecture.md) rules check. A rule with nothing to check fails rather than pass.

**Fix.** Move the module's code into a package under `com.soliscode` or `org.soliscode`. ArchUnit's advice in the message, `allowEmptyShould(true)` or `archRule.failOnEmptyShould`, does not apply: the shared rules set their own, and the gate refuses ArchUnit configuration.

## The architecture gate cannot check this module

**Since 0.1.9:** this gate is new.

From the `architecture-config-finding` [child project](09-glossary.md#child-project), whose test dependency `architecture-config` holds ArchUnit configuration files and a JUnit Platform filter:

```text
[ERROR] Errors: 
[ERROR]   SolisCodeArchitectureTest.noJodaTime » IllegalState The architecture gate cannot check this module: found jar:file:…/architecture-config-1.jar!/META-INF/services/org.junit.platform.launcher.PostDiscoveryFilter; found jar:file:…/architecture-config-1.jar!/archunit.properties; found jar:file:…/architecture-config-1.jar!/archunit_ignore_patterns.txt. Remove that configuration from the module's dependencies and from the tests' JVM; a project's own ArchUnit rules keep theirs in src/test/resources, which the gate does not read (soliscode-parent's user guide, the architecture gate).
[INFO] 
[ERROR] Tests run: 1, Failures: 0, Errors: 1, Skipped: 0
```

The rule named, here `noJodaTime`, is not the problem: the jar's filter had dropped the other seven, and the one left failed because the gate looks for configuration before any rule runs. Without a filter, all eight fail with this message.

**Cause.** One of the module's dependencies holds ArchUnit configuration (`archunit.properties`, `archunit_ignore_patterns.txt`) or a JUnit Platform launcher extension in `META-INF/services`, or the tests' JVM has a system property whose name starts `archunit.`. Each could change what the shared rules report.

**Fix.** Take it out of that dependency, or depend on something else. Configuration for your own ArchUnit rules belongs in your `src/test/resources`, which the gate does not read.

## Javadoc warning: no comment

```text
[INFO] --- javadoc:3.12.0:javadoc-no-fork (javadoc) @ javadoc-finding ---
[WARNING] Javadoc Warnings
[WARNING] …/src/main/java/com/soliscode/it/Greeter.java:16: warning: no comment
[WARNING] protected String greet(final String name) {
[WARNING] ^
[WARNING] 1 warning
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-javadoc-plugin:3.12.0:javadoc-no-fork (javadoc) on project javadoc-finding: An error has occurred in Javadoc report generation: Project contains Javadoc Warnings -> [Help 1]
```

**Cause.** A public or protected member or class has no Javadoc comment, or a `package-info.java` has none (`package-info.java:1: warning: no comment`). A package with no `package-info.java` at all passes. Every Javadoc warning fails the build.

**Fix.** Write the comment, in classic `/** … */` or Markdown `///` style. If the member is not part of the API, make it package-private or private instead. See [Javadoc](03-gates/javadoc.md).

## Coverage checks have not been met

```text
[INFO] --- jacoco:0.8.16:check (check) @ coverage-finding ---
…
[WARNING] Rule violated for bundle coverage-finding: lines covered ratio is 0.60, but expected minimum is 0.90
…
[ERROR] Failed to execute goal org.jacoco:jacoco-maven-plugin:0.8.16:check (check) on project coverage-finding: Coverage checks have not been met. See log for details. -> [Help 1]
```

**Cause.** The module's tests ran fewer of its lines than its `jacoco.minimum.coverage` asks: here 60%, against 90%.

**Fix.** Open `target/site/jacoco/index.html`, find the lines the tests do not run, and write tests that run them. Lowering the minimum is a decision about the module, not a way to get one build through. See [Coverage](03-gates/coverage.md).

If the `[WARNING]` lines say `Rule violated for method`, not `for bundle`, see the next entry.

## A method misses too much complexity

**Since 0.1.9:** a library on 0.1.8 or earlier does not have this rule.

```text
[WARNING] Rule violated for method com.soliscode.it.Grader.letter(int): complexity missed count is 4, but expected maximum is 3
…
[ERROR] Failed to execute goal org.jacoco:jacoco-maven-plugin:0.8.16:check (soliscode-coverage-check) on project coverage-complexity-finding: Coverage checks have not been met. See log for details. -> [Help 1]
```

**Cause.** A method's [missed complexity](09-glossary.md#missed-complexity) is over 3: its tests leave too many of its decisions untaken one way or the other. Here `letter`, which no test calls, has three decisions, so it misses 4. Each such method gets a `[WARNING]` line, even when the module's line coverage is above its minimum. A lambda is reported as a method of its own (`lambda$<method>$<n>`).

**Fix.** Open the class in `target/site/jacoco/index.html`: its **Missed** column beside **Cxty** shows each method's count. In the method's source, find the lines with a yellow or red diamond, and write tests that take the missed branches; or split the method. Nothing in your POM raises the limit. See [Coverage](03-gates/coverage.md#each-methods-missed-complexity).

## See also

- [The gates](03-gates/README.md)
- [Ground rules and asking for changes](07-ground-rules.md): what never to do to make a build pass
- [build-and-test.md, The gates a child gets](../design/reference/build-and-test.md#the-gates-a-child-gets)
