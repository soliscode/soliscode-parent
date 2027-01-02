# Moving to a new release

This page helps you move your library to a new [release](09-glossary.md#release) of the [parent](09-glossary.md#parent): change the version, read what changed, and fix what the new release finds.

## The steps

1. Read the new release's entry in [`RELEASES.md`](../../RELEASES.md), and the entry of every release between yours and it. The number tells you how much to expect ([What the version number tells you](#what-the-version-number-tells-you)).
2. Change the version in your `<parent>`. In a library with several modules, that is the root POM only.

   ```xml
   <parent>
     <groupId>com.soliscode</groupId>
     <artifactId>soliscode-parent</artifactId>
     <version>1.2.0</version>
     <relativePath/>
   </parent>
   ```

   **Since 1.1.0:** Maven downloads the release from Maven Central, and the move from 0.1.19 to 1.1.0 asks a few more changes ([Moving from 0.1.19 to 1.1.0](#moving-from-0119-to-110)).

   **Since 1.2.0:** the move from 1.1.0 to 1.2.0 asks for new properties in your POMs ([Moving from 1.1.0 to 1.2.0](#moving-from-110-to-120)).

   **Since 0.1.8:** if your library uses the [plugin](09-glossary.md#plugin) for Claude Code, move its pin in `.claude/settings.json` (and the path in `AGENTS.md`) to the same release in the same commit, and install it again ([Move the pin with your parent](10-claude-code.md#move-the-pin-with-your-parent)).

3. Build from clean, so that every gate sees all of your code:

   ```bash
   mvn -B clean verify
   ```

4. Fix what fails. The entry says what each change asks of you, and [Troubleshooting](06-troubleshooting.md) has each message.
5. **Since 0.1.14:** if your documentation comes from the parent's templates, ask Claude to update it to the new release ([Your documentation templates](#your-documentation-templates)).

Moving from 0.1.3 to 0.1.4: 0.1.4's entry in [`RELEASES.md`](../../RELEASES.md) lists what your library must change, since the parent's gate guard now fails a build whose POM configures a gate's plugin itself. [A gate was changed by your POM](06-troubleshooting.md#a-gate-was-changed-by-your-pom) has a sample message and the fix.

Moving from 0.1.4 to 0.1.5: a library adds nothing. A module with JMH benchmarks in its main code now passes the Javadoc gate ([Javadoc](03-gates/javadoc.md#jmh-benchmarks)).

Moving from 0.1.5 to 0.1.6: a library adds nothing, unless its POM sets an `includes` or `excludes` for the coverage report or gives a gate's setting twice, which the gate guard now refuses ([A gate was changed by your POM](06-troubleshooting.md#a-gate-was-changed-by-your-pom)). The coverage check no longer counts generated classes, so a module with SBE, Artio or JMH classes may raise its `jacoco.minimum.coverage` ([Coverage](03-gates/coverage.md#generated-code-is-not-counted)).

Moving from 0.1.6 to 0.1.7: a library adds nothing. A dependency on OSHI (`com.github.oshi:oshi-core`), whose licence is named `SPDX-License-Identifier: MIT`, now passes the licence gate ([Licences](03-gates/licences.md#what-osi-approved-means-here)).

Moving from 0.1.7 to 0.1.8: the build is unchanged, and a library adds nothing for it. 0.1.8 is the first release with the shared Claude Code [plugin](09-glossary.md#plugin): a library developed with Claude Code can turn it on, pinned to 0.1.8 ([Claude Code: the shared plugin](10-claude-code.md)). `-Djacoco.minimum.coverage` on the command line joins the list of what needs your approval ([Ground rules](07-ground-rules.md#dont-skip-the-tests-or-the-coverage-check)).

Moving from 0.1.8 to 0.1.9: a library adds nothing, but three gates check more, and you fix what they find: [Checkstyle](03-gates/checkstyle.md) limits how complex and long a method may be; the [coverage check](03-gates/coverage.md#each-methods-missed-complexity) fails a method whose tests leave its missed complexity over 3, even in a module whose minimum is 0.00, and the gate guard refuses a `rules` list of your own in its execution; and a new [architecture gate](03-gates/architecture.md) checks the main code, which must be in `com.soliscode` or `org.soliscode`. The release's entries in `RELEASES.md` count the findings in soliscode-test, soliscode-common and soliscode-quant (and, for the coverage check, soliscode-market). A library that resolves a version of `slf4j-api` other than 2.0.19 manages it itself ([Architecture](03-gates/architecture.md#what-you-cannot-change)).

Moving from 0.1.9 to 0.1.10: a library adds nothing. If it set its own JMH version, it removes it from its properties, its `jmh-core` dependency and the processor's path: a `jmh.version` property of its own would replace the parent's, so it would not get the managed version, and nothing would fail to tell it ([Javadoc](03-gates/javadoc.md#jmh-benchmarks)). If it names its own version of `exec-maven-plugin`, it removes that too: the parent manages the plugin now, and the benchmark command is tested with the parent's version; check that the library's own exec executions still work on it. Benchmarks can live in the test sources, run by their own command ([Benchmarks](04-everyday-work.md#benchmarks)).

Moving from 0.1.10 to 0.1.11: a library adds nothing. 0.1.11 is the first release with the [performance gate](03-gates/performance.md), which a module turns on with an empty `.performance` file; a library that turns it on also adds the release check to its release script, and, with Claude Code, two entries to its approval list (that page says how). If the library names its own version of `jackson-databind`, `maven-plugin-api`, `maven-core`, `maven-plugin-annotations` or `maven-plugin-plugin`, it removes it: the parent manages them now ([Everyday work](04-everyday-work.md)).

Moving from 0.1.11 to 0.1.12: a library adds nothing. The parent manages HdrHistogram 2.2.2 now; a library that names its own version of `org.hdrhistogram:HdrHistogram` removes it ([Everyday work](04-everyday-work.md)).

Moving from 0.1.12 to 0.1.13: a library adds the copyright header to every Java file, in main and test code, or [Checkstyle](03-gates/checkstyle.md#the-copyright-header) fails it as `[CopyrightHeader]`. `## Unreleased` in `RELEASES.md` counts how many files each SolisCode library must change. Your library's site and Javadoc will also name the copyright holder, Evan Bergstrom, from the parent's `<organization>`. A library with another holder sets its own `<organization><name>…</name></organization>`, and its own `<inceptionYear>`.

## Reading RELEASES.md

Releases are listed newest first. Each entry has the version, its date, and a list of changes. Each change starts with a sentence in bold that says what you will see, followed by what to do about it. A change you must act on says so: a method to rename, a dependency to replace, a property to add.

The entries are written for the parent's maintainers, and are dense. The tag in brackets at the end of each bold sentence, such as `(T-0002)`, names the task that made the change: issue #2 in [soliscode-parent's issues](https://github.com/soliscode/soliscode-parent/issues), where you can read why. The example below explains the 0.1.2 entry in plain words.

`## Unreleased`, at the top, collects changes made since the last release. They reach you only with the next release.

## Example: from 0.1.1 to 0.1.2

0.1.2 made three changes, and the licence gate has a side effect in libraries with several modules. A library that built on 0.1.1 may need to act on each.

### Test method names with underscores

0.1.2 holds test methods to plain camelCase names, in main code and in test code. It also holds every other method in test code to camelCase: helpers, `@BeforeEach` methods and `@MethodSource` factories. On 0.1.1, `MethodName` was not checked in test code.

The trial library built on 0.1.1 with a test named `greet_name_returnsGreeting`. On 0.1.2 the same code fails at `validate`, before anything compiles:

```text
[INFO] --- checkstyle:3.6.0:check (validate) @ soliscode-greeter ---
[INFO] Starting audit...
[ERROR] …/src/test/java/com/soliscode/greeter/GreeterTest.java:12:10: Test method name 'greet_name_returnsGreeting' must be plain camelCase, with no underscores (JUnit style: put the sentence in @DisplayName). [TestMethodName]
Audit done.
[INFO] ------------------------------------------------------------------------
[INFO] BUILD FAILURE
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check (validate) on project soliscode-greeter: Failed during checkstyle execution: There is 1 error reported by Checkstyle 13.4.2 with soliscode/checkstyle.xml ruleset. -> [Help 1]
```

What to do: rename each method that has an underscore, and put the sentence in `@DisplayName`.

```java
@Test
@DisplayName("greet puts the name after Hello")
void greetReturnsGreeting() {
```

A method marked `@Override` is not reported: its name is checked where it is declared. See [Checkstyle](03-gates/checkstyle.md).

### The licence gate

0.1.2 adds the [licence gate](03-gates/licences.md). Every dependency, in every scope, test included, must name an OSI-approved licence in its POM. You add nothing for it.

What to do: build, and read the gate's findings, if any. If it refuses a dependency, look for another under an open-source licence, or ask for an exception in the parent; [Licences](03-gates/licences.md) says how. Never add a licence file or list of your own.

#### Its side effect: `mvn validate` in a library with several modules

The licence gate resolves each module's dependencies at `validate`. A module that depends on a sibling module needs the sibling's jar, which only a build that compiles makes. So `mvn -B validate` alone now fails in such a library, unless the sibling is installed in your local Maven repository. A build that reaches `compile` is not affected; one that depends on a sibling's `test-jar` needs `test-compile`.

What to do: use `mvn -B compile`, or `mvn -B verify`, where you used `mvn -B validate`, in scripts too. [Troubleshooting](06-troubleshooting.md#mvn-validate-cannot-resolve-a-sibling-module) shows the message.

### No system-scope dependency

0.1.2 refuses any dependency at `system` scope, a transitive one too, since the licence gate cannot check a jar that has no POM.

What to do: depend on an artifact from a repository instead. [The enforcer](03-gates/enforcer.md) and [Troubleshooting](06-troubleshooting.md), under "A system-scope dependency is not allowed", show the message.

## Your documentation templates

**Since 0.1.14:** if your library's documentation comes from the parent's templates ([Everyday work](04-everyday-work.md#your-librarys-documentation)), ask Claude to update it after you move `<parent>`. The `soliscode:docs` skill carries over what changed in the templates between your old release and the new one, updates the links that name the old release, and, if you publish your Javadoc, the publishing script and its pipeline file (**since 1.1.0:** the workflow file, `.github/workflows/pages.yml`). A pipeline or workflow file you have changed is never replaced without asking you.

## Moving from 0.1.18 to 0.1.19

The parent runs your integration tests, the classes named `*IT`, by their tag ([Integration tests](04-everyday-work.md#integration-tests)).

1. Tag a soak test `@Tag("on-demand")` and a slow one `@Tag("release")`, before your first verify on the new release, which would run them otherwise.
2. If a module runs Failsafe itself, remove its executions, or bind the parent's `soliscode-integration-test` to `none` there while you move; otherwise each test runs twice.
3. Move JVM options you give Failsafe into the `soliscode.failsafe.argLine` property. `@{argLine}`, `${argLine}` or JaCoCo's agent in Failsafe's configuration fails the gate guard.
4. Check that they pass: untagged and `release` ones start to run in `mvn -B verify`, where nothing ran them before.

If you publish your Javadoc, your site keeps your newest three releases, and its job measures it before GitLab deploys it ([How many versions your site keeps](04-everyday-work.md#how-many-versions-your-site-keeps-and-its-size)).

1. Ask Claude to update your documentation ([below](#your-documentation-templates)). It brings a new file the pipeline runs, `scripts/pages-site.sh`, with the new `.gitlab-ci.yml` and `scripts/publish-javadoc.sh`.
2. Commit and push `.gitlab-ci.yml` and `scripts/pages-site.sh` together, to your default branch, before you publish: the pipeline runs the script from there, and fails without it.
3. After your first publish, on a members-only site, where the script cannot check it, open `latest/` and a page under it, such as `latest/allclasses-index.html`, in your browser, signed in.

The licence gate refuses a strong-copyleft licence (the GPL, the AGPL and 14 others, 20 in all) at `compile` or `runtime` scope ([Strong copyleft in what you ship](03-gates/licences.md#strong-copyleft-in-what-you-ship)). The SolisCode libraries ship none today.

1. Run `mvn -B verify` on the new release. A failure on `(soliscode-license-shipped)` names the licence and the dependency.
2. Move a dependency only your tests use to `test` scope, and replace the others.

NullAway also checks generic type arguments and array contents ([ErrorProne and NullAway](03-gates/errorprone-nullaway.md#what-a-nullaway-failure-on-a-type-argument-looks-like)). Main code that built before may fail: soliscode-test had 3 such findings, soliscode-common 16.

1. Run `mvn -B verify` on the new release. Each finding is a `[NullAway]` line at `compile`.
2. Fix each: return a value, or annotate the type argument or the array's element type (`Function<String, @Nullable String>`, `@Nullable Object[]`), then check the value where it is used. [How to fix the usual cases](03-gates/errorprone-nullaway.md#how-to-fix-the-usual-cases) has each message.

The enforcer refuses a version older than a dependency needs, a version range, and a list of banned artifacts ([The enforcer](03-gates/enforcer.md#a-banned-artifact)). The SolisCode libraries pass as they are.

1. Move `<parent>` before, or together with, the version of any SolisCode library you depend on, never after it. A library built on a newer parent than yours fails Rule 5 ([A dependency older than another one needs](03-gates/enforcer.md#a-dependency-older-than-another-one-needs)).
2. Run `mvn -B verify` on the new release. A failure is `Rule 5` to `Rule 11` under `(soliscode-enforcer)`.
3. Fix each as its section on [The enforcer](03-gates/enforcer.md) says.

## Moving from 0.1.19 to 1.1.0

The release after 0.1.19 is `1.1.0`, not 0.1.20. From it, each release is on [Maven Central](09-glossary.md#maven-central), and the SolisCode projects are on GitHub, `github.com/soliscode`, not GitLab. The gates are as on 0.1.19. Read 1.1.0's entry in [`RELEASES.md`](../../RELEASES.md), then make steps 1 to 4 in one commit.

The parent comes from Maven Central, and your POM names your own repository.

1. Set your `<parent>` version to `1.1.0`. Maven downloads it from Central, with the jars its gates read, the first time you build: you no longer install the parent yourself, and the 0.1.N releases in your local repository can stay or go.

   ```xml
   <parent>
     <groupId>com.soliscode</groupId>
     <artifactId>soliscode-parent</artifactId>
     <version>1.1.0</version>
     <relativePath/>
   </parent>
   ```

2. Set your own `<url>` and `<scm>` in the root POM ([Getting started](02-getting-started.md#7-your-own-url-and-scm)). The parent's are now its GitHub repository's, inherited with nothing added, so without your own your POM names soliscode-parent's repository.

The plugin and your tasks move to GitHub.
3. Move the plugin's pin to `soliscode-1.1.0`, from GitHub: the marketplace's name, its `url`, `https://github.com/soliscode/soliscode-parent.git`, its `ref`, `v1.1.0`, the enabled plugin and the path in `AGENTS.md`, and each person adds the marketplace from there ([Move the pin with your parent](10-claude-code.md#move-the-pin-with-your-parent)).
4. In `.claude/soliscode-project.md`, replace `gitlab-project` and `gitlab-project-id` with `github-repo: soliscode/<your-library>`, and name the other projects' repositories, with no ID, under "Other projects".
5. Tasks are GitHub issues, worked with `gh` (`soliscode:github-task`); install `gh` and log in (`gh auth login`).
6. Point your clone's `origin` at GitHub: `git remote set-url origin git@github.com:soliscode/<your-library>.git`.

If you publish your Javadoc, it moves to GitHub Pages ([Publishing your Javadoc](04-everyday-work.md#publishing-your-javadoc)).
7. Ask Claude to update your documentation ([above](#your-documentation-templates)): it replaces `.gitlab-ci.yml` with `.github/workflows/pages.yml`, and you turn Pages on once, with GitHub Actions as its source.

The Javadoc gate names its output directory, `target/reports/apidocs`, from which a deploy makes your Javadoc jar ([Javadoc](03-gates/javadoc.md#what-you-cannot-switch-off)).
8. Remove an `outputDirectory` of your own from the Javadoc gate's execution, if your POM sets one: the [gate guard](09-glossary.md#gate-guard) refuses it.
9. Build from clean, `mvn -B clean verify`.

Your library can now deploy itself to Central too, by hand, with the parent's profile `soliscode-publish` ([Deploying to Maven Central](04-everyday-work.md#deploying-to-maven-central)). Nothing makes it: a library that does not deploy changes nothing more.

## Moving from 1.1.0 to 1.2.0

**Since 1.2.0:** if you publish your Javadoc, three files change together: `scripts/publish-javadoc.sh`, `scripts/pages-site.sh` and `.github/workflows/pages.yml`. With them, two people can publish at the same time ([Everyday work](04-everyday-work.md#two-people-publishing-at-the-same-time)). A library that does not publish its Javadoc changes nothing.

1. Ask Claude to update your documentation ([above](#your-documentation-templates)). It copies the three files again. If you have changed `pages.yml` yourself, it shows you the difference to take in.
2. Commit and push the three together, to your default branch, before you publish. GitHub refuses to start an old workflow from the new script, or a new one from the old script, and nothing is deployed.
3. Everyone who publishes pulls that commit first. If the script says `GitHub refused to start pages.yml on <branch>`, your clone and GitHub may have different versions of these files: pull or push, then run it again. The Javadoc it stored stays stored.

**Since 1.2.0:** the parent has a new gate, [Mutation](03-gates/mutation.md). Every library changes for it:

1. In each module with main code, set `mutation.minimum.score` to `0`, beside `jacoco.minimum.coverage`.
2. If your default branch is `master`, set `soliscode.mutation.base` to `master` in the root POM.
3. Run `mvn -B verify`. If the gate stops and names a test it cannot run, ask whoever owns your library whether to [leave it out](03-gates/mutation.md#a-test-the-tool-cannot-run), then run again.
4. Set each module's minimum two points under the score in its `Score` line ([why](03-gates/mutation.md#setting-the-minimum)).
5. Before a merge, run `mvn -B -P soliscode-merge verify`, which measures only the lines you changed. If your merge check is a plain `mvn -B verify`, it now measures everything, and can take up to an hour.
6. Leave the gate on in your release script. The release takes longer for it. [mutation-testing.md](../design/reference/mutation-testing.md#6-what-a-child-does-when-it-moves), step 4, says what must be in place before a script may leave it out.
7. If you work with Claude Code, add two entries to your `CLAUDE.md`'s approval list: the mutation gate's flags (`-Dmutation.minimum.score`, `-Dsoliscode.mutation.base`, a `-Dmutastic.` property that skips or narrows the gate, `-P '!mutation'`); and leaving out a test or a mutant, in `mutastic.yaml` or `.mutastic/ignores.yaml`, with `mutastic:ignore`, or with `@DoNotMutate`, `@CoverageIgnore` or `@Generated` on code you wrote. The plugin asks before most of these. It cannot see the annotations.

**Since 1.2.0:** two more gates, [SpotBugs](03-gates/spotbugs.md) and the [dependency analysis](03-gates/dependency-analysis.md). What to do:

1. Remove from your root and your modules any file `soliscode/checkstyle.xml` or `soliscode/spotbugs-exclude.xml`, every `spotbugs.` property, and any list but `usedDependencies` that you gave the dependency plugin for `dependency:analyze`. The build refuses these, or ignores a list the parent sets itself. The Checkstyle file took the place of the shared rules without a word.
2. If you have ArchUnit rules of your own, name `archunit` and `archunit-junit5-api` in place of `archunit-junit5` ([Adding rules of your own](03-gates/architecture.md#adding-rules-of-your-own)). In a module with tests alone, keep `archunit-junit5` too, and list it in `usedDependencies`: without it nothing runs your rules.
3. Run `mvn -B -fae -P soliscode-merge verify`. A module stops at its first gate that fails, and the modules that use it are skipped, so fix the dependencies first, then run it again for SpotBugs, until it passes. Then run `mvn -B verify`. Expect some work: SpotBugs found 146 places in soliscode-test and 20 in soliscode-common.
4. If you work with Claude Code, add to your `CLAUDE.md`'s approval list: a `-Dspotbugs.` or `-Dmdep.analyze.` property, `-P '!spotbugs'`, `@SuppressFBWarnings`, and an entry in `usedDependencies`. The plugin cannot see the last two.

**Since 1.2.0:** one more gate, [API compatibility](03-gates/api-compatibility.md), which compares each module with its last release. What to do:

1. In each module with main code, set `soliscode.api.baseline`: its last release on Maven Central, or `none` if it has none.
2. Run `mvn -B -fae -P soliscode-merge verify`, and fix what the gate finds. A package that your `module-info.java` does not export can be [left out](03-gates/api-compatibility.md#a-package-your-users-cannot-see), with the approval of whoever owns your library.
3. Move the property to each new release, in the commit that starts the next version, and push that commit once the release is on Maven Central. Put the change in your release script, since nothing reminds you.
4. If you deploy to Maven Central, your deployment now has one more file, an [SBOM](04-everyday-work.md#deploying-to-maven-central): a list of the libraries yours brings to its users. If your deploy script checks the uploaded files, let it expect `<root artifactId>-<version>-cyclonedx.json` and its signature.
5. If you work with Claude Code, add to your `CLAUDE.md`'s approval list: a `-Djapicmp.` property, `-Dsoliscode.api.baseline` and `-Dsoliscode.api.unreleased`, `-P '!api-compatibility'`, `-Dcompare.fail`, which would let a release pass whose second build differs, and `-Dcyclonedx.skip`, which would leave out the SBOM; a package left out of the gate; and a baseline of `none`, or an old one, where a newer release exists. The plugin cannot see the last two.

**Since 1.2.0:** the `dependency-check` profile is gone, and with it the only check for known vulnerabilities. Five new checks take its place, and add secrets, scripts, documents and workflows. The parent cannot pass them on, so nothing fails if you leave them out. What to do:

1. Copy the checks and call them from your scripts, as [Copying the checks](03-gates/copying-the-checks.md) says, and fix what they find.
2. Remove `NVD_API_KEY` from where you keep it, if nothing else uses it.
3. If you publish your Javadoc, the three files above changed once more, for the new linters. Copying them from the release's tag brings both changes.
4. If you work with Claude Code, add to your `CLAUDE.md`'s approval list: an entry in `osv-scanner.toml`, `.gitleaks.toml` or `.gitleaksignore`.

## Moving from 1.2.0 to 1.3.0

**From the next release:** a library adds nothing. Its build fails only if its POM does one of these things, which the [gate guard](09-glossary.md#gate-guard) now refuses ([A gate was changed by your POM](06-troubleshooting.md#a-gate-was-changed-by-your-pom)):

- It moves a setting the parent fixes inside another element of a gate's execution. Remove that element, and any `combine.self` beside it.
- It adds its own `error_prone_core` or `nullaway` to `default-compile`'s `annotationProcessorPaths`. Remove that entry; the parent's stays.
- It gives the compiler a processor path (`-processorpath`, `--processor-path` or `--processor-module-path`) or an argument file (`@file`) in `<compilerArgs>`, `<compilerArgument>` or `<compilerArguments>`, in `default-compile`, or at plugin level for the last two. Remove the argument. Add an annotation processor of your own to `annotationProcessorPaths`, and write an argument file's options as `<arg>` elements in `compilerArgs`, each list with `combine.children="append"` in `default-compile` ([Ground rules](07-ground-rules.md#dont-configure-a-gates-plugin-yourself) shows one).
- It has text directly in `<compilerArgs>`, such as `<compilerArgs>-parameters</compilerArgs>`, in `default-compile` or at plugin level. ErrorProne did not run in that module. Remove it, and write each option as an `<arg>` in `default-compile`, appended (`<compilerArgs combine.children="append">`), and fix what ErrorProne then finds.
- It has one of two harmless settings that look like these to the guard. An annotation processor's option given in `<compilerArguments>` whose value starts with `@` (`<Aname>@x</Aname>`) goes in `default-compile`'s `<compilerArgs>`, appended, as `<arg>-Aname=@x</arg>`. A processor path or an argument file for your tests, in `<testCompilerArgument>` or `<testCompilerArguments>` at plugin level, goes in an execution of `default-testCompile`.

## What the version number tells you

**Since 1.2.0:** a release's number, `X.Y.Z`, says what can happen when you change only the version in your `<parent>`, and the plugin's pin if your library uses it.

| The change | Example | What to expect |
|---|---|---|
| Patch: the last number | 1.2.0 to 1.2.1 | Your library still builds, and loses nothing it had. |
| Minor: the middle number | 1.1.0 to 1.2.0 | Your build can fail until you change something (a new or stricter gate, a property to set). Or it still passes, but has lost something you used (a profile that is gone). |
| Major: the first number | 1.4.0 to 2.0.0 | All that a minor can do. Code of yours that uses the parent's own jars, the performance annotations say, may also no longer compile. |

Read the entry in [`RELEASES.md`](../../RELEASES.md) for a patch too. It can hold something to do by hand, such as a script to copy again. Your build does not depend on it, but you miss the fix until you do it.

Up to 1.1.0 the last number only counted the releases, so 0.1.18 to 0.1.19 could ask as much of you as a minor does now.

## A release, not a snapshot

Use a release, such as `1.2.0`, in your `<parent>`.

`1.3-SNAPSHOT` today (`1.2-SNAPSHOT`, `1.1-SNAPSHOT` and `0.1-SNAPSHOT` before) is the parent's [snapshot](09-glossary.md#snapshot): whatever was last installed on your machine from a working copy of the parent. It is never on Maven Central. It changes without notice whenever someone installs it again, it can differ from one machine to the next, and nothing records what it held. A library on it can pass today and fail tomorrow with no change of its own.

A release never changes. It was built from the parent's `main` after a green full build, it has an entry in `RELEASES.md`, and every library on it builds with the same versions and gates. Since 1.1.0, a release is on Maven Central, where it can never be changed or removed either.

**Since 1.2.0:** the snapshot's name changes with the minor number. A library still on an older name, `1.2-SNAPSHOT` say, keeps building with the last one installed under it, which nobody updates any more. Move your `<parent>` to a release. If you still need the snapshot, install the parent from an up-to-date working copy, then change the version to the new name. If you use the plugin for Claude Code, update it before you change the version ([Claude Code](10-claude-code.md#move-the-pin-with-your-parent) has the two commands for a library on the snapshot), or it stops your session with advice that does not fit.

Use the snapshot only for a short trial of a change to the parent that is not yet released, with the parent's maintainer, and move back to a release afterwards.

## See also

- [`RELEASES.md`](../../RELEASES.md): each release's changes, and [the version scheme](../../RELEASES.md#the-version-scheme)
- [Getting started](02-getting-started.md)
- [Your library's documentation](04-everyday-work.md#your-librarys-documentation)
- [Troubleshooting](06-troubleshooting.md)
