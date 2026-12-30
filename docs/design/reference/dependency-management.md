# Dependency management

Where versions are set, what the parent manages for its children, and how to change a version.

## Where versions are set

Built (#1). The parent POM sets every version, and only it:

- its properties hold each library's and plugin's version (`<commons-lang3.version>` and the like);
- its `dependencyManagement` names every third-party library a child may use; JUnit's versions come from its BOM (`org.junit:junit-bom`, imported), so the Jupiter and Platform artifacts agree;
- its `pluginManagement` names every plugin, the invoker's included;
- the module POMs here, and the children, name artifacts without versions, and set no compiler level.

The parent does not manage the SolisCode libraries (`soliscode-test`, `soliscode-common`, the quant modules): each is released on its own, so a child names the versions of the others it uses. Since #25 it manages one artifact of this repository, the performance gate's `com.soliscode:soliscode-performance-api`, at `${revision}`, which the `performance` profile adds and its guard holds at that version ([design.md](../performance/design.md), section 2), and names the gate's plugin in `pluginManagement` at `${revision}`. With the gate Built (#25 to #30), every version it needs here is managed (Jackson, Maven's API, the plugin tools, JMH, below), and since #31 so is HdrHistogram 2.2.2 (D-17, [design.md](../performance/design.md), section 16), which only the test-side library uses, for soliscode/soliscode-test#69. It adds one of this repository's own artifacts itself, `soliscode-architecture` at `${revision}`, as a test dependency in the `architecture` profile (Built, #17), as it adds soliscode-build-tools to plugins. A multi-module child manages its own modules, in its root POM, at `${project.version}`.

The version of soliscode-build-tools the parent reads is `${revision}`, written in place: always the parent's own version, and no property a child could change ([architecture.md](../system/architecture.md), section 3).

## What the parent manages

Built (#1). Moved from soliscode-quant's root POM at `4b76c3a`, where each was its current release on Maven Central on 2026-11-03.

| Library | Version | Scope a child uses |
|---------|---------|--------------------|
| Apache Commons Lang (`org.apache.commons:commons-lang3`) | 3.21.0 | compile |
| Apache Commons Math (`org.apache.commons:commons-math3`) | 3.6.1 | compile |
| StreamEx (`one.util:streamex`) | 0.9.0 | compile |
| JSpecify (`org.jspecify:jspecify`) | 1.0.1; lifts the 1.0.0 that JUnit 6.1.3 brings | compile |
| JUnit (`org.junit:junit-bom`, imported) | 6.1.3 | test, or compile for a test library |
| OpenTest4J (`org.opentest4j:opentest4j`) | 1.3.0, the version JUnit 6.1.3 uses | test, or compile for a test library |
| AssertJ (`org.assertj:assertj-core`) | 3.27.7 | test |
| ArchUnit (`com.tngtech.archunit:archunit`, `archunit-junit5` and, since #50, `archunit-junit5-api`, one property, `archunit.version`; Built, #17) | 1.5.1, its current release on Maven Central on 2026-11-16 (released 2026-09-25); runs on JUnit 6.1.3's platform (tried on #17) | test: the architecture gate brings `archunit-junit5` through `soliscode-architecture`, and a child's own rules name `archunit` and `archunit-junit5-api` ([build-and-test.md](build-and-test.md), "Architecture") |
| Proptastic (`io.proptastic:proptastic`, and `proptastic-maven-plugin` for fuzzing, one property, `proptastic.version`; Built, #48) | 1.3.0, its current release on Maven Central on 2026-12-28; Apache-2.0 | test: a child's property tests ([mutation-testing.md](mutation-testing.md), section 4) |
| Jackson (`com.fasterxml.jackson.core:jackson-databind` and, since #50, `jackson-core`, `jackson.version`; Built, #25) | 2.23.0, its current release on Maven Central on 2026-11-18; it brings `jackson-core` and `jackson-annotations` at its own versions | compile: the performance gate's plugin reads its runner's output with it, on the plugin's class path in Maven |
| Maven's API (`org.apache.maven:maven-plugin-api`, `maven-core` and, since #50, `maven-model` and `maven-artifact`, one property, `maven-core.version`; Built, #25) | 3.10.1, its current release on 2026-11-18, by the user's decision on #25; the plugin declares Maven 3.9.0 as its minimum (`<prerequisites>`), so that a child still builds and runs the gate on the Maven 3.9 the enforcer allows (the user's decision on #25), and it compiles against `maven-core` 3.9.16 too | provided, for a Maven plugin: the performance gate's. `maven-core` brings Guice's `aopalliance:aopalliance:1.0`, licensed Public Domain, which the licence gate refuses: the plugin's POM excludes it, by the user's decision on #25 |
| Plexus Utils (`org.codehaus.plexus:plexus-utils`, `plexus-utils.version`), Sisu's Plexus shim (`org.eclipse.sisu:org.eclipse.sisu.plexus`, `sisu.version`) and `javax.inject:javax.inject` (`javax.inject.version`) (Built, #50) | 3.6.2, 1.1.2 and 1, those Maven's API brought before | provided, for a Maven plugin that uses them: the dependency gate asks that it declares them |
| SpotBugs's annotations (`com.github.spotbugs:spotbugs-annotations`, `spotbugs-annotations.version`; Built, #50) | 4.10.5, SpotBugs's own version; LGPL-2.1; brings `jsr305`, Apache-2.0 | provided, for `@SuppressFBWarnings` ([bug-patterns-and-dependencies.md](bug-patterns-and-dependencies.md), section 1) |
| `org.apache.maven.plugin-tools:maven-plugin-annotations` (`maven-plugin-tools.version`; Built, #25) | 3.16.0, its current release on 2026-11-18 | provided, for a Maven plugin's mojo annotations |
| HdrHistogram (`org.hdrhistogram:HdrHistogram`, `hdrhistogram.version`; Built, #31) | 2.2.2, its current release on Maven Central on 2026-11-19 | compile, for a test library: soliscode-test's performance library records its histograms with it, and a child that uses that library gets it at test scope ([design.md](../performance/design.md), section 16) |
| JMH (`org.openjdk.jmh:jmh-core` and `org.openjdk.jmh:jmh-generator-annprocess`, one property, `jmh.version`; Built, #20) | 1.37, its current release on Maven Central on 2026-11-18 | test: `jmh-core` as a dependency, the generator on `default-testCompile`'s processor path, its version from `dependencyManagement`; compile, with the generator in `default-compile`, for benchmarks in main code (#9) ([build-and-test.md](build-and-test.md), "Benchmarks in a child") |

The dependency gate (Built, #50; [bug-patterns-and-dependencies.md](bug-patterns-and-dependencies.md), section 2) leaves out the findings every child would otherwise have, in lists of its own execution, so a plain `dependency:analyze` no longer reads them: since #17 `soliscode-architecture`, which the gate's execution runs and the module's code does not use; and `junit-jupiter`, declared for its engine, which tests need only at run time, and `junit-jupiter-params` at compile scope, which a test library (soliscode-test, quant-test) carries for its users; and, used without being declared, `junit-jupiter-api` and `junit-jupiter-params`, which `junit-jupiter` brings.

Since #50 the bug pattern gate's plugin, `com.github.spotbugs:spotbugs-maven-plugin` 4.10.5.0 (SpotBugs 4.10.5), and its detectors, `com.h3xstream.findsecbugs:findsecbugs-plugin` 1.14.0, both LGPL and build tools alone: no child gets a dependency from them. A new version of either can add findings, so `RELEASES.md` says so; and its parameters are checked against the guard's list.

Added in #51 ([api-compatibility-and-releases.md](api-compatibility-and-releases.md)), each its current release on 2026-12-29 and a build tool alone:

- `com.github.siom79.japicmp:japicmp-maven-plugin` 1.1.0 (`japicmp-maven-plugin.version`, Apache-2.0), the API compatibility gate. A new version can judge a change differently, so `RELEASES.md` says so, and its parameters are checked against the guard's list.
- `org.codehaus.mojo:build-helper-maven-plugin` 3.9.0 (`build-helper-maven-plugin.version`, MIT), which tells that gate whether the module has a release. A child may use its own version: the guard does not hold it.
- `org.cyclonedx:cyclonedx-maven-plugin` 2.9.3 (`cyclonedx-maven-plugin.version`, Apache-2.0), the SBOM of a deploy, in the profile `soliscode-publish` alone.
- `org.apache.maven.plugins:maven-artifact-plugin` 3.7.0 (`maven-artifact-plugin.version`, Apache-2.0), whose `compare` `release.sh` runs; bound to no phase.

Since #48, Mutastic's plugin, `io.mutastic:mutastic-maven-plugin` 1.5.3, Apache-2.0, the mutation gate: a minor or major update may lower a score, so `RELEASES.md` says to measure again. Plugins, at the versions soliscode-quant used: clean 3.5.0, resources 3.5.0, compiler 3.16.0, Surefire and its report 3.6.1 with the JUnit 5 tree reporter 2.2.0, jar 3.5.1, install 3.2.0, deploy 3.2.0, site 3.22.0, project-info-reports 3.9.0, Javadoc 3.12.0, Checkstyle plugin 3.6.0 with Checkstyle 13.4.2, JXR 3.6.0, dependency 3.11.0, enforcer 3.7.0 with extra-enforcer-rules 1.12.1, flatten 1.8.0, JaCoCo 0.8.16, and the javac plugins ErrorProne 2.52.0 and NullAway 0.14.3. Added in #1: the invoker 3.10.1, its current release on 2026-11-07, which builds this project's child projects. Added in #3: the MojoHaus License Maven Plugin (`org.codehaus.mojo:license-maven-plugin`) 2.6.0, the licence gate, with soliscode-build-tools as its plugin dependency ([build-and-test.md](build-and-test.md), "Licenses"). Built (#20, the user's decision): the MojoHaus Exec Maven Plugin (`org.codehaus.mojo:exec-maven-plugin`) 3.7.0, its current release on 2026-11-18, with the execution `soliscode-benchmark` that runs a child's JMH benchmarks, bound to no phase ([build-and-test.md](build-and-test.md), "Benchmarks in a child"). Built (#43, the user's decision): maven-failsafe-plugin 3.6.1 (`maven-failsafe-plugin.version`), Surefire's release, with the same tree reporter and Surefire's JUnit Platform provider, `org.apache.maven.surefire:surefire-junit-platform`, at Failsafe's version (no property of its own), so that a module with no JUnit 5 on its test class path is not refused the execution's tags, which runs a child's integration tests ([categories.md](categories.md), sections 3 and 3.1). Built (#25): `maven-plugin-plugin` 3.16.0 (`maven-plugin-plugin.version`, from `maven-plugin-tools.version`), which builds the performance gate's plugin, and that plugin itself, `com.soliscode:soliscode-performance-maven-plugin` at `${revision}` ([build-and-test.md](build-and-test.md), "Performance").

Added in #45, the plugins of the profile `soliscode-publish`, which deploys to Maven Central by hand ([maven-central.md](maven-central.md)), each the current release on Maven Central on 2026-12-18: maven-source-plugin 3.4.0 (`maven-source-plugin.version`; 4.0.0-beta-1 is a beta, not taken), maven-gpg-plugin 3.2.8 (`maven-gpg-plugin.version`), and central-publishing-maven-plugin 0.12.0 (`central-publishing-maven-plugin.version`, `org.sonatype.central`). They run only in a deploy with the profile, never in a gate's build; the profile's guard holds the last one's settings. A plugin, not a library: no child gets a dependency from them, and the user asked for them in #45's request.

## The versions outside Maven

Built (#45). The Pages workflow, `.github/workflows/pages.yml`, runs on GitHub's hosted runner image `ubuntu-24.04`, and uses three actions, each pinned by its commit SHA, with the version in a comment beside it ([documentation.md](documentation.md), section 3.6):

| Action | Version | Commit |
|---|---|---|
| `actions/checkout` | v7.0.1 | `3d3c42e5aac5ba805825da76410c181273ba90b1` |
| `actions/upload-pages-artifact` | v5.0.1 | `184611a949513b20f61dfa428290541c8711cfdf` |
| `actions/deploy-pages` | v5.0.1 | `368f82528645a54fb793d4d04e342629a3f51346` |

Each was the action's latest release on 2026-12-19, its tag's commit read with `gh api repos/actions/<name>/git/ref/tags/<tag>` (an annotated tag resolved to its commit). A SHA is changed here and in the workflow together, never to a tag or a branch, which can move. They are not part of the build, so the rule that plugins and dependencies come from Maven Central does not apply to them. The job installs nothing: the image's `gh`, `python3` and `tail` (since #47, to read the stored versions), `unzip`, `find`, `cat`, `wc` and `mktemp` serve the workflow and `scripts/pages-site.sh`, under its `sh` (dash). `gh`, `zip`, `curl` and `python3` on the publisher's machine are tools, like `git`, not pinned here.

Built (#52). The script checks' linters are pinned in `scripts/checks.sh`, by version, with one cut-off time, `CUTOFF`, for everything they bring; OSV-Scanner and gitleaks come from Homebrew, with a minimum version there ([script-checks.md](script-checks.md), section 4). To change one:

1. Change its version at the top of `scripts/checks.sh`, and move `CUTOFF` past the time it was published: `uvx` and `npx` see nothing newer.
2. Change it in [script-checks.md](script-checks.md), section 4, and, for Ruff, in the user guide's page on scripts (`grep -rn 'ruff@' docs/guide`).
3. Run `scripts/checks.sh lint`, fix what the new version finds, and run `scripts/tests/test-checks.sh`.
4. Record it under `## Unreleased` in `RELEASES.md`: a child copies the file.

From #34 to #41 the one version outside Maven was the GitLab job's image, `alpine:3.22.2`, also the GitLab runner's default image; #45 removed it with the GitLab pipeline.

## Licences

Built (#3). Every dependency a child resolves, in every scope, must name an OSI-approved licence in its POM; the licence gate fails the build otherwise ([build-and-test.md](build-and-test.md), "Licenses"). Since #19, a dependency in the shipped scopes (`compile`, `runtime`, `system`) must not be under strong copyleft, either ("Licences in the shipped scopes"); every managed library passes it. The managed libraries are all under one: Apache 2.0 (Commons Lang and Math, StreamEx, JSpecify, OpenTest4J, AssertJ, and what they bring: Byte Buddy, API Guardian; since #17, ArchUnit, whose POM names Apache 2.0 and BSD, for the ASM it repackages) or EPL 2.0 (JUnit); since #17 ArchUnit brings slf4j-api, under MIT. Jackson and Maven's API (Built, #25) are Apache 2.0, and the probe of #25 found convergence and no duplicate class with them; Maven's brings Guice, Plexus and the resolver under Apache 2.0, Sisu under EPL 2.0 and ASM under BSD-3-Clause (the plugin's `THIRD-PARTY.txt` on #25), and `aopalliance`, Public Domain, which the plugin excludes (above). HdrHistogram (Built, #31) names two licences in its POM, `Public Domain, per Creative Commons CC0` and `BSD-2-Clause`; the gate allows it on `BSD-2-Clause`, which `passing` checks, and needs no merge for the other. JMH (Built, #20) is GPL-2.0 with the Classpath exception, which `license-merges.txt` mapped to `GPL-2.0-only` (#8) and, since #19, maps to `GPL-2.0-only WITH Classpath-exception-2.0`, which the shipped list allows too, so that JMH at `compile` scope passes the shipped check, and brings jopt-simple (MIT) and commons-math3 (managed); a child uses it at `test` scope, or at `compile` scope for benchmarks in main code (#9). Every module with main code depends on ArchUnit through the architecture gate, so every child's licence gate checks it. A new managed library, or a new version, is checked by the next full verify, since `passing` depends on every library managed directly and on the JUnit Jupiter artifacts (the BOM's other artifacts, such as `junit-platform-launcher`, are not in its build), but for JMH (Built, #20): `benchmark-test-sources` depends on `jmh-core`, whose licence the gate checks there, and resolves the generator in its test compile; the generator is on the processor path, not a dependency, so no licence gate checks it, and its licence is `jmh-core`'s, from their common parent POM, `jmh-parent`. An exception, for a dependency whose POM names no licence or names it in a way no merge maps, goes in `soliscode/license/license-overrides.properties` in soliscode-build-tools, with its reason; none is needed today. The gate checks dependencies only, not the Maven plugins and what they depend on.

The Maven enforcer, at `validate`, refuses a dependency graph that does not converge (`dependencyConvergence`) and a class found in two artifacts on one module's class path (`banDuplicateClasses`, from `org.codehaus.mojo:extra-enforcer-rules`, a plugin dependency). The rule sees a module's dependencies, not its own classes: a multi-module child that must not ship a class twice checks its jars itself, as soliscode-quant's `scripts/verify.sh` does. Since #39 it also refuses a version older than one a dependency asks for (`requireUpperBoundDeps`, in every scope), a version range or `LATEST`/`RELEASE` (`banDynamicVersions`), and a list of banned artifacts ([build-and-test.md](build-and-test.md), "The enforcer's dependency rules").

Every plugin and dependency comes from Maven Central (constitution section 5).

## Changing a version

1. Change the version's property in the parent POM only.
2. Read the library's or plugin's release notes for changes in behaviour, and say what they are in the task.
3. Run the full verify (the `gates` skill): the child projects show whether every gate still runs and fails as it should. Since #39 the enforcer's upper-bound rule applies to the managed libraries among themselves, in every scope: raising one may need another managed library it depends on raised too, which `passing`, with every managed library in its test scope, shows. For a gate's plugin, ErrorProne or NullAway, check the new version's parameters and options against the gate guard's lists ([build-and-test.md](build-and-test.md), "What a child cannot change", #7): a new parameter or option that narrows the gate, or turns a check off, is added to what the guard refuses. The guard compares the version with the property's value at install, so nothing else changes for it.
   ArchUnit's version (Built, #17) is the architecture gate's engine: the guard compares every `com.tngtech.archunit` artifact in a module's dependencies and `dependencyManagement` with the installed literal, and the change is checked for new configuration keys that would change what the shared rules report (`SolisCodeClasses` refuses every `archunit.properties` and `archunit.` property, so a new key is refused already).
4. Record it under `## Unreleased` in `RELEASES.md`: every managed version reaches every child. Update the user guide where its prose or tables name the version (`grep -rn '<old version>' docs/guide`; the `guide` skill); an output sample that shows it stays until it is captured again.

## Adding a managed dependency

A new managed library is a decision for the user: it becomes the version every child gets. Propose it with the reason, the licence and the alternatives. A plugin needed only by this project's own build (as the invoker is) needs only the task's agreement.

## Security

Built (#52): known vulnerabilities in every resolved dependency are looked up in OSV after each full verify and each release's build, and one at High or Critical fails it ([script-checks.md](script-checks.md), section 2). It replaced OWASP Dependency-Check, which was advisory. A finding in a managed version is fixed here, for every child ("Changing a version", above).
