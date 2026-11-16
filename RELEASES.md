# SolisCode Parent releases

## The version scheme

- `main` is `0.1-SNAPSHOT`.
- A release is `0.1.N`: one past the highest `v0.1.*` tag, starting at `0.1.1`. It is tagged `v0.1.N`.
- A release is installed into the local Maven repository (`~/.m2`) as `com.soliscode:soliscode-parent:0.1.N` (a POM) and `com.soliscode:soliscode-build-tools:0.1.N` (a jar), always together and at the same version: the parent's gates read the build-tools jar of its own version.
- The tag `v0.1.N` covers the Claude Code plugin `soliscode` too (since #13): on the tag the plugin's version is `0.1.N` and its marketplace is named `soliscode-0.1.N`; on `main` the plugin has no version (`0.1-SNAPSHOT`) and the marketplace is `soliscode-main`. A child pins the plugin to the tag of its parent version ([claude-plugin.md](docs/design/reference/claude-plugin.md)).
- Before 1.0.0, releases are local for the Maven artifacts: nothing is deployed to a remote repository. Since #13 each release's tag is pushed to GitLab, so that a child can fetch the plugin at it. From 1.0.0, a release also deploys the artifacts to a remote repository (the user's decision on #13; not set up yet).
- A release is made only when the user runs `/release`, or a task's acceptance list asks for one, never on a merge (the `release` skill).
- A child moves to a release by setting the version in its `<parent>`. A child on `0.1-SNAPSHOT` builds with whatever was last installed from this repository's working copy.

The old `org.soliscode:soliscode-parent` releases, `1.0.0` to `1.0.5` (tags `v1.0.0`–`v1.0.5`, made by semantic-release), are not part of this scheme, and their tags stay. Their history is in git (`CHANGELOG.md` up to commit `ca2ad58`).

Built (#1): the POM's version is `${revision}`, `0.1-SNAPSHOT` unless a release sets it, and the flatten plugin installs each POM with the version resolved. `scripts/release/release.sh` makes and records a release; it needs a green full verify recorded by `scripts/verify.sh` for the tree it releases ([build-and-test.md](docs/design/reference/build-and-test.md), "Releases").

## Entry format

Each release gets an entry, newest first, written by `release.sh`:

```markdown
## 0.1.N — YYYY-MM-DD

Commit `<hash>`. Full verify: <n> child projects, all as expected.

Install coordinates: `com.soliscode:soliscode-parent:0.1.N` (pom) and `com.soliscode:soliscode-build-tools:0.1.N`.

### Changes
- **<What a child sees, in one sentence> (T-####).** <Detail: the version, gate, property or file, the old and new behaviour, and what the child must do.>
```

As a task merges, it adds what a child will see differently under `## Unreleased`, below: a changed version, a gate added or made stricter, a new requirement on children, a removed property or profile. At a release, the `release` skill writes the release's changes to a file, as bullets without a heading, starting from those under `## Unreleased`, and `release.sh --changes <file>` puts the release's entry, made from that file, in place of `## Unreleased`'s contents, leaving an empty `## Unreleased` above it for the next tasks.

## Unreleased

- **Checkstyle limits how complex and how long a method may be (T-0016).** Three rules join `soliscode/checkstyle.xml`, as errors in main and test code: `CyclomaticComplexity` at most 15, with each `case` of a `switch` counted; `NPathComplexity` (the number of paths through a method) at most 500; and `MethodLength` at most 200 lines, from the opening brace to the closing one. The two complexity rules also check `static` and instance initializers. A method over a limit fails the build at `validate`, as `[CyclomaticComplexity]`, `[NPathComplexity]` or `[MethodLength]`, and the site's Checkstyle report lists it. The fix is to split the method; nothing suppresses the rule for one method or file. After moving to this release, `mvn -B validate` lists your methods over a limit (`mvn -B compile` in a library with several modules, where the build lists each module's as it reaches it, so fix them module by module); a count on 2026-11-16 found 16 methods to fix in soliscode-test, 3 in soliscode-common, 12 in soliscode-quant and 233 in soliscode-market. The guide's Checkstyle page has examples and fixes.
- **The plugin's session hook reports a plugin loaded from a working copy of soliscode-parent (T-0014).** A child whose `soliscode` plugin comes from a clone of this repository, by `--plugin-dir <clone>/claude-plugin` or because a clone on the same machine was set up for the Claude desktop app and took the marketplace name `soliscode-main` (one per user, the one added last wins), is told it does not match: to start Claude Code without `--plugin-dir`, or else to run the two install commands again. A child on a release from GitLab is not affected. The user guide's Claude Code page also says how to use the plugin in the desktop app: nothing new for a child on a release.

## 0.1.8 — 2026-11-11

Commit `7fedbf2`. Full verify: 47 child projects, all as expected.

Install coordinates: `com.soliscode:soliscode-parent:0.1.8` (pom) and `com.soliscode:soliscode-build-tools:0.1.8`.

### Changes
- **The Claude Code skills, reviewers, hooks and shared rules come as a plugin, `soliscode`, released with the parent (T-0013).** The tag of each release from this one on holds the plugin at the release's version, in a marketplace named `soliscode-<release>`. A library turns it on in the task that moves it onto the plugin: in `.claude/settings.json` it names the marketplace `soliscode-<release>` (a `git` source, `https://gitlab.com/soliscode/soliscode-parent.git`, at `ref` `v<release>`) and enables `soliscode@soliscode-<release>`, and removes its `hooks` block; it removes its copies of `protect-generated.py`, `guard-maven-settings.py`, `review-standard.md`, the `code-reviewer` and `design-reviewer` agents and the `proceed`, `commit-and-merge`, `gitlab-task` and `codex-review` skills; it adds `.claude/soliscode-project.md` with its GitLab project, labels, documents to read and review focus; it trims its `CLAUDE.md` to what is its own and points its `AGENTS.md` at the plugin's copy; and each person runs `claude plugin marketplace add https://gitlab.com/soliscode/soliscode-parent.git#v<release>` and `claude plugin install soliscode@soliscode-<release> --scope project` once. From then on, the `<parent>` version and the plugin pin move together, in one commit; the plugin's session hook says so when they differ. The plugin also brings a hook that asks the user before a command on the approval list (`-DskipTests` in a verify, `-Dcheckstyle.skip`, a gate's profile turned off, and the rest), and `-Djacoco.minimum.coverage` on the command line joins that list. The build is unchanged: a library that does not turn the plugin on builds as before. The user guide's page [Claude Code: the shared plugin](docs/guide/10-claude-code.md) walks through it.

## 0.1.7 — 2026-11-09

Commit `0f2e1cc`. Full verify: 47 child projects, all as expected.

Install coordinates: `com.soliscode:soliscode-parent:0.1.7` (pom) and `com.soliscode:soliscode-build-tools:0.1.7`.

### Changes
- **The licence gate recognises OSHI's licence name (T-0012).** `SPDX-License-Identifier: MIT`, the name `com.github.oshi:oshi-parent:6.8.0` gives OSHI's licence (`oshi-core` inherits it), an SPDX tag line naming one licence, is mapped to `MIT`. A dependency that names it no longer fails the gate; `THIRD-PARTY.txt` lists it as `MIT`. A child adds nothing.

## 0.1.6 — 2026-11-09

Commit `d09642d`. Full verify: 46 child projects, all as expected.

Install coordinates: `com.soliscode:soliscode-parent:0.1.6` (pom) and `com.soliscode:soliscode-build-tools:0.1.6`.

### Changes
- **The gate guard refuses a setting the parent fixes given twice in a gate's execution** (#10). Maven keeps both elements, a second one after the parent's value or one added with `combine.children="append"` on the execution's `<configuration>`, and the plugin reads the last; before this, a child could turn each gate off or demote it this way (`skip`, `haltOnFailure`, a second `compilerArgs` without ErrorProne) and the guard passed. A child that appended a fixed setting to a gate execution this way had that gate changed, and now fails at `validate` with `The <gate> gate's execution <id> repeats a setting soliscode-parent fixes there`. To fix it, remove the second element; to add to a list, put `combine.children="append"` on the list element (`<compilerArgs combine.children="append">`), not on `<configuration>`. The guard's executions `soliscode-guard` and `soliscode-guard-coverage` now run before `soliscode-enforcer` and `soliscode-coverage-minimum`. The list per execution is in `build-and-test.md`, "What a child cannot change", "A repeated setting".
- **The gate guard refuses Surefire's `forkCount` 0 and an `argLine` without `@{argLine}` with an attribute on the element too** (#10), such as `<forkCount combine.self="override">0</forkCount>`; before this they got past it, and the tests ran without JaCoCo's agent, so the coverage check passed on no data. A child with one of these fails at `validate`; put its JVM flags after `@{argLine}`, or in the `argLine` property.
- **The coverage gate leaves out generated classes** (#11). The check, its report and the site's JaCoCo report leave out every class in a package with a part named `generated`, `artiogen` or `jmh_generated` (`excludes` `**/generated/**`, `**/artiogen/**`, `**/jmh_generated/**`): SBE's codecs, Artio's FIX codecs and JMH's classes, which a child does not write or test, and which JaCoCo counted, since none of these generators adds an annotation JaCoCo's own filter skips. Everything else is measured as before. A child adds nothing; its ratios rise where it has such classes, and it may raise `jacoco.minimum.coverage` to what its own code reaches (soliscode-market's market-transport: 0.28 with SBE's codecs counted, 0.85 without). Hand-written code in such a package is not measured: don't put any there. The gate guard holds the check's and the report's `excludes` to the parent's list, in one list. **New:** it also refuses an `includes` or an `excludes` of a child's own in `soliscode-coverage-report`, which it allowed before, so that the report shows what the check checked; a child with one there fails at `validate` with `The coverage gate's execution soliscode-coverage-report was changed`, and removes it. A generator that writes into another package needs a change to the parent.

## 0.1.5 — 2026-11-08

Commit `6c28cb2`. Full verify: 35 child projects, all as expected.

Install coordinates: `com.soliscode:soliscode-parent:0.1.5` (pom) and `com.soliscode:soliscode-build-tools:0.1.5`.

### Changes
- **The Javadoc gate leaves out JMH's generated classes (T-0009).** JMH's annotation processor writes classes with no doc comments into a `jmh_generated` package beside each benchmark, under `target/generated-sources/annotations`, which the gate read as a source root: a module with JMH benchmarks in its main code failed with a `no comment` warning for each. The gate now leaves every file under a `jmh_generated` directory out of what it documents and checks (`sourceFileExcludes` `**/jmh_generated/**`). Hand-written code, and other generated code (such as SBE codecs from a root build-helper adds), is checked as before, and code that uses a generated class still resolves. The gate guard still refuses any `sourceFileExcludes` but the parent's, a second list included. A child adds nothing; a library moving onto the parent that left `jmh_generated` out of doclint itself (`-Xdoclint/package:-…jmh_generated`) removes that setting, which the guard refuses.

## 0.1.4 — 2026-11-08

Commit `1c2dae8`. Full verify: 31 child projects, all as expected.

Install coordinates: `com.soliscode:soliscode-parent:0.1.4` (pom) and `com.soliscode:soliscode-build-tools:0.1.4`.

### Changes
- **The site shows each module's coverage (T-0006).** The site's "JaCoCo Aggregate" page (`jacoco-aggregate/`), which listed no classes in a single-module library and only a sibling's classes in a module that depends on one, is replaced by "JaCoCo" (`jacoco/`): the module's own classes, with the same counts as the report `verify` writes (`target/site/jacoco/`) and the coverage gate checks. `mvn site` runs the tests itself, so the page has data after `mvn clean site` too. A multi-module library's root has no coverage page: it has no classes, and a whole-library report would need a module of its own. Both reports now read `target/jacoco.exec` whatever `jacoco.dataFile` says. A child adds nothing.
- **A child can no longer change a gate through its own plugin configuration (T-0007).** A new gate guard (enforcer executions at `validate`) fails the build, naming the gate, when a child sets a gate plugin's version (in `pluginManagement`, `plugins`, or a property of the parent's such as `maven-checkstyle-plugin.version` or `checkstyle.version`), the plugin's dependencies, or a setting that decides what the gate checks, at plugin level or in an execution of the gate's id. It also refuses the settings that narrow a gate (Checkstyle's `includes`, `excludes`, suppressions, `violationIgnore` and inline `checkstyleRules`; Javadoc's `excludePackageNames`, `skippedModules`, `sourcepath` and doclet settings; the coverage check's `includes` and `excludes`; the licence plugin's `includedTypes` and `missingLicensesFileArtifact`; ErrorProne and javac options that turn a check off, demote it or hide warnings, `-nowarn` among them), as configuration or as a property, `-D` or JVM property. On Surefire it refuses an `argLine` without `@{argLine}`, a `forkCount` of 0 and a command-line `argLine`. `-Denforcer.skipRules`, `-Denforcer.rules` and `-Drules` no longer change which enforcer rules run. The gate executions are renamed `soliscode-<gate>` (`validate`, `enforce`, `enforce-coverage-minimum`, `javadoc`, `license`, `default-prepare-agent`, `report` and `check` before), so a child's own execution of one of those ids now runs beside the gate. **What a child must change:** remove any version, dependency or setting of its own for a gate's plugin (`maven-checkstyle-plugin`, `maven-javadoc-plugin`, `maven-compiler-plugin`, `jacoco-maven-plugin`, `maven-enforcer-plugin`, `license-maven-plugin`) and any narrowing property; a plain `<argLine>` in Surefire's configuration becomes the `argLine` property or `@{argLine} <flags>`; extra checks go in an execution of the child's own id, with everything they need inside it; an annotation processor goes in `default-compile`'s `annotationProcessorPaths` with `combine.children="append"`. The full list is in `build-and-test.md`, "What a child cannot change".
- **The licence gate recognises JMH's licence name (T-0008).** `GNU General Public License (GPL), version 2, with the Classpath exception`, the name JMH 1.37 (`jmh-core`, `jmh-generator-annprocess`) gives its licence, SPDX `GPL-2.0-only WITH Classpath-exception-2.0`, is mapped to `GPL-2.0-only`: the allowed list holds licences, not exceptions, and the Classpath exception only adds permissions. A dependency that names it no longer fails the gate; `THIRD-PARTY.txt` lists it as `GPL-2.0-only`. A child adds nothing.

## 0.1.3 — 2026-11-08

Commit `16c0c08`. Full verify: 17 child projects, all as expected.

Install coordinates: `com.soliscode:soliscode-parent:0.1.3` (pom) and `com.soliscode:soliscode-build-tools:0.1.3`.

### Changes
- **The licence gate recognises two more spellings of allowed licences (T-0005).** `Apache 2.0 License` is mapped to `Apache-2.0` (scala-logging uses it), and `Go License` to `BSD-3-Clause` (RE2/J, which gRPC brings: its licence is Go's, the three-clause BSD licence). A dependency that names either no longer fails the gate. A child adds nothing.

## 0.1.2 — 2026-11-08

Commit `7735ead`. Full verify: 14 child projects, all as expected.

Install coordinates: `com.soliscode:soliscode-parent:0.1.2` (pom) and `com.soliscode:soliscode-build-tools:0.1.2`.

### Changes
- **Test methods have plain camelCase names, in main and test code, and so does every other method in test code (T-0002).** A method annotated `@Test`, `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory` or `@TestTemplate` (by simple or qualified name, in a class or as an interface's default method) must match `^[a-z][a-zA-Z0-9]*$`; Checkstyle reports one that does not as `[TestMethodName]`: `Test method name '<name>' must be plain camelCase, with no underscores (JUnit style: put the sentence in @DisplayName).` Checkstyle's `MethodName` is no longer off under `src/test/`, so helpers, lifecycle and factory methods there, and tests under a composed annotation of the child's own, are held to camelCase too (`[MethodName]`). A child renames each method with an underscore in its name (one marked `@Override` is not reported: its name is checked where it is declared), such as `greet_name_returnsGreeting` to `greetReturnsGreeting`, and puts the readable sentence in `@DisplayName` ([build-and-test.md](docs/design/reference/build-and-test.md), "Method names, in test code too").
- **A licence gate: every dependency must name an OSI-approved licence (T-0003).** The MojoHaus License Maven Plugin 2.6.0 runs `add-third-party` at `validate` in each module with `src/main/java` or `src/test/java` (the `license-main` and `license-test` profiles), and fails the build on a dependency, in any scope, test included, transitive or optional, whose licence is not OSI-approved, or whose POM names none. The allowed licences (the SPDX identifiers of every OSI-approved licence), the spellings mapped to them and the exceptions are in `soliscode-build-tools`, under `soliscode/license/`; a child adds nothing, and cannot change them: the plugin's switches, lists and filters are literals in the gate's execution. A dependency that fails needs an exception in the parent, with its reason, in a task here. The goal writes `target/generated-sources/license/THIRD-PARTY.txt`, which is not packaged. In a multi-module child, `mvn validate` alone now fails in a module that depends on a sibling not installed in `~/.m2`, since the gate resolves the sibling's jar; a build that reaches `compile` is not affected (one that depends on a sibling's `test-jar` needs `test-compile`).
- **No `system`-scope dependency (T-0003).** The enforcer refuses one at `validate` in every module, a transitive one included, since the licence gate cannot check it (the plugin skips that scope). A child that has one depends on an artifact from a repository instead.

## 0.1.1 — 2026-11-07

Commit `a29a244`. Full verify: 7 child projects, all as expected.

Install coordinates: `com.soliscode:soliscode-parent:0.1.1` (pom) and `com.soliscode:soliscode-build-tools:0.1.1`.

### Changes
- **A new parent: `com.soliscode:soliscode-parent`, with `com.soliscode:soliscode-build-tools` (T-0001).** It replaces `org.soliscode:soliscode-parent` 1.0.x. A child changes its `<parent>` to `com.soliscode:soliscode-parent` at `0.1.N`, with an empty `<relativePath/>`. It takes over the build of soliscode-quant's root POM at `4b76c3a`: every plugin and third-party version, the gates and the site. The old resources jar (`soliscode-parent-*-resources.jar`, with `checkstyle.xml`, `checkstyle-suppressions.xml`, `.releaserc.json` and `commitlint.config.js`) is gone; the Checkstyle rules and the Javadoc stylesheet are in `soliscode-build-tools`, which the parent reads itself, so a child names neither.
- **Java 25 and Maven 3.9 (T-0001).** `maven.compiler.release` is 25 (was 23), and the enforcer refuses an older JDK or Maven, a dependency graph that does not converge, and a class in two artifacts on a module's class path.
- **Every gate is on in every child, and no property turns one off (T-0001).** The parent defines no such property and fixes the plugins' switches that would turn a gate off or demote it (`checkstyle.skip`, `checkstyle.failOnViolation`, `checkstyle.maxAllowedViolations`, `maven.javadoc.skip`, `enforcer.skip`, `enforcer.fail`, `jacoco.haltOnFailure`, JaCoCo's data file, `maven.compiler.failOnWarning`, `maven.compiler.failOnError`, `maven.main.skip`) in the gate executions, so setting one in a child has no effect. `-DskipTests` and `-Djacoco.skip` still leave the coverage check nothing to check, and the parameters that narrow a gate (includes, excludes, suppressions, rules to skip) are a child's to leave alone. Checkstyle 13.4.2 at `validate` on main and test sources, every rule an error, with soliscode-quant's rules (`soliscode/checkstyle.xml`; the old relaxed rules are gone, and test methods may be named freely, `a_b_c` included). Javadoc with `doclint` all and `failOnWarnings` at `verify`. ErrorProne 2.52.0 and NullAway 0.14.3 at `compile`, in each module with an `.errorprone` file, every finding fatal, NullAway on `com.soliscode` and `org.soliscode`. JaCoCo's line coverage check at `verify`, against each module's `jacoco.minimum.coverage`.
- **What a child must add (T-0001).** A `.mvn/jvm.config` with the `--add-exports` and `--add-opens` ErrorProne needs; an empty `.errorprone` in each module ErrorProne should check; `jacoco.minimum.coverage` in each module with main code, without which the build fails at `validate`; its own `revision`, since the parent's is inherited otherwise; and `.flattened-pom.xml` in its `.gitignore` ([build-and-test.md](docs/design/reference/build-and-test.md), "What a child adds").
- **Managed versions (T-0001).** JUnit 6.1.3 (its BOM, imported), OpenTest4J 1.3.0, AssertJ 3.27.7, JSpecify 1.0.1, Apache Commons Lang 3.21.0 and Math 3.6.1, StreamEx 0.9.0, and every plugin ([dependency-management.md](docs/design/reference/dependency-management.md)). The SolisCode libraries themselves are not managed: a child names their versions.
- **Releases are local (T-0001).** No deploy to Maven Central or the GitLab registry, no GPG signing, no semantic-release, commitlint or husky, and no GitLab CI templates for children: the `.gitlab-ci.yml` children included is gone.
