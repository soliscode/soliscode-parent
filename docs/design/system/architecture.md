# Architecture

The modules, how the parent and the build-tools jar build each other without a cycle, and how a child uses them. Read [constitution.md](constitution.md) first for the goals and the rules.

## 1. Overview

Built (#1). One Maven reactor of three modules, whose root is the parent itself; since #17, a fourth, `soliscode-architecture`:

| Module | Packaging | What | Installed |
|--------|-----------|------|-----------|
| `.` (`soliscode-parent`) | pom | The parent POM. Its `<modules>` list is not inherited by children | Yes |
| `soliscode-build-tools` | jar | `soliscode/checkstyle.xml`, `soliscode/javadoc/stylesheet.css`, and the licence gate's lists under `soliscode/license/` (#3), all under `src/main/resources/` | Yes |
| `soliscode-architecture` (Built, #17) | jar | The architecture gate's ArchUnit rules, `com.soliscode.architecture`, under `src/rules/java` (section 3) | Yes |
| `soliscode-parent-it` | pom | The child projects under `src/it/`, built by the invoker plugin | No (`maven.install.skip`) |

The modules inherit the parent through its relative path. The reactor builds them in this order: the parent, soliscode-build-tools (which inherits it), soliscode-architecture (Built, #17: its Checkstyle and licence plugins depend on soliscode-build-tools), soliscode-parent-it (which depends on soliscode-build-tools and, from #17, soliscode-architecture, so that the invoker installs both).

## 2. What a child inherits

Built (#1). A child sets `com.soliscode:soliscode-parent:0.1.N` as its parent, with an empty `<relativePath/>`, so that Maven reads it from `~/.m2`. It inherits:
- the properties, among them every version and `maven.compiler.release` 25;
- `dependencyManagement`, of third-party libraries only, with JUnit's BOM imported;
- `pluginManagement`, with each plugin's version and configuration; since #7 (Built) what decides what a gate checks is in the gate's execution instead, and the gate guard checks it (section 5);
- the plugins bound in `<build><plugins>`: the enforcer, Javadoc's `javadoc-no-fork`, the dependency plugin's site-only unpack, flatten, and JaCoCo's agent;
- the profiles, each activated in the child by a file in its own module: `checkstyle-main` (`src/main/java`), `checkstyle-test` (`src/test/java`), `coverage` (`src/main/java`), `error-prone` (`.errorprone`), `license-main` (`src/main/java`) and `license-test` (`src/test/java`) (#3), `architecture` (`src/main/java`; Built, #17, which adds the test dependency on `soliscode-architecture` and Surefire's execution `soliscode-architecture`), and `dependency-check` on request;
- `<reporting>` and the site's `distributionManagement`.

The `revision` property is inherited too, so a child sets its own. What else a child must add is in [build-and-test.md](../reference/build-and-test.md), "What a child adds".

```mermaid
graph LR
  child[a child module]
  parent[soliscode-parent POM]
  tools[soliscode-build-tools jar]
  cs[Checkstyle plugin]
  site[the site's Javadoc]
  child -- inherits --> parent
  parent -- configures --> cs
  cs -- reads checkstyle.xml from its class path --> tools
  parent -- unpacks at pre-site --> tools
  site -- reads stylesheet.css as a file --> tools
```

## 3. Building soliscode-build-tools without itself

Built (#1). The parent's gates read soliscode-build-tools, and soliscode-build-tools inherits the parent. Without care, its own build would need the jar it is building. Two choices keep it from doing so:
- **Checkstyle and the licence gate are the only plugins that have the jar on their class path in a build**, and they run only in a module with Java sources: their executions are bound in the `checkstyle-main` and `checkstyle-test` profiles, and the `license-main` and `license-test` profiles (#3), which `src/main/java` and `src/test/java` activate. soliscode-build-tools has only `src/main/resources`, the parent has no `src/`, and soliscode-parent-it has only `src/it/`, so none of the three runs either plugin, and Maven never resolves the jar for them. (The profiles matter for more than the jar: a plugin dependency on a module of the same reactor is an edge in Maven's build order, so the root, which soliscode-build-tools names as its parent, would make a cycle.) In soliscode-quant, Checkstyle ran in every module; a module with no Java sources had nothing for it to check.
- **The Javadoc stylesheet is a file, not a class path resource.** The site unpacks soliscode-build-tools into `target/soliscode-build-tools/` at `pre-site`, and the Javadoc report's `stylesheetfile` names the file there. The Javadoc plugin has no dependency on the jar, so the Javadoc gate (in every module) never resolves it. A class path stylesheet was tried first: maven-javadoc-plugin 3.12.0 copies it into `apidocs/resource-files/` before creating that directory, fails on a clean build, logs an `IOException`, and falls back to its own stylesheet. The unpack runs in every module of a child, so a child's root (which has no Java but makes the aggregate report) has the stylesheet too. Here, soliscode-build-tools and soliscode-parent-it unbind it (`<phase>none</phase>`): they have no Javadoc, and in one reactor build soliscode-build-tools would unpack itself before it is packaged (the dependency plugin refuses that, MDEP-98). The root still unpacks it, so this project's own site needs soliscode-build-tools installed first.

**The rules jar builds without depending on itself** (Built, #17). The `architecture` profile, which `src/main/java` activates, adds `com.soliscode:soliscode-architecture` at `${revision}` as a test dependency of the module. In soliscode-architecture itself that is a dependency on itself, which Maven refuses (`'dependencies.dependency.[…]' for … is referencing itself`, tried on #17). So its sources are under `src/rules/java`, its build's `sourceDirectory`, and it has no `src/main/java`: neither `architecture` nor the other profiles that `src/main/java` activates (`checkstyle-main`, `coverage`, `license-main`) run there. Its `src/test/java` activates `checkstyle-test` and `license-test`, which check its `sourceDirectory` and every scope; its `.errorprone` turns ErrorProne and NullAway on, which needs this repository's own `.mvn/jvm.config` (since #17, the same as a child's; until #17 nothing here compiled Java); Javadoc, the enforcer and the guard run as in every module; it binds a JaCoCo report and check of its own, and runs the shared rules on itself in a test of its own ([build-and-test.md](../reference/build-and-test.md), "Architecture", "The rules jar"). It reads soliscode-build-tools through Checkstyle and the licence plugin, as any module with Java does, and soliscode-build-tools reads nothing of it, so the reactor's order holds, and soliscode-build-tools, which still has no Java, still builds without the jar it builds.

The version the parent asks for, in the Checkstyle plugin's dependency and in the unpack, is `${revision}` itself, written in place, not through a property a child could set: flatten resolves `${revision}` throughout the POM it installs, so the installed parent names its own release of soliscode-build-tools as a literal. `${project.version}` would not do: in a child it is the child's version.

## 4. The child projects

Built (#1). `soliscode-parent-it/src/it/` holds sixty-four child projects (fourteen since #17): fifty-five that inherit the parent as a library would, and nine setup projects that the invoker builds and installs first (`setup-*`, #3, #5, #8, #12, #17). Each but `setup-license-none` (which must not inherit the parent's licence) inherits the parent at `@project.version@` (the invoker fills in this build's version) and adds only what a child must add. The invoker installs this build's parent, soliscode-build-tools and, since #17, soliscode-architecture into `soliscode-parent-it/target/it-repo`, a local repository of its own, so the projects test this build, never an earlier one in `~/.m2`; `src/it/settings.xml` reads `~/.m2` as a remote, so plugins already downloaded are not fetched again.

| Project | Its finding | Expected |
|---------|-------------|----------|
| `passing` | none | Success, with the site: Checkstyle reports 0 violations, the test runs, the coverage check is met, Javadoc is written, the site has a Checkstyle report, the site's JaCoCo report lists its classes with non-zero coverage and the counts of the `verify` report, and has no `jacoco-aggregate/` (#6), the site's Javadoc uses the build-tools stylesheet, and the licence gate allows every managed library, each in `THIRD-PARTY.txt` (#3) |
| `multi-module-site` (#6) | none: a root and two modules, `core` and `app`, `app` depending on `core`, its tests calling `core`, built with `clean site`, `core` setting `jacoco.dataFile` elsewhere | Success, with each module's site JaCoCo report listing its own classes alone, with the line counts its own tests give, no JaCoCo report at the root and no `jacoco-aggregate/` anywhere |
| `license-spellings` (#5, #8, #12) | none: test dependencies `license-apache`, `license-go`, `license-jmh` and `license-oshi`, under the spellings `Apache 2.0 License`, `Go License`, `GNU General Public License (GPL), version 2, with the Classpath exception` and `SPDX-License-Identifier: MIT` | Success, with `THIRD-PARTY.txt` giving them `Apache-2.0`, `BSD-3-Clause`, `GPL-2.0-only` and `MIT` |
| `checkstyle-finding` | a star import, with `checkstyle.skip`, `skipExec`, `failOnViolation` and `maxAllowedViolations` set | Failure, with `[AvoidStarImport]` |
| `test-method-name-finding` (#2) | two test methods in test code with underscores in their names, under `@Test` and `@org.junit.jupiter.api.Test`, and a helper with an underscore in its name, with Checkstyle's switches set as in `checkstyle-finding` | Failure, with `[TestMethodName]` and its message for each test method, and one `[MethodName]`, for the helper |
| `test-method-name-main-finding` (#2) | an interface's `@Test` default method in main code with underscores in its name, as soliscode-test's contracts are, with Checkstyle's switches set as in `checkstyle-finding` | Failure, with `[TestMethodName]` and its message, and no `[MethodName]` |
| `complexity-cyclomatic-finding` (#16) | in main code, an `if`/`else if` chain of 15 conditions and a `switch` of 15 `case`s, each of cyclomatic complexity 16, and a chain of 14 (15, at the limit), with Checkstyle's switches set as in `checkstyle-finding` | Failure, with `[CyclomaticComplexity]` for the two methods of 16 alone, each with `(max allowed is 15).` |
| `complexity-npath-finding` (#16) | in main code, nine `if`s in a row (NPath 512) and a method of NPath exactly 500, with Checkstyle's switches set as in `checkstyle-finding` | Failure, with `[NPathComplexity]` for the method of 512 alone, `(max allowed is 500).` |
| `method-length-finding` (#16) | in test code, a helper of 201 lines and one of 200, each with a blank line and a comment (counted), with Checkstyle's switches set as in `checkstyle-finding` | Failure, with `[MethodLength]` for the helper of 201 lines alone, `(max allowed is 200).` |
| `javadoc-finding` | a protected method with no comment, with `maven.javadoc.skip` set and `show` set to `public` | Failure, with `warning: no comment` |
| `javadoc-generated` (#9) | none: a JMH benchmark in main code, JMH's annotation processor beside ErrorProne's, and a hand-written class that names a class JMH generates | Success, with the generated classes compiled, the benchmark documented and nothing under `jmh_generated` documented or reported |
| `javadoc-generated-finding` (#9) | `javadoc-generated` with a public method with no comment in the benchmark | Failure, with `warning: no comment` on the benchmark and no finding under `jmh_generated` |
| `coverage-generated` (#11) | none: classes no test runs in `…jmh_generated` (from JMH's annotation processor) and in `…sbe.generated` and `…artiogen` (stand-ins copied into `target/generated-sources` and added as roots by build-helper, as market does), and a hand-written class its tests cover, at a 0.90 minimum, built with `verify site` | Success, with the check met, the hand-written class in `jacoco.csv`, and no generated class in it or in the site's JaCoCo report |
| `coverage-generated-finding` (#11) | `coverage-generated` with a hand-written method no test calls; no switch set | Failure, with `Coverage checks have not been met.` |
| `errorprone-finding` | strings compared with `==`, a WARNING-level check, with `maven.compiler.failOnWarning` set to `false` | Failure, with `[ReferenceEquality]` and `warnings found and -Werror specified` |
| `nullaway-finding` | `null` returned where the result is not `@Nullable`, with `maven.compiler.failOnError` set to `false` and `maven.main.skip` to `true` | Failure, with `[NullAway]` |
| `coverage-finding` | a method no test calls, at a 0.90 minimum, with `jacoco.haltOnFailure` set to `false` and the data file moved | Failure, with `Coverage checks have not been met.` |
| `enforcer-finding` | no `jacoco.minimum.coverage`, with `enforcer.skip` and `enforcer.fail=false` set | Failure, with the enforcer's message for it |
| `license-finding` (#3) | a test dependency, `license-non-osi`, under a licence not on the allowed list, with the licence plugin's skip, fail flags, `force` (and a fresh `THIRD-PARTY.txt` written first), list, merge, override and filter switches set | Failure, with `License: 'SolisCode Test Licence, not OSI-approved' used by 1 dependencies` and `There are some forbidden licenses used` |
| `license-missing-finding` (#3) | a test dependency, `license-none`, whose POM names no licence, with the same switches and a `src/license/THIRD-PARTY.properties` that names one | Failure, with `There is 1 dependency with no license` and `License: 'Unknown license' used by 1 dependencies` |
| `system-scope-finding` (#3) | a test dependency at `system` scope, which the licence gate cannot check, with `enforcer.skip` and `enforcer.fail=false` set | Failure, with `A system-scope dependency is not allowed` |
| `guard-checkstyle-finding` (#7) | soliscode-market's case: maven-checkstyle-plugin 3.3.1 and Checkstyle 10.17.0 of its own, a rules file of its own in an execution of the parent's id, `checkstyle.excludes` as a property, and a JVM property from `MAVEN_OPTS` | Failure on the gate guard, with its message for each, before Checkstyle runs |
| `guard-version-property-finding` (#7) | `maven-checkstyle-plugin.version` set as a property, which only the installed literals catch | Failure on the guard, naming 3.6.0 and 3.3.1 |
| `guard-javadoc-finding` (#7) | maven-javadoc-plugin 3.11.2, `excludePackageNames` at plugin level, `maven.javadoc.skippedModules` as a property, `additionalJOption` as a JVM property (`invoker.mavenOpts`) | Failure on the guard, with one message for each |
| `guard-javadoc-option-finding` (#7) | `-Xdoclint:none` appended to `additionalOptions` in an execution of the gate's id | Failure on the guard |
| `guard-javadoc-excludes-finding` (#9) | `**/internal/**` appended to `sourceFileExcludes` in an execution of the gate's id | Failure on the guard |
| `guard-javadoc-excludes-twice-finding` (#9) | a second `sourceFileExcludes` list, excluding `**/*.java`, in an execution of the gate's id | Failure on the guard, before Javadoc |
| `guard-error-prone-finding` (#7) | `-nowarn` appended to `default-compile`'s `compilerArgs`, `maven.compiler.compilerId` as a property | Failure on the guard, with one message for each, before compiling |
| `guard-error-prone-version-finding` (#7) | `error-prone.version` as a property | Failure on the guard, naming 2.52.0 |
| `guard-coverage-finding` (#7) | jacoco-maven-plugin 0.8.14, a zero minimum in an execution of the check's id, a plain Surefire `argLine`, `jacoco.propertyName`; from #11, an `includes` in the report's execution and a plain plugin-level `excludes` | Failure on the guard, with one message for each, before the tests |
| `guard-phase-finding` (#7) | an execution of `soliscode-checkstyle`'s id with the phase `none` | Failure on the guard, before Checkstyle |
| `guard-enforcer-finding` (#7) | maven-enforcer-plugin 3.6.1, an exclude added to `dependencyConvergence` in an execution of the gate's id, `enforcer.skipRules` naming `requireProperty` and `enforcer.rules` naming `alwaysPass` | Failure on the guard, which still runs, with its message for each |
| `guard-license-finding` (#7) | license-maven-plugin 2.5.0, another soliscode-build-tools as its dependency, an allowed list of its own in an execution of the gate's id, `license.includedTypes` | Failure on the guard, with its message for each, before the licence gate |
| `guard-checkstyle-repeated-finding`, `guard-javadoc-repeated-finding`, `guard-error-prone-repeated-finding`, `guard-coverage-repeated-finding`, `guard-enforcer-repeated-finding`, `guard-license-repeated-finding` (#10) | a setting the parent fixes repeated in an execution of the gate's id, from the child's `<build><plugins>`: a second element after the parent's value, or one appended with `combine.children="append"` (`skip`, `compilerArgs`, `haltOnFailure`, `destFile`, `dataFile`, `skipAddThirdParty`) | Failure on the guard, with its message for a repeated setting, before the gate runs |
| `guard-coverage-excludes-finding` (#11) | `**/internal/**` appended (`combine.children="append"`) to a plugin-level `excludes`, which reaches the check and the report | Failure on the guard, with one message for each of the plugin level, the check and the report, before the tests |
| `guard-coverage-excludes-twice-finding` (#11) | a second `excludes` list, of a `<pattern>` item, in the check's execution | Failure on the guard, with the message for a repeated setting, before the tests |
| `guard-coverage-attribute-finding` (#10) | a `forkCount` of 0 and a plain `argLine` in Surefire's `default-test`, each with `combine.self="override"` | Failure on the guard, before the tests |
| `architecture-cycles-finding` (#17) | two packages that use each other, with `-Dsoliscode.architecture.classes` naming another directory | Failure, with `noPackageCycles` alone failed in `soliscode-architecture`'s report, naming both packages |
| `architecture-empty-finding` (#17) | main code in `com.example` alone, outside the SolisCode packages | Failure, with each of the eight rules failed on `failed to check any classes` |
| `architecture-coding-finding` (#17) | one class for each of the five general rules, and a class named as the rules jar's `SolisCodeArchitectureTest`, with the execution's switches set as properties | Failure, with the five failed, each naming its class, and the other three passed |
| `architecture-internal-finding` (#17) | an `internal` package used from its own tree (allowed) and from another (refused) | Failure, with `noInternalUseFromOutside` alone failed, naming the other tree's class alone |
| `architecture-test-code-finding` (#17) | main classes using AssertJ, JUnit and a test jar's class, and a test package's class using JUnit (allowed) | Failure, with `noTestCodeInMain` alone failed, naming the three |
| `architecture-config-finding` (#17) | a test dependency holding an `archunit.properties` (a test filter), an `archunit_ignore_patterns.txt`, a JUnit `PostDiscoveryFilter` that leaves one rule, and a `junit-platform.properties` with the dry run on | Failure, on the run-time check's message, naming the three, with no rule passed |
| `architecture-own-rule` (#17) | none: a rule of the child's own in its tests, with an `archunit.properties` of its own in `src/test/resources` | Success, with the child's rule run in `default-test` and the eight in `soliscode-architecture` |
| `architecture-own-rule-finding` (#17) | `architecture-own-rule` with its rule broken | Failure, in `default-test`, with the child's rule's message, and the shared rules not the cause |
| `guard-architecture-finding` (#17) | Surefire 3.5.4 and a plugin dependency of its own, and `testFailureIgnore`, an `additionalClasspathElements` and the phase `none` in the gate's execution | Failure on the guard, with its message for the version, the dependencies, the execution and its phase, before the tests |
| `guard-architecture-version-finding` (#17) | `soliscode-architecture` at another version (`0-it`), `archunit-junit5` 1.4.1 of its own and `archunit.version` 1.4.1 | Failure on the guard, with its message for each |
| `guard-architecture-repeated-finding` (#17) | `failIfNoTests` false appended to `soliscode-architecture` | Failure on the guard, with the message for a repeated setting |
| `checkstyle-own-execution` (#7) | none: a Checkstyle execution of its own, `validate`, with its own rules file | Success, with both executions run and the child's rules used in its own |
| `guard-allowed` (#7) | none: an annotation processor beside ErrorProne's, Javadoc's `doctitle`, the compiler's `parameters`, an `argLine` property and Surefire's `@{argLine} …`; from #17, Surefire's plugin-level `excludes`, `systemPropertyVariables`, `classpathDependencyExcludes` and `additionalClasspathElements`, for the module's own tests | Success, with the coverage check on real data |
| `setup-license-non-osi`, `setup-license-none` (#3), `setup-license-apache`, `setup-license-go` (#5), `setup-license-jmh` (#8), `setup-license-oshi` (#12) | none: they install `license-non-osi`, `license-none`, `license-apache`, `license-go`, `license-jmh` and `license-oshi` into the test repository | Success |
| `setup-architecture-test-jar`, `setup-architecture-other`, `setup-architecture-config` (#17) | none: they install `com.soliscode.it:architecture-test-jar:1` with its `tests` jar, `com.soliscode:soliscode-architecture:0-it`, an empty jar, and `com.soliscode.it:architecture-config:1`, a jar of ArchUnit and JUnit configuration | Success |

Each project's `verify.groovy` (the setup projects have none) checks its `build.log` for the line that shows which gate ran or failed. Each `*-finding` project also sets, as a property in its own POM, the switch that would turn its gate off or demote it, so that its failure shows the parent fixes that switch (`-D` has the same effect as the property).

## 5. The gate guard

Built (#7). A child's POM merges with the parent's, and where both set a value the child's wins: a version in its `pluginManagement` or `plugins`, a plugin-level `configuration`, a plugin's `dependencies`, an execution of the same id, and a property of the same name, which changes every place the parent uses it. Until #7 the parent fixed only the switches, as literals in the gate executions; the rest of each gate (Checkstyle's `configLocation`, the plugin versions) sat at plugin level, where a child's own configuration replaced it. A trial build of soliscode-market on 0.1.2 ran market's own Checkstyle 3.3.1 and rules file in the parent's execution, which had the id `validate`, as market's had, and reported no violations.

Maven has no place a parent can put a value that a child cannot replace. Three changes close the gap as far as a POM can:
- **What decides what a gate checks moves into the gate's execution.** An execution's configuration wins over plugin-level configuration, the child's included, so a child's plugin-level `configLocation` or `doclint` has no effect, as a child's `skip` already had none.
- **The gate executions have ids of their own**, `soliscode-<gate>` (table below), so an execution a child brings from an older build (`validate`, `enforce`, `check`) runs beside the gate, not inside it. The compiler's `default-compile` keeps its id: ErrorProne must run in the compilation that builds the classes.
- **The gate guard fails the build when a child has changed a gate anyway**: in an execution of the gate's own id, through a version, a plugin dependency or a property. It is the enforcer's `requireProperty` rule, which evaluates an expression over the module's effective model, such as `project.build.pluginsAsMap(org.apache.maven.plugins:maven-checkstyle-plugin).version` or `….executionsAsMap(soliscode-checkstyle).configuration`, and matches the value, the merged XML of the execution's configuration, against a regular expression the parent writes. Its message names the gate and what changed.

| Gate | Its executions | Guard execution, and where |
|------|----------------|----------------------------|
| Checkstyle | `soliscode-checkstyle` (was `validate`) | `soliscode-guard-checkstyle`, in `checkstyle-main` and `checkstyle-test` |
| Javadoc | `soliscode-javadoc` (was `javadoc`) | `soliscode-guard`, every module |
| ErrorProne and NullAway | `default-compile` | `soliscode-guard-error-prone`, in `error-prone` |
| Coverage | `soliscode-prepare-agent` (was `default-prepare-agent`), `soliscode-coverage-report` (was `report`), `soliscode-coverage-check` (was `check`), the enforcer's `soliscode-coverage-minimum` (was `enforce-coverage-minimum`), and Surefire's `default-test` | `soliscode-guard-coverage`, in `coverage`, the agent's included (a module without main code has no check, so its agent does not matter) |
| Enforcer | `soliscode-enforcer` (was `enforce`) | `soliscode-guard`, every module |
| Licences | `soliscode-license` (was `license`) | `soliscode-guard-license`, in `license-main` and `license-test` |
| Architecture (Built, #17) | Surefire's `soliscode-architecture`, and the module's dependency on `soliscode-architecture` | `soliscode-guard-architecture`, in `architecture` |

Each guard execution runs at `validate`, in the profile its gate runs in, since an expression over an execution the module does not have evaluates to nothing and fails the rule. The enforcer is bound in every module's `<build><plugins>`, and each profile that adds a guard execution declares the enforcer before its gate's plugin, so that profile injection keeps the enforcer first: at `validate` the guard runs before Checkstyle and the licence gate. Since #10 the two guard executions beside an enforcer gate execution are declared before it, `soliscode-guard` before `soliscode-enforcer` and `soliscode-guard-coverage` before `soliscode-coverage-minimum`; Maven runs a plugin's executions of one phase in declared order, a profile's after the base build's, and a child's execution of the same id keeps the parent's place. A child that lists a gate's plugin before the enforcer in its own `<build><plugins>` changes that order; the build still fails, on the gate or on the guard. The guard reads only the module's model and resolves no jar, so it changes nothing in section 3. For each gate it checks:
1. **The plugin's version** is the parent's.
2. **The plugin's dependencies** are exactly the parent's (Checkstyle's engine and soliscode-build-tools; the licence plugin's soliscode-build-tools; the enforcer's extra-enforcer-rules; none for Javadoc, the compiler and JaCoCo), so that a child can neither change their versions nor put a jar of its own on the plugin's class path, such as another `soliscode/checkstyle.xml`.
3. **The execution's phase** is the parent's, so that a child's execution of the gate's id with `<phase>none</phase>` cannot unbind the gate (the parent writes the phase of `soliscode-prepare-agent`, `default-compile` and `default-test` explicitly, for there to be one to compare).
4. **The execution's configuration** holds each value the parent fixes there, and none of the parameters or options that narrow the gate, replace its rules or hide its findings ([build-and-test.md](../reference/build-and-test.md), "What a child cannot change", lists them for each gate). The merged configuration includes the plugin-level configuration, the child's too, so a parameter set at plugin level is found as well as one in the execution. Since #10 it also holds none of those fixed parameters twice: Maven keeps an element a child repeats in its execution of the gate's id, and the plugin reads the last ([build-and-test.md](../reference/build-and-test.md), "What a child cannot change", "A repeated setting").
5. **The properties** of the module, of the command line and of the JVM (`project.properties`, `session.userProperties`, `session.systemProperties`, the last of which holds a `-D` in a child's `.mvn/jvm.config` or `MAVEN_OPTS`) name none of the user properties that would do the same, such as `checkstyle.excludes`.

The coverage gate's guard also reads Surefire's `default-test` execution, which the `coverage` profile declares (with no configuration of its own) so that it is in every module's model: the tests must run with JaCoCo's agent, or the check passes on no data.

**The enforcer's own switches are fixed in every enforcer execution, the gate's and the guard's**: `skip` and `fail` as literals, and `rulesToSkip`, `rulesToExecute` and `commandLineRules` as empty elements with `combine.self="override"`. Maven adds a `-D` value (`enforcer.skipRules`, `enforcer.rules`, the deprecated `rules`) to a list parameter's configured value; an element that overrides takes no part in that merge, so a `-D` or a child's plugin-level value has no effect (prototyped with enforcer 3.7.0: `-Denforcer.skipRules=…`, `-Denforcer.rules=alwaysPass` and `-Drules=alwaysPass` each leave the configured rules to run).

**Versions are literals in the installed parent.** A child that sets a version property of the parent's (`maven-checkstyle-plugin.version`, `checkstyle.version`) changes the version the parent uses and any expression the guard compares it with, so the guard compares with a literal. The source POM writes each such value as `\Q\E\Q${<property>}\E`, an empty quotation followed by the quoted property, which this project's own build reads as the property's value (Java's regular expressions have no comments, so the marker is an empty `\Q\E`). At `process-resources`, after flatten has written `.flattened-pom.xml` (the POM that is installed), the root copies it to `target/soliscode-literal-pom/` through maven-resources-plugin's filtering with that one delimiter, `\Q\E\Q${*}\E`, and no others, and copies the result back over `.flattened-pom.xml` with `overwrite` set: each `\Q\E\Q${<property>}\E` becomes the property's value at this build, and nothing else in the POM changes (an expression the guard evaluates in the child, such as `\Q${project.build.directory}\E`, has no empty quotation before it). The resources plugin is declared after flatten in the root's `<build><plugins>`, so that at `process-resources` it runs after it. The plugin is declared `<inherited>false</inherited>`, so neither soliscode-build-tools nor a child runs them. The `delimiters` and `useDefaultDelimiters` are set in the two executions, not at plugin level, which a child would otherwise inherit for its own resource filtering. `scripts/verify.sh` and `scripts/release/release.sh` refuse a build whose `.flattened-pom.xml` still holds a marker before a property name, `\Q\E\Q${` followed by a letter (the delimiter itself, `\Q\E\Q${*}\E`, stays in the root's flattened POM, in the resources plugin's configuration); the child project `guard-version-property-finding` shows the step working. The properties stay the one place each version is set. The value is written unquoted, so the dots in a version match any character; the guard compares versions, where that cannot matter.

**What stays open.** A child's configuration of the guard's own executions, by their ids, turns the guard off, as does deactivating a gate's profile (`-P '!checkstyle-main'`). What leaves the coverage check no data stays open too, as before, in the POM as on the command line: `skipTests`, `maven.test.skip` or `jacoco.skip` (as a property, or as Surefire's or JaCoCo's `skip`/`skipTests` configuration), since a build that runs no tests must be possible, as `jacoco.check.skip` is. These stay on the list of flags never to use, for a review to refuse. The guard catches what a child brings from another build without knowing it changes a gate, which is how soliscode-market's Checkstyle came in.

## 6. Releases

Built (#1). The artifacts share the reactor's `${revision}`, so a release installs `soliscode-parent` and `soliscode-build-tools`, and from #17 `soliscode-architecture`, at the same `0.1.N`. [build-and-test.md](../reference/build-and-test.md), "Releases", gives the procedure.

## 7. The Claude Code plugin

Built (#13). The Claude Code assets the SolisCode libraries share (four skills, two reviewer agents, four hooks, the review standard and the rules every `CLAUDE.md` held in common) are a Claude Code plugin, `soliscode`, in `claude-plugin/`, listed by the marketplace in `.claude-plugin/marketplace.json`. It is versioned and released with the parent: the tag `v0.1.N` covers the parent POM, soliscode-build-tools and the plugin; on the tag the plugin's version is `0.1.N` and the marketplace is named `soliscode-0.1.N`, so that projects on different releases have a copy each. On `main` the plugin has no version, and is `0.1-SNAPSHOT`, and the marketplace is `soliscode-main`.

```mermaid
graph LR
  child[a child repository]
  settings[its .claude/settings.json]
  pom[its pom.xml parent version]
  tag[tag v0.1.N of soliscode-parent]
  plugin[the soliscode plugin]
  hook[the session hook]
  child -- holds --> settings
  child -- holds --> pom
  settings -- names the marketplace at --> tag
  tag -- holds --> plugin
  plugin -- runs at session start --> hook
  hook -- compares --> pom
```

A child names the marketplace at the tag of its parent version in its checked-in `.claude/settings.json`, enables the plugin, and keeps its own values (its GitLab project and labels, what to read before a change, what a review looks for) in `.claude/soliscode-project.md`. The plugin's session hook compares the parent version in the child's `pom.xml` with the plugin's version, and on a mismatch tells Claude and the user to fix the pin before going on. This repository loads the plugin from its working copy (`claude --plugin-dir claude-plugin` in a terminal; in the Claude desktop app, a local-scope directory marketplace on the clone, since #14), so a task that changes a gate and the skill that drives it tests both before a release. Moving each child onto the plugin is a task in that child's project.

The plugin is not a Maven artifact: nothing in the build reads it, and the build of soliscode-build-tools is unchanged. [claude-plugin.md](../reference/claude-plugin.md) has the layout, what is shared and what stays each project's own, the project file, the hooks, the pin and the check, and the release steps.
