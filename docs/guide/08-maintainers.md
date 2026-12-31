# For maintainers of the parent

This page helps you build, test and release the parent itself, and find the full detail when you change it.

It is a short tour. The design documents under [`docs/design/`](../design/) are the reference, and [`CLAUDE.md`](../../CLAUDE.md) holds the working rules; each section below links to them.

## What is in the repository

The repository is one Maven build of seven modules. Its only Java code is what implements a gate: the architecture gate's rules, the performance gate's jars, and the readers its child projects test that gate with.

| Path | What |
|------|------|
| `pom.xml` | The [parent](09-glossary.md#parent) POM, `com.soliscode:soliscode-parent`: every version, the [gates](09-glossary.md#gate), the profiles, the site |
| `soliscode-build-tools/` | The [build-tools](09-glossary.md#build-tools) jar: the Checkstyle rules, the Javadoc stylesheet and the licence gate's lists, under `src/main/resources/soliscode/` |
| `soliscode-architecture/` | The architecture gate's ArchUnit rules, with their own tests. Its sources are under `src/rules/java`, not `src/main/java`: `src/main/java` turns the gate on, and the gate would make the jar depend on itself ([architecture.md](../design/system/architecture.md#3-building-soliscode-build-tools-without-itself)) |
| `soliscode-performance-api/`, `soliscode-performance-maven-plugin/` | **Since 0.1.11:** released with the parent: the performance gate's API jar, which your benchmarks use, and its Maven plugin, prefix `soliscode-performance`, with the goals `run`, `baseline`, `host-key`, `release-check` and `compare`. [Performance](03-gates/performance.md) says how a library uses them; [build-and-test.md](../design/reference/build-and-test.md#performance) has the detail |
| `soliscode-performance-fixtures/` | The code that reads the stand-in host, machine and measurements a performance child project keeps in its `src/fixtures/`, named with the `soliscode.performance.fixture.host`, `.machine` and `.raw` properties, so that each outcome shows the same on every machine. A fourth property, `soliscode.performance.fixture.clock=simulated`, puts only the quiet wait on a simulated clock: the machine is still read, but the 30-minute wait takes no time, so a full verify's load cannot hold a run for half an hour. A child project gives it to the gate's plugin as a dependency. Its install and deploy are skipped: only the invoker installs it, into its test repository, and it is never released |
| `.mvn/jvm.config` | The JVM options ErrorProne needs to compile the rules jar and the performance jars, as in a library |
| `soliscode-parent-it/` | The [child projects](09-glossary.md#child-project) under `src/it/`, which test the parent. This module is never installed into your local repository; the setup projects go only into the invoker's test repository under `soliscode-parent-it/target/` |
| `scripts/` | `verify.sh`, `test-plugin.sh`, `release/release.sh`, `release/deploy.sh`, which deploys a release to Maven Central (from 1.1.0), the git hooks and their installer; **Since 0.1.14:** `publish-javadoc.sh`, which publishes a release's Javadoc, and its test under `scripts/tests/`; **since 0.1.19**, `pages-site.sh`, the work of the workflow's job, and its test, `scripts/tests/test-pages-site.sh`; **from the next release**, `checks.sh`, with its settings in `checks/`: [the script checks](03-gates/README.md#the-checks-you-copy) |
| `doc-templates/`, `.github/workflows/pages.yml` | **Since 0.1.14:** the documentation templates a library can use, and the one workflow, which only deploys the stored Javadoc to Pages ([documentation.md](../design/reference/documentation.md), [github.md](../design/reference/github.md)) |
| `claude-plugin/`, `.claude-plugin/` | The Claude Code [plugin](09-glossary.md#plugin) the libraries share, and its marketplace ([Claude Code](10-claude-code.md)). It is released with the parent, but is not part of the Maven build |
| `RELEASES.md` | The version scheme, and an entry for each release |
| `LICENSE.txt`, `NOTICE`, `licenses/` | **Since 0.1.13:** the licence (Apache 2.0), with a section for the JDK's Javadoc stylesheet that build-tools bundles under the UPL, whose text is in `licenses/`; and the notice. The four jars the parent ships carry the licence and the notice under `META-INF/` |
| `CONTRIBUTING.md`, `CLA.md`, `CLA-SIGNATURES.md`, `.github/pull_request_template.md` | **Since 0.1.13:** how to contribute, the contributor licence agreement and who has signed it, and the pull request template. The plugin's `soliscode:commit-and-merge` checks the signatures before each merge, and lists what you must confirm in person ([licensing.md](../design/reference/licensing.md#the-check)) |
| `docs/design/` | The design documents: the full reference |
| `docs/guide/` | This guide |

## Building it

Run every command from the repository root. You need JDK 25 on the `PATH` and Maven 3.9 or later; the build refuses anything older. **From the next release:** `scripts/verify.sh` also runs [the script checks](03-gates/README.md#the-checks-you-copy), so install what they need: `brew install uv node osv-scanner gitleaks`, and have git 2.41 and Python 3.11 or later. `scripts/verify.sh` also needs `claude` (Claude Code) on the `PATH`: it validates the plugin and runs its hooks' tests before Maven, and stops if `claude` is missing.

```bash
scripts/verify.sh --iterate             # (since 0.1.19) the iteration category, while you work: the plugin's and scripts' tests, the link check, (from the next release) the linters, and mvn -P soliscode-iterate verify with the child project passing alone; not recorded
scripts/verify.sh                       # a merge's verify, recorded: the full one (since 0.1.19, -P soliscode-merge), or (since 0.1.17) only the plugin's and scripts' tests, the guide's link check and (from the next release) the linters, where every changed path is on the scoped list
scripts/verify.sh --full                # (since 0.1.17) the full verify from clean, recorded: every child project but the performance-* ones; (from the next release) then the scan for known vulnerabilities, which needs the network, as in every full run
scripts/verify.sh --release             # a release's: the performance-* ones too, where the performance gate's code changed since the last release; (from the next release) every mutant of the performance modules, about half an hour more
mvn -B verify                           # the full verify's build, not from clean and not recorded; since 0.1.19 the full suite, every child project, and -P soliscode-merge the merge's build
mvn -B -Dinvoker.test=passing verify    # one child project, by its directory name under soliscode-parent-it/src/it/ (a performance-* one too)
mvn -B -Dinvoker.test='setup-*,license-finding' verify   # one that needs the setup projects (below)
mvn -B install                          # install 1.2-SNAPSHOT of the parent, build-tools, the rules jar and the performance jars into ~/.m2
mvn -B package site                     # this project's site; package first, since the site reads the build-tools jar this build makes
```

**Never run two Maven builds at once.** They share `target/` and the local repository, and each spoils the other.

**`mvn -B install` changes other projects.** Every library on your machine that names the [snapshot](09-glossary.md#snapshot), `1.2-SNAPSHOT`, as its parent builds with what you just installed. A library on a [release](09-glossary.md#release) (`X.Y.Z`, or an older `0.1.N`) is not affected. Install only when you mean a library to try your working copy. **Since 0.1.19:** a library that depends on a soliscode-test built on a release of the snapshot's own number (1.2.0 or later, for `1.2-SNAPSHOT`) fails the enforcer's Rule 5 on the snapshot; [build-and-test.md](../design/reference/build-and-test.md#the-enforcers-dependency-rules) shows how to try it in a local repository of its own.

A green full [verify](09-glossary.md#verify) ends like this (the log is in `.git/soliscode/verify.log`; it took about four minutes on the machine it ran on):

```text
[INFO] Build Summary:
[INFO]   Passed: 75, Failed: 0, Errors: 0, Skipped: 0
[INFO] -------------------------------------------------
…
[INFO] Reactor Summary for SolisCode Parent 0.1-SNAPSHOT:
[INFO] 
[INFO] SolisCode Parent ................................... SUCCESS [  1.014 s]
[INFO] SolisCode Build Tools .............................. SUCCESS [  0.180 s]
[INFO] SolisCode Architecture ............................. SUCCESS [  4.271 s]
[INFO] SolisCode Performance API .......................... SUCCESS [ 15.322 s]
[INFO] SolisCode Performance Maven Plugin ................. SUCCESS [ 27.818 s]
[INFO] SolisCode Performance Fixtures ..................... SUCCESS [  2.412 s]
[INFO] SolisCode Parent Tests ............................. SUCCESS [03:21 min]
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
…
```

and `verify.sh` then prints this line to the terminal (it is not in the log). The tree it names is the one in its record for that build, `.git/soliscode/verified/17809b34756ea9fc209e2231583c07fc72278dc4`:

```text
verify.sh: green. Child projects: 75, all as expected; the performance-* ones: left-out (a merge's verify). Recorded for tree 17809b34756ea9fc209e2231583c07fc72278dc4.
```

**Since 0.1.17:** `verify.sh` with no option looks at what your branch changed since `main`, and picks one of two runs:

- **Scoped**, where every changed path is on the scoped list: the plugin and its marketplace (`claude-plugin/`, `.claude-plugin/`), `.claude/`, the documents under `docs/` and `doc-templates/` and the root's `README.md`, `CLAUDE.md` and the other Markdown files the list names, `scripts/publish-javadoc.sh`, `scripts/pages-site.sh` (since 0.1.19), `scripts/test-plugin.sh`, `scripts/tests/` and `.github/`. The list is in [build-and-test.md](../design/reference/build-and-test.md#what-a-merges-verify-runs). It runs the plugin's tests, the scripts' tests and the guide's link check (`.claude/skills/guide/scripts/check_links.py`), with no Maven, in about a minute (57 seconds on the machine the sample below ran on), and records a scoped run, which is enough to merge. **From the next release:** it runs the linters too, `scripts/checks.sh lint`, and the list has their settings: `scripts/checks/` but `osv_report.py`, `.gitleaks.toml` and `cspell-words.txt`.
- **Full**, for any other path, including one the list does not name, and for a branch with no change from `main`: the full verify above. `--full` runs it whatever changed. **From the next release:** also after a build whose scan found a [known vulnerability](03-gates/vulnerabilities.md), whatever you changed. Nothing merges from this clone until you update the library, or the owner accepts the finding.

Its first line says which, and why: it begins `verify.sh: the run: full (pom.xml needs the build): …`, or, for a branch that changed only a guide page:

```text
verify.sh: the run: scoped (no changed path needs the build): the plugin's tests, the scripts' tests and the guide's link check, no Maven, for tree c44ee9065c311f63bc2b1326c88829397e3b7e70 (HEAD 3bfda641be24e987c98b6fd91e8514a52b2a03b2); log in …/.git/soliscode/verify.log
verify.sh: green (scoped: 1 changed path, none needs the build). Recorded for tree c44ee9065c311f63bc2b1326c88829397e3b7e70.
```

A release needs a full run: `release.sh` refuses a scoped record. **Since 0.1.19:** it needs the record of `scripts/verify.sh --release`, and refuses a merge's.

`verify.sh` takes one option at most, `--full` or `--release` (since 0.1.19, `--iterate` too), and refuses to run if `MAVEN_ARGS` is set or `MAVEN_OPTS` (or a JVM options variable) sets a property: anything added to the build would make the record stand for a different build.

## The child projects

The parent's own Java is the architecture rules and the performance gate's jars, which have unit tests in their modules; everything else is tested by small Maven projects that inherit the parent as a library would. The invoker plugin builds each one during the verify, against this build's parent, build-tools, rules jar and performance jars, in a local repository of its own (`soliscode-parent-it/target/it-repo`), so an earlier install never leaks in.

The twenty-nine `performance-*` child projects test the performance gate itself, and run before a release, not in every verify, as the gate itself does in a library ([When to run it](03-gates/performance.md#when-to-run-it)). `scripts/verify.sh` leaves them out, and its record says so. **Since 0.1.19:** a plain `mvn -B verify` runs them, as the full suite; `-P soliscode-merge` leaves them out, and `release.sh` needs the record of `scripts/verify.sh --release`, the pre-release category. `scripts/verify.sh --release` runs them when the performance gate's code changed since the last release tag: the root `pom.xml`, the main code or POM of `soliscode-performance-api`, `soliscode-performance-maven-plugin` or `soliscode-performance-fixtures`, or the `performance-*` child projects and their shared scripts. From the next release, a changed `soliscode.api.baseline` line alone does not count in the two performance modules that are published. `release.sh` refuses a record without them then. When you work on the performance jars, you may run the ones your change touches by name, though no merge requires it, `mvn -B -Dinvoker.test='performance-release-check*' verify`, or all of them, `mvn -B -Dinvoker.test='performance-*' verify`.

| Kind | Projects | Passing means |
|------|----------|---------------|
| The ones that pass | Such as `passing`, `license-spellings`, `javadoc-generated`, `coverage-generated`, `architecture-own-rule`, `benchmark-test-sources`, `performance-run`, `performance-stale-module`, `performance-release-check`, `performance-compare`, `publish-javadoc-build` | Each builds, and every gate ran on it and found nothing. Each adds only what a library adds ([Getting started](02-getting-started.md)). `passing` and `coverage-generated` build their sites too; `publish-javadoc-build` is the exception to "every gate ran": it builds only `package site`, as `publish-javadoc.sh` does, so the Javadoc and coverage gates at `verify` never run and `-DskipTests` skips the architecture gate. Its tests fail if they run, and its passing shows only that the build ran none of them, its system tests and the site's Surefire report included; `license-spellings` shows the licence gate recognising four licence names (`Apache 2.0 License`, `Go License`, JMH's `GNU General Public License (GPL), version 2, with the Classpath exception`, and OSHI's `SPDX-License-Identifier: MIT`); `javadoc-generated` shows the Javadoc gate leaving out the classes JMH generates for a benchmark; `coverage-generated` shows the coverage gate leaving out generated classes (SBE's, Artio's and JMH's) that no test runs; `architecture-own-rule` shows a library's own ArchUnit rule running beside the shared ones; `benchmark-test-sources` builds twice, `verify` with a JMH benchmark in its test sources and then the benchmark command, and shows the gates' build running no benchmark; `performance-run` and `performance-stale-module` run the performance gate's command instead of `verify`, which runs the gates only up to `test-compile` (the guard, Checkstyle, the enforcer, the licence gate, ErrorProne) and then measures their benchmarks; `performance-stale-module` installs first, then runs the gate's command once against the `lib` it installed and once with `lib` built in the same build (`-am`); `performance-run` measures on this machine, with only the clock fixture (`-Dsoliscode.performance.fixture.clock=simulated`), and its build passes whether the gate says `PASSED` or `NOT CHECKED` for the machine: in a full verify the load usually makes it `NOT CHECKED (noisy machine)`; `performance-host-key` shows `host-key` and the gate's command naming the same key, and then, in a third build, the release check finding that run's record and refusing it at the check's step 3, since the run read the clock fixture: that build must fail (`invoker.buildResult.3 = failure`); `performance-release-check` runs only `mvn soliscode-performance:release-check` from its root, with no gate's build, over the two records its `prebuild.groovy` wrote, and passes |
| [Findings](09-glossary.md#finding) | `checkstyle-finding`, `javadoc-finding`, `license-finding` and the other `*-finding` projects | Its build **failed**, on its own gate, with the message that gate prints |
| [Setup projects](09-glossary.md#setup-project) | `setup-license-non-osi`, `setup-license-none`, `setup-license-apache`, `setup-license-go`, `setup-license-jmh`, `setup-license-oshi`, `setup-architecture-test-jar`, `setup-architecture-config`, `setup-architecture-other`, `setup-performance-other`, and **since 0.1.19** `setup-license-gpl`, `setup-license-gpl2`, `setup-license-agpl`, `setup-license-sspl`, `setup-license-cpe`, `setup-license-dual`; from the next release, `setup-api-release` | They built first and were installed into the invoker's test repository, so the licence, architecture, performance guard and API compatibility projects can depend on them |

**Since 0.1.11:** the gate's command judges what it measures, and the other `performance-*` projects, most on stand-in measurements, show each outcome it can give: `PASSED`, `NOT CHECKED (…)` or `FAILED (…)`. Those that must fail say so in their `invoker.properties`, `*-finding` or not: `performance-too-noisy` and `performance-noisy-failed` fail too, and their `SUCCESS` means the build failed as it should; `performance-baseline-accept`'s first build must fail and its second, which accepts the new baseline, must pass; `performance-host-key`'s third build, the release check, must fail. Each `performance-*` project is made a git repository of its own by its `prebuild.groovy` before its build, since the gate reads whether the tree is clean. The two `performance-release-check*` projects' `prebuild.groovy` also runs `host-key` in the project, in a Maven build of its own, and writes run records with this machine's key into the project's own `.git`, as a release would find them; `performance-release-check-finding` must fail, naming six of its seven modules and the step each fails. [architecture.md](../design/system/architecture.md#4-the-child-projects) lists them.

**Since 0.1.11:** `performance-compare` runs `mvn soliscode-performance:compare`. That goal measures a module's JMH benchmarks under two configurations the module declares, in turns, and compares the second's medians with the first's. The project does this twice. `quiet` against `slow`, a configuration that slows a benchmark, must end `FAILED`. `quiet` against `flaky`, whose second launch fails, must end `NOT MEASURED`. Both builds succeed, since a comparison is a report: its verdict never fails the build, and it is not one of the gate's outcomes ([build-and-test.md](../design/reference/build-and-test.md#performance)). The project is a git repository of its own too, so that its check that no run record was written looks in its own `.git`.

**From the next release:** the [mutation gate](03-gates/mutation.md) has its own. `mutation-finding`, `mutation-minimum-finding` and the `guard-mutation-*-finding` projects fail on it. `mutation-merge` and `mutation-merge-finding` build in a git repository of their own, with a branch that changes a line, to show what a merge measures. `mutation-excluded` shows a test left out with a reason. `property-tests` runs [property tests](04-everyday-work.md#property-tests) in each kind of build, then a short fuzzing search, and `guard-fuzz-profile-finding` shows the fuzzing profile refused in any build but the iteration one.

Every child project with main code sets `mutation.minimum.score`, most of them to 0, since they test another gate.

**From the next release:** [SpotBugs](03-gates/spotbugs.md) and the [dependency analysis](03-gates/dependency-analysis.md) have theirs: `spotbugs-*`, `suppression-finding`, `dependency-*`, and the `guard-spotbugs-*`, `guard-dependency-analysis-*` and `guard-checkstyle-*file-finding` projects. The dependency analysis runs in every child project, and before the profiles' gates at `verify`. So a project that shows another gate there fail must declare just what it uses, or it fails for the wrong reason.

**From the next release:** the [API compatibility gate](03-gates/api-compatibility.md) has `api-compatibility*`, `api-baseline-finding` and `guard-api-compatibility-*finding`. Three of them compare with `setup-api-release`, a small library installed first as version 1.0.0. Every other child project with main code sets `soliscode.api.baseline` to `none`. `guard-publish-sbom-finding` shows the deploy's guard refusing each property that would leave the SBOM out.

`license-finding`, `license-missing-finding`, `license-spellings`, `license-shipped`, `license-shipped-finding`, `license-shipped-sspl-finding`, `architecture-test-code-finding`, `architecture-config-finding`, `guard-architecture-version-finding`, `guard-performance-finding`, `guard-performance-version-finding` and `guard-performance-fixtures-finding` depend on setup projects. To build one of them alone, name the setup projects too: `-Dinvoker.test='setup-*,license-spellings'`. Without them the build can't find its dependency, or finds one an earlier run left in `soliscode-parent-it/target/it-repo`. From the next release, so do `api-compatibility`, `api-compatibility-finding` and `api-compatibility-source-finding`, on `setup-api-release`.

So the invoker's `SUCCESS` next to a `*-finding` project means that project's build failed as it should. Each one says so in its `invoker.properties`, and its `verify.groovy` checks that the failure came from the right gate. From `checkstyle-finding`:

```text
# The build fails on the one finding this project holds (verify.groovy checks the gate)
invoker.buildResult = failure
```

```groovy
// The build failed, and on Checkstyle: the one finding this project holds.
def log = new File(basedir, 'build.log').text

assert log.contains('[AvoidStarImport]') : 'the build did not fail on Checkstyle'
assert log.contains('BUILD FAILURE')
```

Each `*-finding` project also sets, in its own POM, the switches that would turn its gate off. That it still fails shows the parent fixes them.

Each project's own log is `soliscode-parent-it/target/it/<project>/build.log`. Read it when a project fails. Don't pass `-Dinvoker.skip=true` to a verify: `soliscode-parent-it` fixes the invoker's skip settings, so it skips nothing, but it is on the list of flags never to use, as the gates' skip switches are ([build-and-test.md, "Flags never to use"](../design/reference/build-and-test.md#flags-never-to-use)).

## The git hooks

Install them once per clone:

```bash
scripts/install-git-hooks.sh
```

- **pre-commit** builds the parent, build-tools, the rules jar and the performance jars (in seconds, without the child projects) when a commit changes a build file: a POM, `.mvn/`, `soliscode-build-tools/`, `soliscode-architecture/`, `soliscode-performance-api/`, `soliscode-performance-maven-plugin/` or `soliscode-parent-it/`. It refuses a commit that leaves a build file unstaged. **From the next release:** first, it refuses a commit that adds a [secret](03-gates/secrets.md).
- **pre-push** refuses a push to `main` of any commit that skipped the pre-commit hook (`git commit --no-verify`). Commit it again with the hook, then push. **From the next release:** it also refuses a push whose commits add a secret.

The hooks start Maven, so don't commit while another build is running.

## Making a release

A release is made only when the [project owner](09-glossary.md#owner) asks for one, or a task's acceptance list does; never just because a task merged. It is recorded in `RELEASES.md`, installed into your local repository and tagged, and then, from 1.1.0, deployed to [Maven Central](09-glossary.md#maven-central) by hand ([below](#deploying-to-maven-central)).

**Since 0.1.8:** the tag also holds the Claude Code [plugin](09-glossary.md#plugin) at the release's version, and `release.sh` pushes the tag to GitHub (to GitLab before the move), so that a library can pin the plugin to it. The plugin is not on Central: a library fetches it from the tag.

1. Be on `main`, with a clean working copy (`git status --porcelain` prints nothing), and no other build running. `claude` must be on the `PATH`, and `git push origin` must work without a prompt, since the script validates the plugin and pushes the tag.
2. Run `scripts/verify.sh --release` on that tree unless its record is already enough. `release.sh` refuses a tree with:
   - no green record;
   - a merge's record that left out the `performance-*` projects, where the performance gate's code changed since the last release;
   - **since 0.1.17**, a scoped record.
3. Write the release's changes, as Markdown bullets without a heading, to a file outside the repository: a file inside it leaves the working copy unclean, and `release.sh` refuses that. Start from the bullets under `## Unreleased` in `RELEASES.md`.
4. Run:

   ```bash
   scripts/release/release.sh --changes <file> --trailer "Co-Authored-By: …"
   ```

   `--trailer` is optional, and may be given more than once; each adds a trailer line to the release commit. The project gives every commit its `Co-Authored-By:` line this way.

**From the next release:** the release's verify is the one run that measures every mutant of the performance modules. `release.sh` and `deploy.sh` need its record, and leave the mutation gate out of their own builds.

The script picks the version (below), builds and installs it from clean with every child project run again, writes its entry in `RELEASES.md`, commits `Release X.Y.Z` and tags `vX.Y.Z`. That commit also sets the plugin's version and marketplace name to the release, a second commit, `Start X.Y-SNAPSHOT after X.Y.Z`, sets them back for `main`, and the script pushes the tag.

**From the next release:** the parent's `revision` in the root `pom.xml`, such as `1.2-SNAPSHOT`, names the series, 1.2. The script makes the next release in it: 1.2.0 first, then 1.2.1. To see which it would make, without making it (it reads the last commit, so commit a change of `revision` first):

```bash
bash -c 'source scripts/lib/records.sh && next_version'
```

```text
1.2.0
```

A library must be able to trust the number ([What the version number tells you](05-new-release.md#what-the-version-number-tells-you)). So before the long verify, compare it with what changed. If the script would make a patch, but a change can fail a library's build or take away something it used, move the series first, to `1.3-SNAPSHOT` say. Better, the first change after a release that needs a minor moves the series in the same task. [maven-central.md](../design/reference/maven-central.md#5-the-version-and-the-release) lists what to edit.

**From the next release:** `release.sh` does three things more:

- **It looks for secrets and known vulnerabilities.** Before the build it reads every commit for [secrets](03-gates/secrets.md); after it, it looks up every library the build used ([known vulnerabilities](03-gates/vulnerabilities.md)). A finding stops it before it makes any commit or tag.
- **It builds the release twice**, the second time in another directory and without tests, and compares the files. If one differs, it stops before it makes any commit or tag. Both builds use the time of the commit in place of the clock. The release's entry records that time, so anyone can build the same files again.
- **It moves the API baseline.** The commit `Start X.Y-SNAPSHOT after X.Y.Z` also sets `soliscode.api.baseline` to the release, in the three modules that have code and are published ([API compatibility](03-gates/api-compatibility.md)). Until the release is published on Maven Central, only your machine has it, and the gate fails in any other clone of `main`.

The entry it wrote for 0.1.2 begins:

```markdown
## 0.1.2 — 2026-11-08

Commit `7735ead`. Full verify: 14 child projects, all as expected.

Install coordinates: `com.soliscode:soliscode-parent:0.1.2` (pom) and `com.soliscode:soliscode-build-tools:0.1.2`.
```

The script pushes the tag; then the `release` skill updates the guide and README for the new release in a commit of its own, and pushes `main`. A library moves to the release by changing the version in its `<parent>` ([Moving to a new release](05-new-release.md)), and its plugin pin with it ([Claude Code](10-claude-code.md)).

Then, with the owner's go-ahead, the `release` skill deploys the release to Maven Central ([below](#deploying-to-maven-central)), and publishes its Javadoc. If you release without the skill, run both yourself; the Javadoc's publish is:

```bash
scripts/publish-javadoc.sh X.Y.Z
```

## Deploying to Maven Central

From 1.1.0, each release is deployed to Maven Central by hand, from your Mac, after `release.sh` and the push of `main`: the parent, build-tools, the architecture rules, the performance gate's API jar and its Maven plugin, five artifacts at one version. A library then gets them from Central, with nothing to install. Nothing deploys by itself: no pipeline runs it, and the upload always stops at the Central Portal until you publish it there.

What you need, once:

- an account on the Central Portal, <https://central.sonatype.com>, that may deploy under the namespace `com.soliscode`;
- a GPG key, with `gpg` on the `PATH` and the key's public half on a key server Central reads (`keys.openpgp.org`, `keyserver.ubuntu.com`);
- in your Maven settings, a server with the id `central`, holding the Portal's user token, and an active profile that sets the property `env.GPG_KEY_ID` to the key's fingerprint. The POM names those two and nothing else of the settings. They hold credentials: never print them or paste them anywhere, and never let Claude read or change them.

1. With the owner's go-ahead for this deploy, run:

   ```bash
   scripts/release/deploy.sh X.Y.Z
   ```

   It refuses unless the tag `vX.Y.Z` is here and on `origin` at the same commit, that commit changes only what `release.sh` commits, and a green record of `scripts/verify.sh --release` covers the tree `release.sh` released. It builds the tag in a temporary worktree with every gate again (`clean deploy` with the profile `soliscode-publish`), which adds the sources and Javadoc jars, signs every file, and uploads the five artifacts to the Portal as one deployment, `com.soliscode X.Y.Z`. Then it checks the bundle it uploaded: the five artifacts and nothing else, each with its POM and signatures, and, from the next release, the SBOM of the whole project.
2. The upload stops once the Portal has validated it; if the Portal refuses it, the build fails with the Portal's reasons. The script ends by saying where the deployment waits.
3. Open <https://central.sonatype.com/publishing/deployments>, and check the deployment `com.soliscode X.Y.Z`: its five components, the signatures, the POMs. Then click **Publish**, or **Drop**.
   - **Publish:** the release reaches Central within about 30 minutes, for good. A release on Central can never be changed or deleted.
   - **Drop:** nothing is published, and the version can be deployed again once the cause is fixed. Drop it too if the script said the bundle is wrong. **From the next release:** if you will never publish that version, set `soliscode.api.baseline` back to the last published release in the same three modules, or every other clone of `main` keeps failing.

A failed deploy does not undo the release: the tag stands, and you run the deploy again once the cause is fixed. A deploy also installs what it builds into your local repository, as any `install` does.

**The dry run.** `scripts/release/deploy.sh --dry-run X.Y.Z` tries the whole deploy, the upload to the Portal included, from `HEAD` of a clean working copy, for a version whose tag does not exist yet, here or on `origin`, after a green `scripts/verify.sh --release` on that tree. It shows that the Portal accepts the bundle before a release depends on it. Always drop its deployment in the Portal: it is a branch's build, never a release. It also leaves that build in your local repository under the unreleased version, until `release.sh` installs the real one.

**Never publish automatically.** The profile `soliscode-publish` fixes the upload's `autoPublish`, `waitForPublishCompletion` and `waitUntil`, so that every deploy stops at the Portal, and its guard, `soliscode-guard-publish`, fails a POM that sets them or declares its own execution of the upload plugin. [maven-central.md](../design/reference/maven-central.md) has the design, and [build-and-test.md, "Deploying to Maven Central"](../design/reference/build-and-test.md#deploying-to-maven-central) the steps in full. A library deploys itself with the same profile ([Everyday work](04-everyday-work.md#deploying-to-maven-central)).

## Publishing the Javadoc

Each release's Javadoc of the rules jar and the performance gate's modules is published, from 0.1.12, readable by everyone. **Since 1.1.0:** it is on GitHub Pages, at <https://soliscode.github.io/soliscode-parent/latest/> and `https://soliscode.github.io/soliscode-parent/<version>/`; the GitLab Pages site, `https://soliscode.gitlab.io/soliscode-parent/`, is left as it was and no longer updated.

`scripts/publish-javadoc.sh <version>` builds it on your machine, in a temporary worktree of the release's tag (`mvn -B -Drevision=<version> -DskipTests -Dmaven.test.skip.exec=true package site`). It stores the Javadoc as the asset `javadoc-<version>.zip` of the tag's GitHub release, making the release if the tag has none, and skipping a version stored already. Then it starts the project's one workflow, `.github/workflows/pages.yml`, on GitHub's own runners, whose one job, `pages`, copies the newest stored versions into the site. The script then checks the site as a stranger would. It needs `gh`, logged in. [github.md](../design/reference/github.md#2-the-published-javadoc-on-github-pages) has the design.

**Since 0.1.19:** the job puts only the newest three stored versions into the site (`soliscode.javadoc.site.versions`, 3 in this project's `pom.xml`), and older versions stay stored on their releases. The job's work, `scripts/pages-site.sh`, fills `latest/` without copying the newest version, and refuses a site over the Pages cap before it is deployed; the script prints the job's lines, the site's size among them. [Publishing your Javadoc](04-everyday-work.md#how-many-versions-your-site-keeps-and-its-size) has what a library sees.

**Since 0.1.15:** that build runs no test, since the release ran them all before its tag; [`publish-javadoc-build`](#the-child-projects) shows it.

Check what the repository's settings allow; this changes nothing:

```bash
scripts/publish-javadoc.sh --check <version>
```

It prints the repository, its visibility, how Pages is built, the branch the workflow runs on and its verdict. It refuses a repository that is not public, and Pages that is not built by the workflow.

Each check of the site gives up after 30 seconds, and the wait for the new deployment after two minutes in all, naming the address that did not answer, so a stalled Pages server fails the publish rather than hanging it.

- **A failed publish does not undo the release.** The tag and the installed artifacts stand. Run the script again: it skips the version if it was stored, and deploys again.
- **From the next release:** two people can publish different versions at the same time. Each run of the workflow reads which versions are stored when its turn comes, so the last run leaves the newest ones on the site. If the script says its run was cancelled, and nobody cancelled it, GitHub dropped it from the queue for a later one: run the script again to check the site.
- **Nothing is built in CI.** The workflow runs only when the script starts it, never on a push or a pull request, and builds nothing.

The setting it needs was set once, with the owner's approval: Pages, with GitHub Actions as its source (`gh api -X POST repos/soliscode/soliscode-parent/pages -f build_type=workflow`). A library that publishes sets its own up the same way ([github.md](../design/reference/github.md#26-what-a-project-sets-up-once)).

## Installing a release on another machine

From 1.1.0, a release is on Maven Central, and another machine gets it from there with its first build: there is nothing to install. The releases before it, 0.1.1 to 0.1.19, were installed only in the local Maven repository of the machine where each was made, and are not on Central. Their tags from 0.1.8 on, and `v0.1.1`, are on GitHub; the tags of 0.1.2 to 0.1.7 stay local. To install one of those releases on another machine, build it there from the commit it was made from. That commit is in its `RELEASES.md` entry (`Commit 0ffe646` for 0.1.19):

```bash
git clone git@github.com:soliscode/soliscode-parent.git
cd soliscode-parent
git checkout 0ffe646
mvn -B -Drevision=0.1.19 clean install
```

The repository is public: over SSH, as above, you need a GitHub key; `git clone https://github.com/soliscode/soliscode-parent.git` needs no login. This is the build `release.sh` runs, and takes a few minutes: it tests the child projects again, then installs `soliscode-parent`, `soliscode-build-tools`, `soliscode-architecture`, `soliscode-performance-api` and `soliscode-performance-maven-plugin` at `0.1.19`. Don't run `release.sh` for it: that makes a new release, which at 0.1.19's commit, whose `release.sh` counts `v0.1.*` tags, would be `0.1.20`.

## Changing a version

1. Change the version's property in `pom.xml`, and nowhere else. No library and no module names a [managed version](09-glossary.md#managed-version).
2. Read the library's or plugin's release notes for changes in behaviour, and note them in the task.
3. Run the full verify. The child projects show whether every gate still runs, and still fails where it should. The verify leaves out the `performance-*` ones; a version change in `pom.xml` makes the release's verify (`scripts/verify.sh --release`) run them, or run them now by name, `mvn -B -Dinvoker.test='performance-*' verify`.
4. Add a bullet under `## Unreleased` in `RELEASES.md`: a managed version reaches every library.

A new managed library is the owner's decision, proposed with its reason, its licence and the alternatives.

## Adding or changing a gate

A gate's rules change only by the owner's decision. Once it is agreed:

- **Every gate has a child project that shows it fail.** A new gate, or a change to one, comes with a `*-finding` project whose build fails on it, with `invoker.buildResult = failure` and a `verify.groovy` that checks the gate's own message, not just `BUILD FAILURE`. The project also sets the gate's switches, to show they have no effect.
- **`passing` still passes**, with nothing added but what a library adds.
- **No switch turns the gate off.** The plugin's skip and fail settings are literals in the gate's execution, not properties, so a library can't set them.
- **Record what a library sees**: a bullet under `## Unreleased` in `RELEASES.md`, the gate's page in this guide ([The gates](03-gates/README.md)), and the gate tables in `CLAUDE.md` and `build-and-test.md`.

## How the work is done

- **Tasks are GitHub issues** in [soliscode/soliscode-parent](https://github.com/soliscode/soliscode-parent/issues). Issue #7 is task `T-0007`; its branch is `T-0007-<short-name>`, made from `main`, and it lands on `main` as one squash commit.
- **The work is done with Claude Code**, following [`CLAUDE.md`](../../CLAUDE.md), the shared [plugin](09-glossary.md#plugin) in `claude-plugin/` and the skills under `.claude/skills/`, and **reviewed by Codex**: every task's design before it is built, and every branch before it merges, first by a reviewer agent and then by Codex.
- A commit is made only when the owner asks for it.
- **Start Claude Code with the plugin from your working copy**: `claude --plugin-dir claude-plugin`, from the repository's root. The parent loads its own copy, not a release, so that a change to a skill or hook is tried with the change to the gate it drives; `/reload-plugins` picks up an edit. In the Claude desktop app, which can't pass `--plugin-dir`, set up your clone once as the next section says. `scripts/test-plugin.sh` validates the plugin and runs its hooks' tests, and the full verify runs it first.

## Working in the Claude desktop app

The desktop app can't start Claude Code with `--plugin-dir`, so you install the plugin from your clone instead, once. You need Claude Code's command-line tool, `claude`, on your `PATH` for this.

1. In a terminal, from the root of your clone, on `main` or a task branch (not a release tag, whose marketplace has the release's name), run:

   ```bash
   claude plugin marketplace add "$PWD" --scope local
   claude plugin install soliscode@soliscode-main --scope local
   ```

   On a clone of the repository they printed:

   ```text
   Adding marketplace…✔ Successfully added marketplace: soliscode-main (declared in local settings)
   Installing plugin "soliscode@soliscode-main"...✔ Successfully installed plugin: soliscode@soliscode-main (scope: local)
   ```

2. In the desktop app, start a local Code session on the clone's folder, not in a worktree. It must be the folder you ran the commands in: the install is for that folder alone, and a session on another clone, an older one say, gets no `soliscode:` skills.
3. Check the session: the five `soliscode:` skills and the two reviewer agents are there, and no message says the plugin does not match.

The commands enable the plugin in `.claude/settings.local.json`, which git ignores. They also record the marketplace `soliscode-main` in your own Claude Code configuration (`~/.claude/plugins/`), for every project you open. Claude Code reads the plugin straight from your `claude-plugin/` folder, so an edit, committed or not, shows at the next session start, with nothing to install again.

When something is wrong, the session hook shows a message saying what, and Claude does nothing else until it is fixed:

- **A worktree.** A session in a git worktree gets the plugin of the clone the worktree was made from, not the worktree's own edits. Open the clone itself, or run `claude --plugin-dir claude-plugin` in the worktree from a terminal.
- **One clone per person.** Claude Code keeps one marketplace named `soliscode-main` per user, and the source added last is used everywhere. A second clone set up the same way takes the name over. So does a library on `1.2-SNAPSHOT` that installs `main` from GitHub, and your setup takes it back from that library, which then reports a mismatch. Run the two commands again for the one you are working on.
- **A released plugin in the way.** If you also enabled a release of the plugin for every project (`soliscode@soliscode-X.Y.Z`, in your user settings), it can load here instead of your working copy. Its own message may say only to restart with `--plugin-dir`. In the desktop app, run `claude plugin disable soliscode@soliscode-X.Y.Z --scope local` from the clone's root instead, then start a new session.

`--plugin-dir` still works in a terminal, and takes the place of the install for that session, so the plugin is never loaded twice.

## Where the detail is

| For | Read |
|-----|------|
| What the project is for, and the rules every change keeps | [constitution.md](../design/system/constitution.md), [section 6](../design/system/constitution.md#6-rules-every-change-keeps) |
| The modules, and how build-tools is built without itself | [architecture.md](../design/system/architecture.md) |
| Every child project, and what it must show | [architecture.md, section 4](../design/system/architecture.md#4-the-child-projects) |
| The commands, each gate in full, the hooks | [build-and-test.md](../design/reference/build-and-test.md): [Commands](../design/reference/build-and-test.md#commands), [The child projects](../design/reference/build-and-test.md#the-child-projects), [Git hooks](../design/reference/build-and-test.md#git-hooks) |
| What a merge's verify runs, scoped or full | [build-and-test.md, "What a merge's verify runs"](../design/reference/build-and-test.md#what-a-merges-verify-runs) |
| Releases, step by step, and what happens when a step fails | [build-and-test.md, "Releases"](../design/reference/build-and-test.md#releases), [The record of a green build](../design/reference/build-and-test.md#the-record-of-a-green-build), [`release.sh`](../design/reference/build-and-test.md#releasesh) |
| Every managed version, and changing one | [dependency-management.md](../design/reference/dependency-management.md), [Changing a version](../design/reference/dependency-management.md#changing-a-version) |
| The gates, the flags never to use, the task rules | [CLAUDE.md](../../CLAUDE.md), [The gates a child gets](../../CLAUDE.md#the-gates-a-child-gets) |
| The version scheme, and each release | [RELEASES.md](../../RELEASES.md) |
| The deploy to Maven Central, and the profile `soliscode-publish` | [maven-central.md](../design/reference/maven-central.md) |
| The documentation templates and the published Javadoc | [documentation.md](../design/reference/documentation.md) |

## See also

- [Ground rules and asking for changes](07-ground-rules.md)
- [Glossary](09-glossary.md)
