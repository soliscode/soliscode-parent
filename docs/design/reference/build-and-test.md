# Build and test

How to build and test this project, what each gate a child gets is, what a child must add, and how a release is made. All commands run from the repository root. Each part is marked **Built** or **Designed** (with the issue that builds it).

## Prerequisites

- Maven 3.9 or later.
- Built (#1): JDK 25 on the `PATH`, with no toolchains entry. The enforcer refuses an older JDK or Maven, here and in every child.
- Never print or change `~/.m2/settings.xml`. It holds credentials, and Maven reads it without being told to.

## Commands

Built (#1):

```bash
scripts/verify.sh                       # the full verify from clean, recorded for releases
mvn -B verify                           # the same build, unrecorded
mvn -B -Dinvoker.test=passing verify    # one child project, by its directory under soliscode-parent-it/src/it/
mvn -B -Dinvoker.test='setup-*,license-finding' verify   # one that depends on a setup artifact ("The child projects")
mvn -B install                          # install 0.1-SNAPSHOT of the parent and build-tools into ~/.m2
mvn -B site                             # this project's site, once soliscode-build-tools is installed
scripts/install-git-hooks.sh            # once per clone
```

`mvn -B install` changes what every child on this machine builds with when it uses `0.1-SNAPSHOT`. A child on a release (`0.1.N`) is not affected. The full verify takes about four minutes; the first run on a machine downloads the plugins the child projects use.

**Never run two Maven builds at once.** They share `target/` and `~/.m2`.

## The child projects

Built (#1). This project has no Java code, so its tests are child projects: eighteen small projects under `soliscode-parent-it/src/it/`, fourteen inheriting the parent as a library would and four setup projects (#3, #5), built by the invoker plugin (3.10.1) at `integration-test` ([architecture.md](../system/architecture.md), section 4, lists them and what each must show). `passing` must pass every gate, `license-spellings` the licence gate (#5), and `multi-module-site` must give each module of a library its own coverage in the site (#6); each `*-finding` project has findings of one gate (most have one), sets the switch that would turn its gate off, its `invoker.properties` says its build must fail, and its `verify.groovy` checks that it failed on that gate.

- The invoker clones each project to `soliscode-parent-it/target/it/<project>/` and builds it there with `verify` (`passing` with `verify site`, `multi-module-site` with `clean site`, #6); its log is `build.log` in that directory.
- The invoker installs this build's parent and soliscode-build-tools into `soliscode-parent-it/target/it-repo`, so the projects build against this build, never an earlier one in `~/.m2`. `src/it/settings.xml` reads `~/.m2` as a remote repository, so plugins already downloaded are not fetched again; Maven Central is the fallback.
- `-Dinvoker.test=<pattern>` builds only the projects the pattern names, and replaces `setupIncludes`: a project that depends on a setup artifact (`license-finding`, `license-missing-finding`, `license-spellings`) is built alone with the setup projects in the pattern, `-Dinvoker.test='setup-*,license-finding'`, or it fails to resolve the artifact, or resolves one an earlier build left in `target/it-repo`. The setup projects the pattern names still run first. `passing` depends on none.
- The invoker writes `soliscode-parent-it/target/invoker-reports/BUILD-<project>.xml`, with `result="success"` for each project that behaved as expected. `scripts/verify.sh` checks that every project has one.
- A new gate, or a change to one, gets a child project that shows it fail; a project that tests a fix keeps the case that showed the bug.

## The gates a child gets

Built (#1), each shown in a child project:

| Gate | Phase | Where | A finding prints as |
|------|-------|-------|---------------------|
| Checkstyle 13.4.2, `soliscode/checkstyle.xml` from soliscode-build-tools, main and test sources, severity error, `failsOnError` | `validate` | a module with `src/main/java` or `src/test/java` (the `checkstyle-main` and `checkstyle-test` profiles) | `[ERROR] <file>:<line>:<col>: <message> [<Rule>]` |
| Javadoc, `doclint` all, `failOnWarnings`, `javadoc-no-fork` on main sources; reads classic and Markdown `///` comments; registers the tags `apiNote`, `implSpec`, `implNote` and `complexity` | `verify` | every module (a module with no sources skips it) | `<file>:<line>: warning:` or `error:` |
| ErrorProne 2.52.0 and NullAway 0.14.3, main sources | `compile` | a module with `.errorprone` (the `error-prone` profile) | `[ERROR] <file>:[<line>,<col>] [<Check>] <message>`, with an `errorprone.info` link |
| JaCoCo 0.8.16 `check`: the module's `LINE` covered ratio at least `jacoco.minimum.coverage` | `verify` | a module with `src/main/java` (the `coverage` profile) | `Rule violated for bundle <module>: lines covered ratio is …` |
| Maven enforcer: Java 25, Maven 3.9, dependency convergence, no class twice on a module's class path, no `system`-scope dependency (#3); and, in the `coverage` profile, `jacoco.minimum.coverage` set to a ratio from 0 to 1 | `validate` | every module | `Rule <n>: … failed with message:` |
| Licences: every dependency, in every scope, under an OSI-approved licence named in its POM; license-maven-plugin 2.6.0 `add-third-party` with the lists from soliscode-build-tools | `validate` | a module with `src/main/java` or `src/test/java` (the `license-main` and `license-test` profiles) | `License: '<name>' used by <n> dependencies:` then `There are some forbidden licenses used` |
| OWASP dependency-check 13.0.0, key from `NVD_API_KEY` | `verify`, on request | `-P dependency-check` | Advisory: reports, never fails (`failBuildOnCVSS` 11) |

**No switch turns a gate off.** The parent defines no property that does, and it fixes, as literals in the gate executions, the switches that would turn a gate off or demote it: Checkstyle's `skip`, `skipExec`, `failOnViolation` and `maxAllowedViolations`; Javadoc's `skip` and `show`; the enforcer's `skip` and `fail`; JaCoCo's `haltOnFailure` and the data file `prepare-agent` writes and `check` reads; the compiler's `failOnWarning`, `failOnError` and `skipMain` in the `error-prone` profile; the licence plugin's switches, lists and filters ("Licenses", below). Setting one of those in a child, as a property or `-D`, has no effect on the gate: each `*-finding` child project sets its gate's switches in its POM (`checkstyle-finding` sets `skip`, `skipExec`, `failOnViolation` and `maxAllowedViolations`; `javadoc-finding` sets `skip` and `show`, its undocumented method protected; `errorprone-finding` sets `failOnWarning`; `nullaway-finding` sets `failOnError` and `maven.main.skip`; `enforcer-finding` sets `skip` and `fail`; `coverage-finding` sets `haltOnFailure` and moves the data file; the two `test-method-name-*` projects set Checkstyle's four, as `checkstyle-finding` does; `license-finding` and `license-missing-finding` set the licence plugin's) and still fails. A plugin goal run by hand (`mvn checkstyle:check`) is another execution, and does read the switches. Other parameters narrow what a gate checks and are not fixed: Checkstyle's `includes`, `excludes`, `suppressionsLocation` and `violationIgnore`, the enforcer's `rulesToSkip`, Javadoc's `excludePackageNames` and `skippedModules`, the licence plugin's `includedTypes` and `missingLicensesFileArtifact`. A child that sets one, as a property, a `-D` or its own plugin configuration, changes a gate: they are on the list of flags never to use, and a review treats one as a finding. These stay open as well, since no literal in the parent can fix them or a child has a legitimate use for them: deactivating a gate's profile (`-P '!checkstyle-main'`, `'!checkstyle-test'`, `'!coverage'`, `'!error-prone'`, `'!license-main'`, `'!license-test'`); Surefire's `forkCount=0`, or an `argLine` given on the command line, after which the tests run without JaCoCo's agent and the coverage check passes on no data (an `argLine` property in a child's POM is fine: JaCoCo adds its agent to it; a plain `<argLine>` in a child's own Surefire configuration is not, since it replaces the agent, so extra test JVM flags go in the `argLine` property or as `@{argLine} <flags>`); and the enforcer's `enforcer.rules`, which replaces the configured rules. What remains on purpose: `jacoco.check.skip`; and `-DskipTests` or `-Djacoco.skip=true`, after which the check finds no `jacoco.exec`, logs `Skipping JaCoCo execution due to missing execution data file`, and passes, so neither is used in a full verify.

### Checkstyle

The rules are soliscode-quant's (`config/checkstyle/checkstyle.xml` at `4b76c3a`, kept unchanged by the user's decision on #1, with the test-method rule below since #2), and `soliscode-build-tools/src/main/resources/soliscode/checkstyle.xml` is the source of truth. In short: lines of at most 120 characters, files of at most 2,000 lines, no tabs, no trailing whitespace; no `System.out` or `System.err`; no `Thread.sleep` in tests; PascalCase types and camelCase members, test methods and every other method in test code included (below); no star imports (static ones included), no unused or redundant imports, and imports in the order `java`, `javax`, `jakarta`, `net`, `org`, `com`, others, then static; `final` parameters; declaration order; no hidden fields; braces on every control statement; `InnerAssignment` and `InterfaceIsType` on. Checkstyle's Javadoc checks are off: the Javadoc gate checks Javadoc, in both comment styles.

#### Method names, in test code too

Built (#2). Every method, in main and test sources alike, has a camelCase name, `^[a-z][a-zA-Z0-9]*$`: no underscores; except a method marked `@Override`, whose name is the overridden method's and is checked where that is declared (Checkstyle's `MethodName` skips it). Two rules check it, with the same format and different messages, so that each name is reported once:
- **`TestMethodName`**, for a method annotated `@Test`, `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory` or `@TestTemplate`, by simple or qualified name (`@Test` or `@org.junit.jupiter.api.Test`), written among the method's modifiers (one written after its type parameters, `<T> @Test void`, gets the general message), in a class or as an interface's default method. Its message: `Test method name '<name>' must be plain camelCase, with no underscores (JUnit style: put the sentence in @DisplayName).` This is JUnit's convention, by the user's decision on soliscode/soliscode-test#3: a name such as `toArrayWhenEmptyReturnsEmptyArray`, with the readable sentence in `@DisplayName`. It applies in main code as well, where soliscode-test keeps its contracts, interfaces of test methods.
- **`MethodName`**, for every other method: `Method name '<name>' must be camelCase.`

Each is a `MethodName` module with its own `id`, and a `SuppressionXpathSingleFilter` leaves each one's methods to the other: `MethodName` is suppressed for a `METHOD_DEF` carrying one of the five annotations, `TestMethodName` for one carrying none. A finding prints with the `id` in brackets, `[TestMethodName]` or `[MethodName]`.

Other methods in test code (helpers, `@BeforeEach` and other lifecycle methods, `@MethodSource` factories, and tests under an annotation of the child's own that carries one of the five, such as soliscode-test's `@ConcurrencyTest`, a `@RepeatedTest`) follow `MethodName`, the same rule as in main code. Until #2, `MethodName` was off for every file under `src/test/` (a `SuppressionSingleFilter` on the path), so any name passed there. That suppression is removed, not narrowed: a helper in test code is an ordinary method; a narrower exception would have to name the annotations a test may carry and would miss a composed one, so an underscore name under `@ConcurrencyTest`, or on a test whose `@Test` was forgotten, would pass; and a rule that depends on where a file is would treat the same contract method differently in soliscode-test's `src/main` and a child's `src/test`. A composed annotation's tests are reported as `[MethodName]`, with the general message: the rule recognises the five JUnit annotations by name, not what an annotation is annotated with.

`test-method-name-finding` (two underscore names in test code, under `@Test` and `@org.junit.jupiter.api.Test`, each `[TestMethodName]`, and an underscore helper there, `[MethodName]`) and `test-method-name-main-finding` (one under `@Test` on an interface's default method in main code) show the rules fail; `passing`'s test, `greetReturnsGreeting`, shows a camelCase test method pass.

The plugin finds the file on its class path, where the parent puts `soliscode-build-tools` as a plugin dependency, at the parent's own version. A child cannot point Checkstyle at another file without overriding the plugin's configuration in its own POM, which is a change to a gate.

### Javadoc

The gate runs `javadoc-no-fork` at `verify` with `doclint` all and `failOnWarnings`, so a missing comment fails the build. The site's Javadoc report uses the stylesheet unpacked from soliscode-build-tools ([architecture.md](../system/architecture.md), section 3) and MathJax from `cdn.jsdelivr.net`.

### ErrorProne and NullAway

A module opts in with an empty `.errorprone` file in its root, which activates the `error-prone` profile for it. The profile configures the compiler's `default-compile` execution, so main sources only; tests are not checked. `-XDcompilePolicy=simple`, `--should-stop=ifError=FLOW`, and `-Xplugin:ErrorProne` with `-XepDisableWarningsInGeneratedCode`, `-XepExcludedPaths:.*/target/generated-sources/.*`, `-Xep:InvalidBlockTag:OFF` (the user's decision on soliscode-quant#5: it flags `@complexity`, which the Javadoc gate checks), `-Xep:NullAway:ERROR` and `-XepOpt:NullAway:AnnotatedPackages=com.soliscode,org.soliscode` (every SolisCode package, under both prefixes the libraries use; soliscode-test's is `org.soliscode.test`). `failOnWarning`, `showWarnings` and `failOnError` are literal `true` and `skipMain` literal `false`, so `-Dmaven.compiler.failOnWarning=false`, `-Dmaven.compiler.failOnError=false` or `-Dmaven.main.skip=true` cannot turn them off and a WARNING-level check fails the build (`errorprone-finding` shows it, with the WARNING `ReferenceEquality`). NullAway runs in its standard mode, not its JSpecify mode.

ErrorProne runs inside javac, in Maven's JVM, and needs packages of `jdk.compiler` that the JDK does not export: the child's `.mvn/jvm.config` opens them (below).

### Coverage

JaCoCo's agent is prepared in every module. In a module with `src/main/java`, the `coverage` profile runs `report` (`target/site/jacoco/`) and `check` at `verify`: the module as a whole (`BUNDLE`), `LINE` covered ratio at least `jacoco.minimum.coverage`. The parent sets no default, and the profile's enforcer rule fails a module without one at `validate`, with a message, instead of letting JaCoCo fail later on an unresolved `${jacoco.minimum.coverage}`. `-Djacoco.check.skip=true` skips the check alone, for a build that runs no tests (a child's install gate); a full verify never passes it. `-Djacoco.haltOnFailure=false` would demote the check, and is never used.

### Licenses

Built (#3). Every dependency of a child must be under an OSI-approved licence, and must name its licence in its POM: the SolisCode libraries are Apache 2.0, and what they ship and test with should be open source by the OSI's definition (the user's decisions of 2026-11-08, on #3).

**The plugin.** The MojoHaus License Maven Plugin (`org.codehaus.mojo:license-maven-plugin`) 2.6.0, goal `add-third-party`, execution `license` at `validate`. It reads the `<licenses>` of every dependency's POM, maps each licence name through the merge file to one name, and fails the build if a name is not on the allowed list (`failOnBlacklist`) or a dependency names no licence (`failOnMissing`). It checks dependencies only: the Maven plugins and their own dependencies are not checked.

**What it checks.** Every dependency the module resolves, transitive ones included, in every scope (`compile`, `provided`, `runtime` and `test`; the user's decision: test dependencies too), optional ones included. The plugin skips the `system` scope whatever its filters say (`DefaultThirdPartyTool.addLicense` returns for it), so the enforcer bans that scope in every module instead (the user's decision on #3): a jar named by a `systemPath` has no POM to read. A dependency whose POM lists several licences passes if one of them is allowed, as Maven reads `<licenses>`. A dependency whose POM Maven cannot build (invalid, or with a parent that cannot be resolved) is left out with the plugin's warning `Unable to obtain POM for artifact`: a known limit, since the plugin has no switch to fail on it. A missing POM is not this case: Maven gives the dependency a stub POM, with no licence, and it fails.

**Where it runs.** In the profiles `license-main` (activated by `src/main/java`) and `license-test` (by `src/test/java`), which bind the same execution, merged into one in a module with both, as the Checkstyle profiles do. The plugin has soliscode-build-tools on its class path, so it may not run in this project's root, in soliscode-build-tools or in soliscode-parent-it, none of which has Java ([architecture.md](../system/architecture.md), section 3). So it runs in every module with `src/main/java` or `src/test/java`, as Checkstyle does, not in every module with dependencies (the user's decision on #3, which narrows the task's wording): a module with dependencies and neither directory, such as one with resources only, a shade or assembly module that repackages its dependencies, or one whose `sourceDirectory` is elsewhere, is not checked. Every SolisCode module with dependencies has Java sources today. A `pom` module (a child's root, or a module that only aggregates reports) the plugin skips in any case (`acceptPomPackaging` is `false`).

**The files**, in soliscode-build-tools under `soliscode/license/`, beside `soliscode/checkstyle.xml`, and read from the plugin's class path as `classpath:` URLs:

| File | What |
|------|------|
| `allowed-licenses.txt` | The allowed names: the SPDX identifier of every OSI-approved licence, one per line, taken from the SPDX License List (`isOsiApproved`, not deprecated; list version and date in the file's header). 141 today. |
| `license-merges.txt` | One line per SPDX identifier: the identifier, then each spelling a POM uses for that licence (`Apache-2.0\|The Apache License, Version 2.0\|Apache License, Version 2.0\|…`), and the deprecated SPDX identifiers (`GPL-2.0` to `GPL-2.0-only`). Only spellings that name one licence are mapped: `FreeBSD License` (OSI's `BSD-2-Clause`, or SPDX's `BSD-2-Clause-Views`, which is not OSI-approved) and `BSD License` (which BSD licence?) are not, and fail until an override names them; so do the licences with an exception, common in Java (`GPL2 w/ CPE`, `CDDL + GPLv2 with classpath exception`), which are not on the allowed list as such. Two spellings were added for soliscode-market (#5): `Apache 2.0 License` (scala-logging) is `Apache-2.0`, and `Go License` (RE2/J, which gRPC brings) is `BSD-3-Clause`, since Go's licence is one text, the three-clause BSD licence, and RE2/J 1.8's `LICENSE` is that text (checked against the file at its `re2j-1.8` tag, since the jar holds none). Names are matched exactly, case included; a licence with no name is known by its URL, so a URL can be mapped too. Every line is read as a merge, comments included, so a comment line holds no `\|`, and a spelling appears on one line only (the plugin refuses a second, which would fail every child). |
| `license-overrides.properties` | The exceptions: `<groupId>--<artifactId>--<version>=<SPDX identifier>`, each with a comment above it giving the reason (a POM that names no licence, or names it so that no merge can map it, and where the licence was confirmed). A new exception is a change to this file, in a task here, released to the children. None today: every managed dependency, and every dependency they bring, names a licence the merges map (`passing` depends on each of them, so every full verify checks it). |
| `artifact-filters.txt` | No filters: comments only. The parent names it so that a child's `artifactFiltersUrl` cannot add filters. |

The plugin dependency is `com.soliscode:soliscode-build-tools:${revision}`, written in place, as for Checkstyle.

**No switch turns it off.** The parent fixes, as literals in the execution, so that neither a child's property nor its own plugin configuration (which the execution's configuration overrides) changes them:
- `skipAddThirdParty` `false`. The goal has no other skip parameter: `license.skip` belongs to other goals and does nothing here.
- `failOnBlacklist` and `failOnMissing` `true`.
- `force` `true`: otherwise the plugin skips the whole check, failures included, when its `THIRD-PARTY.txt` is newer than the module's `pom.xml`, as on any second build without `clean`.
- `includedLicenses`, `licenseMergesUrl` and `overrideUrl`: the three files above. A child that sets `licenseMergesFile` or `overrideFile` as well fails the build, since the plugin refuses each with its URL counterpart; a child's inline `licenseMerges` is replaced by the URL's.
- `useMissingFile` `false`, so the plugin reads no `missingFileUrl` and no licence files from repositories; and `missingFile` `${project.build.directory}/license/THIRD-PARTY.properties`, a file nothing writes, since the plugin reads this file whenever a dependency names no licence, and its default, `src/license/THIRD-PARTY.properties`, would let a child give its dependencies licences of its own choosing. `${project.build.directory}` is a property of the child's model, as in JaCoCo's data file: it points into the module's own `target/`, which `clean` empties. A child that writes that file before the gate (a plugin of its own at `validate`, or a `<build><directory>` moved onto a committed directory) gets around the gate, and both are on the list of flags never to use.
- The filters: `includedScopes` `compile,provided,runtime,test,system` and `excludedScopes` `none` (no such scope), `includedGroups` and `includedArtifacts` `.*`, `excludedGroups` and `excludedArtifacts` `(?!)` (a pattern that matches nothing), `excludedTypes` `none`, `artifactFiltersUrl` the empty filter file, `includeOptional` and `includeTransitiveDependencies` `true`, `excludeTransitiveDependencies` `false`.
- `addOutputDirectoryAsResourceDir` `false`, so that `target/generated-sources/license/THIRD-PARTY.txt`, the list of dependencies and licences the goal writes, is not packaged into the child's jar.

Open, since no literal can fix them, and on the list of flags never to use: `includedTypes` (no value includes every type), `missingLicensesFileArtifact` (no value means none, and it reads licences for dependencies that name none from another artifact; it could be fixed by having soliscode-build-tools attach an empty licence descriptor for it to read, at the cost of a new plugin in this project's build, which was not judged worth it), and deactivating the profiles, `-P '!license-main'` or `'!license-test'`. `excludedLicenses` and `failIfWarning` are open too, and can only make the check stricter. A licence goal run by hand (`mvn license:add-third-party`) is another execution.

**A finding prints as**, for a licence not on the list:

```
[WARNING] License: '<name>' used by 1 dependencies:
 -<name of the dependency> (<groupId>:<artifactId>:<version> - <url>)
[ERROR] Failed to execute goal org.codehaus.mojo:license-maven-plugin:2.6.0:add-third-party (license) … There are some forbidden licenses used, please check your dependencies.
```

and for a dependency that names none, `There is 1 dependency with no license :` and the dependency as `<groupId>--<artifactId>--<version>`, then the same failure, for the licence `Unknown license`: the plugin checks the allowed list before the missing licences, and gives a dependency with no licence that name, which is not on the list. `failOnMissing` would fail it next, with `There are some dependencies with no license, please fill the file <missingFile>`; that message names the missing file, but the fix is an override in the parent, never a file in the child.

**Shown by** five child projects and four setup projects, which the invoker builds first (`setupIncludes`, `setup-*`) and installs into its test repository, so that nothing comes from outside this repository:
- `setup-license-non-osi`: a `pom` artifact `com.soliscode.it:license-non-osi:1`, inheriting the parent, whose own `<licenses>` (which replace the parent's) name `SolisCode Test Licence, not OSI-approved`.
- `setup-license-none`: a `pom` artifact `com.soliscode.it:license-none:1` with no `<licenses>`. It has no parent, since the parent's Apache 2.0 would be inherited; its one plugin, the install plugin, takes the parent's version through the invoker's filtering (`@maven-install-plugin.version@`).
- `setup-license-apache` and `setup-license-go` (#5): `pom` artifacts `com.soliscode.it:license-apache:1` and `com.soliscode.it:license-go:1`, inheriting the parent, whose own `<licenses>` name `Apache 2.0 License` and `Go License`, the spellings scala-logging and RE2/J use.
- `license-spellings` (#5) depends on `license-apache` and `license-go` at `test` scope and passes. Its `verify.groovy` checks that the gate ran and that `THIRD-PARTY.txt` gives each its identifier on its own line: the line naming `com.soliscode.it:license-apache:1` starts `(Apache-2.0)`, and the one naming `com.soliscode.it:license-go:1` starts `(BSD-3-Clause)`. Without either merge it fails with the forbidden-licence message.
- `license-finding` depends on `license-non-osi` at `test` scope and sets the gate's switches as properties: `license.skipAddThirdParty`, `license.failOnBlacklist`, `license.failOnMissing`, `license.force` (its `prebuild.groovy` first writes a `THIRD-PARTY.txt` newer than `pom.xml`, so that without the parent's `force` the plugin would skip the check), `license.includedLicenses` naming the test licence, `license.licenseMergesUrl`, `license.overrideUrl` and `license.artifactFiltersUrl` pointing at files of its own (a merge and an override that would make the test licence `Apache-2.0`, and filters that exclude it), `license.includedGroups` and `license.includedArtifacts` `nomatch`, `license.includedScopes` `compile`, `license.excludedScopes` `test`, `license.excludedGroups`, `license.excludedArtifacts`, `license.excludedTypes` `pom`, and `license.includeTransitiveDependencies` `false`. Any one of them but the last, if the parent did not fix it, would let the dependency through; the last matters only for a dependency reached transitively. It also sets `includedLicenses`, `excludedScopes` and `failOnBlacklist` in a plugin configuration of its own. It fails with the forbidden-licence message.
- `license-missing-finding` depends on `license-none` at `test` scope and sets the same switches, with `license.useMissingFile`, `license.missingFile` and `license.missingFileUrl` in place of `includedLicenses`, and a `src/license/THIRD-PARTY.properties` (the plugin's default missing file) that names an allowed licence, `Apache-2.0`, for `license-none`, and a merge file of its own with `Apache-2.0|Unknown license`, the worst merge a child could add (it would pass a dependency with no licence on both checks). It fails as a dependency with no licence, which its `verify.groovy` tells from `license-finding`'s failure by the licence name, `Unknown license`, and the dependency's coordinates.
- `system-scope-finding` depends on a jar at `system` scope (written by its `prebuild.groovy`), sets `enforcer.skip` and `enforcer.fail`, and fails on the enforcer's ban, with `A system-scope dependency is not allowed`.
- `passing` depends on every managed library, at `test` scope, and its `verify.groovy` checks that the goal ran, listed each in `THIRD-PARTY.txt`, and left that file out of the jar.

**What a child adds:** nothing. A child that needs a dependency the gate refuses asks for an exception here.

**In a multi-module child**, the goal resolves the module's dependencies at `validate`. A module that depends on a sibling resolves the sibling's jar, which the reactor builds first in any build that reaches `compile`; a `test-jar` dependency on a sibling resolves only once the sibling has reached `test-compile` (none of the SolisCode children has one). `mvn validate` alone in such a child fails, since the sibling has no jar or classes yet and the module's dependencies cannot be resolved (`Could not resolve dependencies … Could not find artifact <sibling>`), unless the sibling is installed in `~/.m2`. Before #3 nothing at `validate` needed those files. Shown on a two-module child built against this build's test repository (`mvn validate` fails, `mvn compile` passes), not in a child project here.

### Dependency check

Advisory, on request: `NVD_API_KEY=<key> mvn -B -P dependency-check -DskipTests verify` in a child runs the `aggregate` goal and writes `target/dependency-check-report.html`. The key is read from the environment, never written in a file. It is not run in this project (it has no dependencies of its own) and not in the child projects, since it needs the key and downloads the NVD database. Not checked yet: whether, in a child with several modules, the goal runs once at the root or once per module (it is inherited, and is an aggregator goal).

### Flags never to use

Without the user's approval in the current session, here or in a child: `-Dinvoker.skip=true` in a verify, `-DskipTests` or `-Djacoco.skip=true` in a full verify, `-Dcheckstyle.skip=true`, `-Dmaven.javadoc.skip=true`, `-Denforcer.skip=true` (fixed in the gates, but never used), a property, `-D` or plugin configuration that narrows a gate (Checkstyle's `includes`, `excludes`, `suppressionsLocation`, `violationIgnore`; the enforcer's `rulesToSkip`; Javadoc's `excludePackageNames`, `skippedModules`; the licence plugin's `includedTypes`, `missingLicensesFileArtifact`, or a licence list or exception of the child's own), a plugin of a child's own that writes under `target/license/`, or a `<build><directory>` outside `target/`, a `system`-scope dependency, `-P '!error-prone'`, `'!checkstyle-main'`, `'!checkstyle-test'`, `'!coverage'`, `'!license-main'` or `'!license-test'`, or an ErrorProne option that turns a check off or demotes it, `-DforkCount=0`, a command-line `-DargLine`, `-Denforcer.rules`, `-Dmaven.test.skip=true`, `-Dmaven.test.failure.ignore=true` in a gate, `-Djacoco.haltOnFailure=false`, and a `<SuppressionSingleFilter>` for one file in `checkstyle.xml`. `-DskipTests` is fine for a child's install gate. The parent has no property that demotes a check, and none is added.

## What a child adds

Built (#1). A child that inherits the parent gets every gate. In its own repository it adds only this, which is what the `passing` child project adds:

1. **The parent**, from `~/.m2`:

   ```xml
   <parent>
     <groupId>com.soliscode</groupId>
     <artifactId>soliscode-parent</artifactId>
     <version>0.1.3</version>
     <relativePath/>
   </parent>
   ```

   A multi-module child sets it in its root POM, and each module names the child's root as its parent.
2. **Its own `revision`** in its root POM's properties, if it uses `${revision}` as its version (as soliscode-quant does): the parent's `revision` (`0.1-SNAPSHOT`) is inherited otherwise.
3. **`.mvn/jvm.config`** at its root, for ErrorProne, exactly:

   ```
   --add-exports jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED
   --add-exports jdk.compiler/com.sun.tools.javac.file=ALL-UNNAMED
   --add-exports jdk.compiler/com.sun.tools.javac.main=ALL-UNNAMED
   --add-exports jdk.compiler/com.sun.tools.javac.model=ALL-UNNAMED
   --add-exports jdk.compiler/com.sun.tools.javac.parser=ALL-UNNAMED
   --add-exports jdk.compiler/com.sun.tools.javac.processing=ALL-UNNAMED
   --add-exports jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED
   --add-exports jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED
   --add-opens jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED
   --add-opens jdk.compiler/com.sun.tools.javac.comp=ALL-UNNAMED
   ```

   Without it, a module with `.errorprone` fails to compile with an `IllegalAccessError` from ErrorProne.
4. **An empty `.errorprone` file** in each module whose main sources ErrorProne and NullAway should check: every module with main code.
5. **`jacoco.minimum.coverage`** in each module with `src/main/java`: the line coverage its tests must keep, a ratio such as `0.60`. Without it the build fails at `validate`.
6. **Its dependencies, without versions** for what the parent manages ([dependency-management.md](dependency-management.md)); with versions for the SolisCode libraries it uses.
7. **`.flattened-pom.xml` in its `.gitignore`**: the flatten plugin writes one in each module's root on every build.

Extra JVM flags for a child's tests (an `--add-opens`, say) go in the `argLine` property, `<argLine>--add-opens …</argLine>` under `<properties>`, or in Surefire's configuration as `<argLine>@{argLine} --add-opens …</argLine>`. Never as a plain `<argLine>` in Surefire's configuration: that replaces the JaCoCo agent JaCoCo adds to `argLine`, the tests write no `jacoco.exec`, and the coverage check passes without checking.

What a child does not add: the Checkstyle rules, the Javadoc stylesheet, plugin versions, `maven.compiler.release`, or any Surefire, Javadoc or JaCoCo configuration.

## Tests in a child

Built (#1), inherited from soliscode-quant: Surefire 3.6.1 with the JUnit 5 tree reporter 2.2.0 (which works with JUnit 6) runs the classes named `**/*Test.java` and no others; JUnit runs no abstract class. So a test class ends in `Test`, an abstract base class of tests that ends in `Test` begins with `Abstract`, and a helper that is not a test does not end in `Test`. A test method has a plain camelCase name, with the readable sentence in `@DisplayName` (Built, #2: "Method names, in test code too", above).

## Releases

Built (#1). The version scheme is in [RELEASES.md](../../../RELEASES.md). The reactor's version is `${revision}`, `0.1-SNAPSHOT` by default; the flatten plugin (`resolveCiFriendliesOnly`) writes each installed POM with `${revision}` resolved, in the version and in `soliscode-build-tools.version`.

### The record of a green build

`scripts/verify.sh` takes no arguments. It refuses to run if `MAVEN_ARGS` is set, since Maven would add it to the build, or if `MAVEN_OPTS`, `JAVA_TOOL_OPTIONS`, `_JAVA_OPTIONS` or `JDK_JAVA_OPTIONS` sets a property, which the JVM would pass to Maven; `release.sh` refuses the same. The invoker's skip settings are literal in `soliscode-parent-it`, so `invoker.skip` skips no child project by any route. It runs the full verify from clean, `mvn -B clean verify`, with its log in `$(git rev-parse --git-common-dir)/soliscode/verify.log` (outside `target/`, which the `clean` deletes), and, if the build is green, records it:
- **Key:** the tree of the working copy when the build started: every tracked file, and every untracked file `.gitignore` does not exclude. The script names it with `git write-tree` from a temporary index (`git read-tree HEAD`, then `git add -A`), so the real index is not touched.
- **Where:** `$(git rev-parse --git-common-dir)/soliscode/verified/<tree>`, inside `.git`: local to the clone, shared by its worktrees, never committed.
- **What:** the date, the commit `HEAD` was at, and the number of child projects. A build is recorded only if every child project under `soliscode-parent-it/src/it/` has a `BUILD-<project>.xml` with `result="success"`: a project that did not run, or did not behave as expected, leaves nothing recorded.
- If the tree changed while the build ran, nothing is recorded, and the script says so.

A branch's green verify counts for its squash merge on `main` when the merge's tree is the branch's working copy. Otherwise there is no record for the merge (never a wrong one), and the `release` skill runs the verify once on `main`.

### `release.sh`

`scripts/release/release.sh --changes <file> [--trailer <line>]...`. `<file>` holds the release's changes as bullets, in the entry format's style, without a heading; the script adds `### Changes`, and refuses a file with a heading line. It runs with `set -euo pipefail`:
1. Refuses unless it runs on `main` with a clean working copy (`git status --porcelain` empty), and `<file>` exists and is not empty.
2. Finds the version: `0.1.N`, one past the highest tag of the form `v0.1.<digits>`, or `0.1.1` if there is none. The old `v1.0.*` tags are not counted. Refuses if `v0.1.N` exists.
3. Refuses unless a record of a green build exists for `HEAD`'s tree, and says to run `scripts/verify.sh`.
4. Builds and installs the release from clean: `mvn -B -Drevision=0.1.N clean install`. The child projects run again, against `0.1.N`, so the artifacts installed are the ones just tested. If the build fails, nothing has been written but `target/` and perhaps some of the release's artifacts in `~/.m2`, which a re-run overwrites.
5. Writes the release's entry to `RELEASES.md`: the version and date, `HEAD`'s commit, the number of child projects from the record, the install coordinates, and `### Changes` followed by the contents of `<file>`. The entry takes the place of the `## Unreleased` section's contents (up to the next `## ` heading or the end), and an empty `## Unreleased` stays above it, so the next tasks' changes go there and entries stay newest first; without an `## Unreleased`, the entry goes above the newest release's entry. The line "No release has been made yet." is removed.
6. Commits `RELEASES.md` alone as `Release 0.1.N`, with the `--trailer` lines given (each `--trailer <line>` adds one line to the commit's trailer paragraph; the `release` skill passes the session's `Co-Authored-By:`), through the pre-commit hook, which runs no Maven for it; then tags that commit `v0.1.N`, annotated. Nothing is pushed.

Failures: if step 5 or the commit fails, or the script is interrupted then, a trap restores `RELEASES.md` from `HEAD`, so a re-run starts clean. If the tag fails after the commit, the script prints the `git tag -a` command to run by hand.

## Git hooks

Built (#1). `scripts/install-git-hooks.sh` points the clone at `scripts/git-hooks/` (`git config core.hooksPath scripts/git-hooks`). Run it once per clone. The hooks start Maven: don't commit while a background build is running.

- **pre-commit** builds when the commit stages a build file (the root `pom.xml`, `.mvn/`, anything under `soliscode-build-tools/` or `soliscode-parent-it/`), or when `HEAD`'s tree has no pre-commit record (a commit made with `--no-verify`, or the first after the hooks are installed). The build is `mvn -B -q -pl .,soliscode-build-tools -Djacoco.skip=true package`: the POMs parse, the enforcer passes, and the jar builds, in seconds. The child projects are left to the full verify. Maven builds the working copy, not the index, so the hook refuses a commit that leaves a build file unstaged or untracked. When the hook passes, with or without a build, it records the staged tree in `$(git rev-parse --git-common-dir)/soliscode/pre-commit/<tree>`.
- **pre-push** refuses a push to `refs/heads/main` unless every commit it sends has a tree with a pre-commit record: unless each passed the pre-commit hook here. A commit made with `--no-verify` cannot be pushed to `main` until it is committed again with the hook (`git commit --amend --no-edit`). Pushes to other refs are not checked; only `main` is pushed.

## Site and reports

Built (#1). `mvn site` in a child produces the project reports, Javadoc (with the build-tools stylesheet), the Surefire report, the source cross-reference, the Checkstyle report (from `soliscode/checkstyle.xml`: per module, and the aggregate in an aggregator) and, in each module with main code whose tests ran, a JaCoCo coverage report (#6). The aggregate reports (Javadoc, JXR, Checkstyle) are inherited, so a child's root produces them.

**Coverage in the site** (Built, #6). The site's JaCoCo report is JaCoCo's `report`, per module, not `report-aggregate`:
- **Each module with main code whose tests ran** gets a "JaCoCo" page, `jacoco/index.html` in its site (`target/site/en/jacoco/`, since the site has the one locale `en`). It reads the module's own `target/jacoco.exec` and its own classes, the same data and classes the coverage profile's `report` (`target/site/jacoco/`, at `verify`) and the coverage gate's `check` read, so it gives the same counts. The parent fixes the data file of both reports as a literal, `${project.build.directory}/jacoco.exec`, as it does for `prepare-agent` and `check`, so that `-Djacoco.dataFile` cannot point a report at other data than the gate's (#6).
- **`mvn site` runs the tests itself.** The site's Surefire report (maven-surefire-report-plugin's `report`, not `report-only`) forks the lifecycle to `test`, so the site runs `prepare-agent` and the tests before any report is made, and the JaCoCo report has data after `mvn site` and `mvn clean site` alike. In `mvn verify site` the fork finds the tests already run (`Skipping execution of surefire because it has already been run for this configuration`) and the report reads the data `verify` wrote. In `mvn site` after a separate `mvn verify`, the tests run again and their data is appended to `jacoco.exec`; the lines they run are the same, so the counts are too.
- **A module without tests or classes gets no page**, a multi-module child's root and any other `pom` module included. `report` checks, in order, `jacoco.skip`, the data file and the classes directory, and skips itself at the first that fails: at a root, which runs no tests, that is the data file (`Skipping JaCoCo execution due to missing execution data file.`). A module with main code and no tests has no data either, and its coverage check passes without checking, as before.
- **No whole-library report** (the user's decision on #6). A multi-module child's root shows no coverage. The root has no classes, and `report-aggregate` reports the modules a project depends on; a root cannot depend on its own modules, since each module's parent is the root and Maven refuses the cycle. A whole-library report needs a separate module that depends on every other module, which every multi-module child would have to add. Coverage per module is what the coverage gate checks.
- **What a child sees** (`RELEASES.md`, `## Unreleased`, #6): the site's "JaCoCo Aggregate" page (`jacoco-aggregate/`) is replaced by "JaCoCo" (`jacoco/`), with the module's coverage; a multi-module root has no coverage page. A child adds nothing.
- **Why not `report-aggregate`** (the cause, from jacoco-maven-plugin 0.8.16's descriptor and `ReportAggregateMojo`): it takes classes from the project's direct dependencies in the reactor (scopes `compile`, `runtime`, `provided`), and the project's own classes only when `includeCurrentProject` is `true` (default `false`); it loads every `target/*.exec` of the project and of those dependencies, `test` scope included. Until #6 the site had it alone, so a single-module child, a multi-module root and a module that depends on no sibling reported no classes, and a module that depends on a sibling reported only the sibling's classes, with both modules' tests counted. `includeCurrentProject` would add the module's own classes but keep the siblings' in the same report, with the tests of both counted, which is no module's coverage and not what the gate checks.

Every full verify builds the site of the child project `passing` and checks three of these: that its Javadoc uses the build-tools stylesheet, that it has a Checkstyle report, and that its JaCoCo report lists its classes with non-zero coverage and the same counts as the `verify` report, with no `jacoco-aggregate/` beside it (#6). The child project `multi-module-site` (#6), a root and two modules, `core` and `app`, `app` depending on `core` and its tests calling `core`, builds `clean site` and checks that each module's JaCoCo report lists its own classes alone, with the line counts its tests give, and that the root has no `jacoco/` directory in its site, and that no site in it has a `jacoco-aggregate/`. Its `core` sets `jacoco.dataFile` to another file, as a property, and its report still has the counts: the site's report reads the literal data file. `coverage-finding`, which sets the same property, checks that its `verify` report was written from `target/jacoco.exec` (#6). Known: each page's breadcrumb links to the parent's site at a path that does not exist (the site plugin resolves the parent's uninterpolated `${project.baseUri}` against the child's URL); the site is not a gate, and no task is filed for it. This project's own site has only the project reports, and needs soliscode-build-tools installed first, since the root unpacks it at `pre-site` ([architecture.md](../system/architecture.md), section 3).

## What the build does not have

- No CI pipeline (`.gitlab-ci.yml`): the gates run locally (constitution section 4.2).
- No deployment to a remote repository and no signing: releases are installed in `~/.m2` only.
