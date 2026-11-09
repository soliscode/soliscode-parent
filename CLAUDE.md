# CLAUDE.md

soliscode-parent: the shared parent POM (`com.soliscode:soliscode-parent`) and build-tools jar (`com.soliscode:soliscode-build-tools`) of the SolisCode Java libraries, `soliscode-test`, `soliscode-common` and `soliscode-quant`. Every child builds with the same versions, plugins and gates, kept here in one place. The project has no Java code of its own. It replaced the old `org.soliscode:soliscode-parent` 1.0.x (Java 23, semantic-release, a CI deploy) in #1, which moved the build from soliscode-quant's root POM (the user's decision on soliscode/soliscode-quant#6). It is developed with Claude Code, with Codex reviewing; [`AGENTS.md`](AGENTS.md) points Codex at this file.

Built (#1): the parent POM, the build-tools jar, the child projects that test them, the scripts and git hooks, and local releases. **Don't describe a gate or anything else as existing without checking the POMs**: each design document marks its parts Built, Partly built or Designed, and this file does the same (the user guide does not: it describes `main`, the `guide` skill says how).

## Where things are

| Path | What |
|------|------|
| [`docs/design/system/constitution.md`](docs/design/system/constitution.md) | What the project is, its goals, scope, rules and anti-patterns. **Read before changing the build**, with `architecture.md`. |
| [`docs/design/system/architecture.md`](docs/design/system/architecture.md) | The modules, how soliscode-build-tools is built without itself, how a child uses the parent |
| [`docs/guide/`](docs/guide/README.md) | The user guide, for people: setting a library up on the parent, each gate, fixing a failed build, and a chapter for maintainers. The `guide` skill says how it is written and kept current |
| [`docs/design/reference/`](docs/design/reference/) | `build-and-test.md` (commands, each gate, the child projects, **what a child adds**, releases, the git hooks), `dependency-management.md` (every version, changing one) |
| [`RELEASES.md`](RELEASES.md) | The version scheme, and each release's entry; `## Unreleased` collects what tasks change for children |
| `pom.xml` | The parent POM: every version, the gates, the profiles, the site |
| `soliscode-build-tools/` | The jar of `soliscode/checkstyle.xml`, `soliscode/javadoc/stylesheet.css` and the licence gate's lists under `soliscode/license/` |
| `soliscode-parent-it/` | The child projects under `src/it/`, built by the invoker: `passing`, and at least one `*-finding` per gate |

When the docs and the POMs disagree, the POMs say what exists; fix the doc in the task that finds it, or say why not.

## Claude Code setup

- **Skills** (`.claude/skills/`):
  - `proceed`: a task from start to ready-to-merge.
  - `commit-and-merge`.
  - `gitlab-task`: the task workflow in full.
  - `gates`.
  - `codex-review`.
  - `release`: only on the user's `/release`, or where a task's acceptance list asks for a release.
  - `guide`: writing or updating the user guide under `docs/guide/`.
- **Agents** (`.claude/agents/`): `design-reviewer`, `code-reviewer` and `guide-reviewer`. All are read-only, run on Opus at high effort, and review to [`.claude/review-standard.md`](.claude/review-standard.md), the standard Codex reviews to as well; `guide-reviewer` reads guide pages as a newcomer would, to the `guide` skill's rules.
- **Reviews** (the `codex-review` skill). Every task's design is reviewed before it is built, and every branch before "commit and merge".
  - The stand-in agent goes first, and runs again until it approves.
  - Codex then reviews the approved version once. It reviews again only if its findings lead to changes in behaviour, which the stand-in checks first.
  - If Codex is at its limit, the stand-in's approval is enough to merge.
  - To spend fewer tokens: the first round gets a tight brief, later rounds resume the same reviewer on what changed since, and a documentation-only fix waits for the next round.
  - Run the stand-ins at effort high, not max: max-effort rounds use the usage limits too fast.
- **Hooks** (`.claude/hooks/`, set in `.claude/settings.json`): edits under `target/` and `generated-sources/` and to `.flattened-pom.xml` are refused, and so are shell commands that name both `.m2` and `settings` (in any order, with any command), print the effective settings, or refer to `~/.m2` itself or to anything in it outside `repository/` (a recursive grep, a glob, a `cd`, a `find`, an `rm`): `~/.m2/settings.xml` must not be printed, changed or removed. Commands on `~/.m2/repository/...` pass. A command that needs to mention both for another reason is refused too; rephrase it, or use the Edit tool for a file that mentions them.
- **Settings:** `.claude/settings.json` holds only the schema, the hooks and `deny` rules. Personal allows go in `.claude/settings.local.json`. It is git-ignored, with `.claude/scheduled_tasks.lock`, `.claude/worktrees/` and `.mcp.json`.
- **Never** print or change `~/.m2/settings.xml`: it holds credentials, and Maven reads it without being told to. Never commit `.claude/settings.local.json` or `.mcp.json`.

## Tasks (GitLab issues)

Tasks are issues in [`soliscode/soliscode-parent`](https://gitlab.com/soliscode/soliscode-parent/-/issues) (project ID `72688995`). GitLab is reached with `glab` only, not an MCP server, and a task lands on `main` as one squash commit.
- **Numbering.** Issue #N is task `T-N`, padded to four digits (#7 is T-0007). Call tasks by issue number (#7) when talking to the user; the T-tag goes in titles, branch names and commit messages.
- **Status.** Status is a `workflow::planned`, `workflow::in-progress` or `workflow::blocked` label on an open issue; done is closed. The `gitlab-task` skill has the procedure and the labels.

The rules:
- **Commit only when the user asks.** "Proceed with #N" means the `proceed` skill: do the task and stop before committing. "Commit and merge" means the `commit-and-merge` skill.
- **One branch per task**, `T-####-<kebab-slug>` off `main`, made before the first edit, design-only tasks included, never reused. Its child tasks (GitLab Tasks under its issue) are done on it too. Only `main` is pushed (`git push origin main`).
- **Ship the whole acceptance list.** Don't split a filed task, defer listed work to a follow-up, call it out of scope, or close with a box unticked. If it looks too large for one session, say so before starting, say what makes it large, and ask. Don't quote effort estimates. A regression the work exposes is fixed in the task.
- **The task's title and opening paragraph say what it is.** If a later section seems to say otherwise, ask.
- **A blocked task** (`workflow::blocked`) is not started without the user's word. Say what blocks it.
- **Decisions that are the user's go to the user**, with a recommended option first. That includes a new managed dependency, a gate made stricter or looser, a Checkstyle rule added or removed, and a change that a child must act on when it moves to the next release (a new required property or file, a removed profile).
- **GitLab work items are the only work tracker.** A task is an issue. A step of a task worth tracking on its own (a review round, a decision, a measurement to redo) is a child task under it, never a list in a document. Work on a task may file child tasks under it for its own steps without asking; a new task waits for the user's ask, and so does anything in a child's project.

## Context

Recommend clearing the context (`/clear`, or a new session) in one line of the closing report; never clear it yourself. The points:
- after a task merges and its issue is closed, before the next task starts (the issue, this file, the skills and the docs carry what the next task needs);
- after a release;
- before a task in an unrelated area, even mid-session;
- when the session has been compacted and a new task is about to start;
- never in the middle of a task: its review rounds, its test runs and its merge belong to one context.

## Build and test

All commands run from the repository root. Detail and pitfalls are in [`build-and-test.md`](docs/design/reference/build-and-test.md); the `gates` skill says which to run. **Never run two Maven builds at once**: they share `target/` and `~/.m2`.

Built (#1): Java 25, from the JDK on the `PATH`; Maven 3.9 or later. The enforcer refuses anything older.

```bash
scripts/verify.sh                 # the full verify from clean: build-tools, then the forty-seven child projects; recorded for release.sh
mvn -B verify                     # the same build, unrecorded
mvn -B -Dinvoker.test=passing verify   # one child project (the name of its directory under soliscode-parent-it/src/it/)
mvn -B -Dinvoker.test='setup-*,license-finding' verify   # one that depends on a setup artifact: license-finding, license-missing-finding, license-spellings
mvn -B install                    # install 0.1-SNAPSHOT of the parent and build-tools into ~/.m2, for a child to try
mvn -B install && mvn -B site     # this project's site: the site unpacks soliscode-build-tools, so install it first
scripts/install-git-hooks.sh      # once per clone: the pre-commit and pre-push hooks
```

`mvn -B install` changes what every child on this machine builds with when it uses `0.1-SNAPSHOT`; a child on a release (`0.1.N`) is not affected.

The git hooks (`scripts/git-hooks/`) build the parent and build-tools when a commit changes a build file, and refuse a push to `main` of a commit that skipped them (`--no-verify`). They start Maven, so don't commit while a background build runs.

## The gates a child gets

A child that inherits the parent gets each of these: each is a **gate, not an advisory**, and fails the child's build like a compile error. This project shows each one running and failing in a child project under `soliscode-parent-it/src/it/`. The parent defines no property that turns a gate off, and it fixes, as literals in the gate executions, the switches that would turn a gate off or demote it: Checkstyle's `skip`, `skipExec`, `failOnViolation` and `maxAllowedViolations`; Javadoc's `skip` and `show`; the enforcer's `skip` and `fail`; JaCoCo's `haltOnFailure` and the data file `prepare-agent` writes and `check` reads; the compiler's `failOnWarning`, `failOnError` and `skipMain` in the `error-prone` profile; the licence plugin's `skipAddThirdParty`, `failOnBlacklist`, `failOnMissing` and `force`, its three lists, `useMissingFile` and `missingFile`, and its scope, group, artifact, transitive and optional filters (#3). Setting one of those in a child, as a property or `-D`, has no effect on the gate: each `*-finding` project sets its gate's switches and still fails. Since #7, what decides what each gate checks (Checkstyle's `configLocation`, Javadoc's `doclint`, JaCoCo's `propertyName`, and the rest) is fixed in the gate's own execution too, the executions have ids of their own (`soliscode-checkstyle`, `soliscode-enforcer`, `soliscode-javadoc`, `soliscode-license`, `soliscode-prepare-agent`, `soliscode-coverage-report`, `soliscode-coverage-check`, `soliscode-coverage-minimum`; `default-compile` for ErrorProne), and the **gate guard** (enforcer `requireProperty` executions at `validate`: `soliscode-guard` and `soliscode-guard-<gate>`) fails a child that changes a gate anyway: a gate plugin's version (in `pluginManagement`, `plugins` or a property of the parent's, compared with literals the installed parent holds), its plugin dependencies, a deciding setting or the phase in an execution of the gate's id, and the parameters that narrow a gate or hide its findings (Checkstyle's `includes`, `excludes`, `suppressionsLocation`, `violationIgnore`, `checkstyleRules`; Javadoc's `excludePackageNames`, `skippedModules`, `sourcepath`, doclets; JaCoCo check's and, since #11, report's `includes` and any `excludes` but the parent's list of generated packages; the licence plugin's `includedTypes`, `missingLicensesFileArtifact`; ErrorProne/javac options that turn a check off, demote or narrow it, `-nowarn`; Surefire's `forkCount` 0, an `argLine` without `@{argLine}`, with or without an attribute on the element since #10, a command-line `argLine`), as configuration, POM property, `-D` or JVM property; since #10, also a setting the parent fixes given twice in a gate's execution (a second element, or one added with `combine.children="append"` on the execution's configuration), which the plugin would read instead of the parent's. Every enforcer execution overrides `rulesToSkip`, `rulesToExecute` and `commandLineRules`, so `-Denforcer.skipRules`, `-Denforcer.rules` and `-Drules` have no effect. `build-and-test.md`, "What a child cannot change", has the full list; `guard-*-finding` show each failing (`guard-*-repeated-finding` the repeats and `guard-coverage-attribute-finding` Surefire's elements with an attribute, #10), `checkstyle-own-execution` and `guard-allowed` what stays allowed. These stay open, since no literal in the parent can fix them: deactivating a gate's profile (`-P '!checkstyle-main'`, `'!checkstyle-test'`, `'!coverage'`, `'!error-prone'`, `'!license-main'`, `'!license-test'`), and a child's configuration of the guard's own executions. Two ways around the coverage check remain, since a build must be able to run without tests: `-DskipTests` and `-Djacoco.skip=true` leave it no execution data, and it then passes without checking. A full verify uses neither.

| Gate | Where it runs | State |
|------|---------------|-------|
| Checkstyle 13.4.2, `soliscode/checkstyle.xml` from soliscode-build-tools, severity error, main and test sources, at `validate`; every method camelCase, test methods (`@Test`, `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate`) by their own rule, `TestMethodName`, in main and test code alike | a module with `src/main/java` or `src/test/java` | Built, #1 (`checkstyle-finding`); test method names #2 (`test-method-name-finding`, `test-method-name-main-finding`) |
| Javadoc, `doclint` all, `failOnWarnings`, classic and Markdown `///` comments, main sources, JMH's generated `jmh_generated` classes left out (#9), at `verify` | every module with main sources | Built, #1 (`javadoc-finding`); JMH's classes #9 (`javadoc-generated`, `javadoc-generated-finding`, `guard-javadoc-excludes-finding`, `guard-javadoc-excludes-twice-finding`) |
| ErrorProne 2.52.0 (`failOnWarning`) and NullAway 0.14.3 at ERROR on `com.soliscode` and `org.soliscode`, main sources, at `compile`; `InvalidBlockTag` off by the user's decision on soliscode-quant#5 | a module with an empty `.errorprone` file | Built, #1 (`errorprone-finding`, `nullaway-finding`) |
| JaCoCo `check`, line coverage at least the module's `jacoco.minimum.coverage`, classes in `generated`, `artiogen` and `jmh_generated` packages left out (#11), at `verify` | a module with `src/main/java`, which must set the property | Built, #1 (`coverage-finding`); generated classes #11 (`coverage-generated`, `coverage-generated-finding`, `guard-coverage-excludes-finding`, `guard-coverage-excludes-twice-finding`) |
| Maven enforcer: Java 25, Maven 3.9, dependency convergence, no duplicate classes, no `system`-scope dependency (#3, since the licence gate cannot check one), and `jacoco.minimum.coverage` set where there is main code, at `validate` | every module | Built, #1 (`enforcer-finding`); the scope ban #3 (`system-scope-finding`) |
| The gate guard: a child's own version, plugin dependency, deciding or narrowing setting of a gate, as configuration or property, fails, naming the gate, at `validate` | every module, and beside each gate's profile | Built, #7 (`guard-*-finding`, `checkstyle-own-execution`, `guard-allowed`); a fixed setting given twice #10 (`guard-*-repeated-finding`) |
| Licences: every dependency, in every scope, under an OSI-approved licence named in its POM, by license-maven-plugin 2.6.0 `add-third-party`, with the lists from soliscode-build-tools, at `validate` | a module with `src/main/java` or `src/test/java` | Built, #3 (`license-finding`, `license-missing-finding`); the spellings `Apache 2.0 License` and `Go License` #5, JMH's GPL-2.0 with the Classpath exception #8, OSHI's `SPDX-License-Identifier: MIT` #12 (`license-spellings`) |
| OWASP dependency-check, advisory, `-P dependency-check` with `NVD_API_KEY` | on request | Built, #1; not run here, since it needs the key |

What a child must add itself (its `.mvn/jvm.config`, each module's `.errorprone` and `jacoco.minimum.coverage`, its own `revision`, `.flattened-pom.xml` in its `.gitignore`) is in `build-and-test.md`, "What a child adds". The child projects add exactly that.

Never use the following without the user's approval in the current session (approval on another task doesn't carry over), here or in a child project:
- `-Dinvoker.skip=true` in a verify
- `-DskipTests` or `-Djacoco.skip=true` in a full verify (they leave the coverage check nothing to check)
- `-Dcheckstyle.skip=true`, `-Dmaven.javadoc.skip=true`, `-Denforcer.skip=true`, even where the parent fixes them
- a property, `-D` or plugin configuration in a child that narrows a gate: Checkstyle's `includes`, `excludes`, `suppressionsLocation`, `violationIgnore`; the enforcer's `rulesToSkip`; Javadoc's `excludePackageNames`, `skippedModules`; the licence plugin's `includedTypes`, `missingLicensesFileArtifact`, or any licence list or exception of a child's own; a plugin of a child's own that writes under `target/license/`, or a `<build><directory>` outside `target/`; a `system`-scope dependency
- `-P '!error-prone'`, `-P '!checkstyle-main'`, `-P '!checkstyle-test'`, `-P '!coverage'`, `-P '!license-main'` or `-P '!license-test'`, or an ErrorProne option that turns a check off or demotes it (`-XepAllErrorsAsWarnings`, `-Xep:<Check>:WARN|OFF`)
- Surefire's `-DforkCount=0` or a command-line `-DargLine`, and the enforcer's `-Denforcer.rules`, `-Denforcer.skipRules` or `-Drules` (the gate guard refuses each since #7, but never used)
- a version, plugin dependency or setting of a gate's plugin in a child, or an execution of a gate's id (the gate guard refuses one since #7); a child's configuration of the guard's own executions (`soliscode-guard`, `soliscode-guard-<gate>`), which turns it off
- a `-D` in `MAVEN_OPTS`, `JAVA_TOOL_OPTIONS`, `_JAVA_OPTIONS` or `JDK_JAVA_OPTIONS` (verify.sh and release.sh refuse one)
- `-Dmaven.test.skip=true` (`-DskipTests` is fine outside a full verify, such as a child's install gate)
- `-Dmaven.test.failure.ignore=true` in a gate
- `-Djacoco.haltOnFailure=false`
- a `<SuppressionSingleFilter>` for one file in `checkstyle.xml`
- hand-written code in a package named `jmh_generated`, which the Javadoc gate leaves out as JMH's (#9), or in a package with a part named `generated` or `artiogen`, which the coverage gate leaves out with `jmh_generated` as generated (#11)

The parent has no property that turns a gate off or lowers it; don't add one. Its `jacoco.check.skip` skips the coverage check alone, for a build that runs no tests; a full verify never passes it.

## Design constraints

- **The build of soliscode-build-tools never needs the jar it builds.** Only Checkstyle and the licence gate read the jar during a build, and they run only in modules with Java sources; build-tools has none ([architecture.md](docs/design/system/architecture.md), section 3).
- **What the parent pins resolves the same in every child.** A version or path the parent sets uses `${revision}` (resolved by flatten when installed) or a literal, never `${project.version}`, `${basedir}` or another property that a child's own model would change.
- **Every version is set in the parent's properties, and only there.** A child names no plugin or third-party version the parent manages ([dependency-management.md](docs/design/reference/dependency-management.md)).
- **Nothing depends on a path or project outside this repository.** Plugins and dependencies come from Maven Central.
- **Every gate has a child project that shows it fail**, and `passing` shows a child that adds only what "What a child adds" lists getting every gate.

## Conventions

- **POMs:** two-space indentation; every plugin's version in `pluginManagement`, from a property; a comment on each part that says why it is there, and, where it differs from soliscode-quant's root POM at `4b76c3a`, what changed in the move. XML comments cannot hold `--`.
- **Scripts:** Bash with `set -euo pipefail`, the Apache 2.0 header, and a usage line.
- **Licence:** Apache 2.0 (`LICENSE.txt`).
- **Mermaid:** no semicolons in diagrams (node text, edge labels, `Note over`); Mermaid reads `;` as a statement end.
- **Commits:** stage explicitly (no `git add -A`, `git commit -a` or bare `git stash`), and end the message with the `Co-Authored-By:` trailer.
- **What a child sees differently** (a version, a gate, a required property or file) goes under `## Unreleased` in `RELEASES.md`, and into the user guide's page for it (`docs/guide/`, the `guide` skill), in the task that changes it.
