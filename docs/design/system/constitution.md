# Constitution

What soliscode-parent is, what it is for, and the rules every change keeps. Read it, with [architecture.md](architecture.md), before changing the build.

## 1. How to read

Each part of the system documents is marked:

- **Built**: the POMs and scripts do it today.
- **Partly built**: some of it exists; the text says which part.
- **Designed**: intended, not yet built. The issue that builds it is named.

A rule or decision that no code builds names the task that recorded it.

When a document and the POMs disagree, the POMs say what exists. A change that finds a document wrong fixes the document in the same task, or says why not.

## 2. What the system is

Built (#1). The shared build of the SolisCode Java libraries, in two artifacts, from #17 a third, and from #25 the performance gate's three:

| Artifact | What |
|----------|------|
| `com.soliscode:soliscode-parent` (pom) | The parent POM: every plugin and third-party version, Java 25, the enforcer, Checkstyle, Javadoc, ErrorProne and NullAway, the coverage check, the licence gate (#3), flatten and the `${revision}` version, Surefire's configuration, and the site |
| `com.soliscode:soliscode-build-tools` (jar) | The files the parent's gates read: the Checkstyle rules, the Javadoc stylesheet, and the licence gate's lists (#3) |
| `com.soliscode:soliscode-architecture` (jar; Built, #17) | The architecture gate's ArchUnit rules, which the parent runs in every module with main code, and the building blocks a library's own rules may use |
| `com.soliscode:soliscode-performance-api` (jar; Built, #25 to #30) | The performance gate's annotations, scenario and A/B contracts (since #29 a configuration's own host factors), and its runner, which since #29 runs a comparison's configuration around and during its cases ([design.md](../performance/design.md)) |
| `com.soliscode:soliscode-performance-maven-plugin` (maven-plugin; Built, #25 to #30) | The performance gate, run on its own command: its `run` goal, which measures a module's benchmarks and scenarios (#25) and compares them with the module's limits and baseline (#26), its `baseline` goal (#26), its `host-key` goal and the real host key and machine state (#27), and the run records and its `release-check` goal (#28), and its `compare` goal, the A/B comparison, a report outside the gate (#29); the approval hook asks before its `baseline` goal and an edit of a baseline (#30) |
| `com.soliscode:soliscode-performance-fixtures` (jar; Built, #26; never installed outside the child projects' test repository) | The fixture readers of this project's own tests of the performance gate ([design.md](../performance/design.md), section 12.3) |

Built (#13): with them, at the same tag, the Claude Code plugin `soliscode` (`claude-plugin/`, listed by `.claude-plugin/marketplace.json`): the skills, reviewer agents, hooks and rules the children share ([architecture.md](architecture.md), section 7).

Its children are `soliscode-test`, `soliscode-common` and `soliscode-quant`, each in a repository of its own, each with `soliscode-parent` as its parent (the user's decision of 2026-11-05, soliscode/soliscode-quant#6: a shared parent POM and a build-tools jar, not a copy of the root POM in each repository). Until #17 the project had no Java code of its own; since #17 it has the code that implements a gate, the architecture rules, and since #25 the performance gate's API jar and plugin, and no other (section 4.2). It is released locally, since `0.1.1`, and since #13 its release tags are pushed, so that a child can fetch the plugin at its release; [RELEASES.md](../../../RELEASES.md) has the version scheme and each release.

It replaces `org.soliscode:soliscode-parent` 1.0.x (Java 23, semantic-release, a CI deploy to the GitLab registry, a resources jar with `checkstyle.xml`), whose tags `v1.0.0`–`v1.0.5` stay (#1).

## 3. Goals

1. **One build for every library.** Every child builds with the same versions, plugins and gates, and each is set in one place, this parent. Strong means: a child names no plugin or third-party version the parent manages, and a version is changed for every child by changing one property here. Built (#1).
2. **A child gets every gate by inheriting.** Strong means: a child that inherits the parent and adds only what [build-and-test.md](../reference/build-and-test.md), "What a child adds", lists gets every gate, shown by the child project `passing`; and its build fails on a finding of each gate, shown by at least one `*-finding` child project per gate. Built (#1). Built (#25 to #30): the performance gate is a gate outside the build's phases, run on its own command (`mvn soliscode-performance:run`), since a quiet machine cannot be had inside a build; a child gets it by adding `.performance` to a module, it fails the command's build on a failed check, shown by `performance-*-finding` child projects, and it is enforced at a release by the release check a child's `release.sh` calls, which fails unless each module's latest full run on the host passed ([build-and-test.md](../reference/build-and-test.md), "Performance"). Not so for the script checks (Built, #52: known vulnerabilities, secrets, and the linting of scripts, documents and workflows): Maven runs none of them, so a child copies them, by the user's decision ([script-checks.md](../reference/script-checks.md), section 5).
3. **No gate can be demoted by a child.** Strong means: the parent has no property that turns a gate off or lowers it; the values that could (`failOnWarning`, NullAway's level and packages, the Checkstyle rules and their jar's version) are literals; and the plugins' switches that would turn a gate off or demote it are fixed in the gate executions, shown by each `*-finding` child project setting its gate's switches and still failing. Built (#1). Built (#7): what decides what each gate checks is fixed in the gate's own execution, which has an id of its own, and the gate guard fails a child that changes a gate anyway, through its own plugin version, plugin dependency, configuration or execution of the gate's id, through a property of the parent's version properties (the installed parent compares with literals), or by setting a parameter that only narrows what a gate checks (includes, excludes, suppressions, rules to skip), which until #7 only a review refused ([architecture.md](architecture.md), section 5). Built (#10): the guard also fails a child that gives a setting the parent fixes twice in a gate's execution, which until #10 kept the guard's check and let the plugin read the child's value. What remains, on purpose, on the list of flags never to use: a child's configuration of the guard's own executions; `jacoco.check.skip`, which skips the coverage check alone for a build that runs no tests; `-DskipTests`, `-Dmaven.test.skip.exec` (#35) and `-Djacoco.skip`, which leave the check no execution data; and command-line options no literal can fix, such as deactivating a gate's profile with `-P '!<id>'`. Built (#25 to #30): the performance gate's tolerances have ceilings in code, its bounds and factors are in the benchmarks' source, its guard refuses a child's version, plugin dependency or execution of its plugin, and a run with overrides, a dirty tree or the coverage agent is not checked and never counts for a release; what remains open is on the list too: not running it between releases, a release that does not call the check, `-P '!performance'` (the user's decision D-20), and a baseline changed without the user's approval (D-8), which the approval hook asks about; since #33 (D-23), a run record or baseline stamp written by hand, and a benchmark, a limit, a POM or `.mvn/` changed after a module's record, which still counts for a release until main code changes ([design.md](../performance/design.md), sections 11 and 12.8). Built (#43): the two lighter categories, `-P soliscode-iterate` and `-P soliscode-merge`, are the parent's own profiles, which leave some gates to a later category; a child cannot make them install, deploy or pass a release's check, and a plain `mvn verify` runs every gate ([categories.md](../reference/categories.md)).
4. **Releases are local and reproducible.** Strong means: a release is made from `main` with a green full verify on record for its tree, installed into `~/.m2` with every version resolved, recorded in `RELEASES.md` and tagged. Built (#1). Built (#13): the tag covers the plugin too, whose version is the release's, and is pushed to GitHub (to GitLab before #45); the Maven artifacts stayed local through 0.1.19. Built (#45): from 1.1.0 a release is also deployed to Maven Central, by hand: `scripts/release/deploy.sh` uploads it to the Central Portal, where it stops at the Portal's validation, and the maintainer clicks Publish there; nothing publishes by itself ([maven-central.md](../reference/maven-central.md)).
5. **The Claude Code assets are shared and pinned.** Strong means: the skills, agents and hooks the children share are one plugin, released with the parent, and a child whose plugin and parent versions differ is told so at session start. Built (#13).

## 4. Scope

### 4.1 Built

The artifacts in section 2; the child projects that test them (`soliscode-parent-it`); `scripts/verify.sh`, `scripts/release/release.sh` and the git hooks; the Claude Code setup (`CLAUDE.md`). All by #1. Built (#13): the Claude Code plugin and its marketplace ([architecture.md](architecture.md), section 7).

### 4.2 Not goals

- Java code other than what implements a gate: a library of shared code belongs in `soliscode-common`, not here, even code the libraries' tests share. Code that implements a gate (since #17, the architecture rules; since #25, the performance gate's API jar and plugin, and the fixture readers of its child projects (#26), with its A/B comparison, `compare`, since #29, which is not part of the gate's outcomes but a goal of the same plugin, the gate's comparison over other runs; all Built, #25 to #30) is allowed here, so that a rule and the gate that runs it are released together, at the same version (the user's decision on #17). Such code passes the gates a child's code does, and its module builds without the jar it builds ([architecture.md](architecture.md), section 3).
- A deploy of the Maven artifacts other than by hand, from 1.1.0, to Maven Central, stopping at the Portal for the maintainer's Publish (#45), or a CI pipeline that builds, runs a gate or deploys. Releases are local, and the gates run on the developer's machine (the user's decision, soliscode/soliscode-quant#6); only the release tags are pushed (#13). The published Javadoc (#34) is neither: `scripts/publish-javadoc.sh` builds it locally, stores it as a zip on the tag's GitHub release and starts the one workflow, `.github/workflows/pages.yml`, whose `pages` job only unpacks the stored versions into GitHub Pages, and since #41 measures the site it laid out and refuses one over the host's cap, a check of the deployment's size, not of anything built, so no gate runs in CI; the script writes to GitHub through `gh` alone, and pushes nothing ([documentation.md](../reference/documentation.md), section 3; [github.md](../reference/github.md), section 2, #45). Since #45 a release is deployed to Maven Central by hand, from the maintainer's machine (`scripts/release/deploy.sh`; [maven-central.md](../reference/maven-central.md)), never by a pipeline.
- Managing the SolisCode libraries' own versions: each is released on its own, and a child names the versions of the others it uses.
- Settings for one child: what only one child needs goes in its own POM.

## 5. Constraints

- Java 25 and Maven 3.9 or later (Built, #1; the enforcer refuses older, here and in every child).
- Plugins and dependencies come from Maven Central only. The tools of the script checks (#52) are not part of the build: they come from PyPI, npm, GitHub and Homebrew, as [script-checks.md](../reference/script-checks.md), section 4, says. Nothing depends on a path outside this repository or on another local project.
- The build of soliscode-build-tools never needs the jar it builds, and the build of soliscode-architecture never depends on itself (#17; [architecture.md](architecture.md), section 3).

## 6. Rules every change keeps

- **The gates stay gates.** No property, profile or configuration value a child can set turns a gate off or lowers it in the full suite, a plain `mvn verify`, which every release runs. Since #43 (Built, the user's decision) the parent's own profiles `soliscode-iterate` and `soliscode-merge` are the lighter categories a build asks for, while coding and before a merge; they can install and deploy nothing, and the release check refuses them ([categories.md](../reference/categories.md)). Otherwise: the parent defines none, and fixes the plugins' switches that would turn a gate off or demote it in the gate executions; a child that narrows a gate through a plugin parameter, or changes a gate through its own version, plugin dependency, configuration or property, fails the gate guard (Built, #7; until #7 a review refused it), a fixed setting given twice (Built, #10) or inside another element (Built, #53) included. A gate's rules change only by the user's decision.
- **Pinned values resolve the same in every child.** A version or path the parent fixes uses `${revision}` or a literal, never a property a child's model would change (`${project.version}`, `${basedir}`).
- **Every version in one place.** Each plugin and third-party version is a property of the parent POM, used in `pluginManagement` or `dependencyManagement`. The versions of the script checks' tools (#52) are in `scripts/checks.sh`, and only there.
- **Every gate shown failing.** A gate added or changed comes with a child project whose build fails on it, and `verify.groovy` checks that it failed on that gate and not another. A script check (#52) is shown failing by `scripts/tests/test-checks.sh`.
- **What a child sees is recorded.** A change a child would notice (a version, a gate, a required property or file) goes under `## Unreleased` in `RELEASES.md`, and into the user guide (`docs/guide/`, the `guide` skill).
- **Each part says why.** Each part of a POM has a comment saying what it is for, and where it differs from soliscode-quant's root POM at `4b76c3a`, what changed in the move.

## 7. Gates

`CLAUDE.md`, "The gates a child gets", lists the gates a child inherits, with their state and the flags never to use. In short, all Built: Checkstyle, Javadoc, ErrorProne and NullAway, the JaCoCo coverage check (with, from #18, each method's missed complexity at most 3), the Maven enforcer (#1), the licence gate (#3), since #48 the mutation gate, since #50 bug patterns (SpotBugs with FindSecBugs) and the dependency analysis, and since #51 API compatibility with the last release (japicmp); and Built (#17), the architecture gate, ArchUnit rules every library keeps, from soliscode-architecture; Built (#25 to #30), the performance gate, run on its own command, not in the build's phases, which measures a module's benchmarks and scenarios and compares them with the module's limits and its baseline for the host key, and leaves a run record that the release check a child's `release.sh` calls reads, so that it is enforced at a release; with it the A/B comparison, `compare`, a report beside the gate that enters neither its outcomes nor the release check; and the approval hook's rules for its baselines and its profile (#30). Its test-side library is soliscode-test's, `com.soliscode.test.performance`, Built by soliscode/soliscode-test#69 and released in soliscode-test 0.1.6. This project's own gate is the verify. Since #40 a merge's is scoped by what the branch changed: a branch that changes only the plugin, scripts outside the build or documents runs the plugin's and the scripts' tests with no Maven, and any other change, as a release always does, runs the full verify, which builds the rules jar and the performance modules with their tests and the child projects, and since #13 first validates the Claude Code plugin and runs its hooks' tests, so that it needs `claude` on the `PATH`. Since #33 a merge's full verify runs every child project but the twenty-nine `performance-*` ones, and a release's, `scripts/verify.sh --release`, runs those too where the performance gate's code changed since the last tag ([design.md](../performance/design.md), section 12.8). Built (#52), beside the gates a child inherits, the script checks it copies: known vulnerabilities, secrets, scripts, documents and workflows ([script-checks.md](../reference/script-checks.md)); they replace OWASP Dependency-Check, an advisory on request until then.

## 8. Anti-patterns

- A property, a profile or a skip flag that lets a child switch off a gate in the full suite, or a lighter category that can stand in for it (install, deploy or a release's check).
- A child project whose `verify.groovy` would pass whatever the build did.
- A version set in a child, or in two places here.
- A value the parent pins written as `${project.version}` or another property the child's model resolves.
- A to-do list in a document: work is tracked as GitHub issues (`CLAUDE.md`, "Tasks").
- Describing what is designed as if it were built.

## 9. Success criteria

| Criterion | State |
|-----------|-------|
| The full verify passes: `passing` gets every gate, each `*-finding` fails on its own; since #33 the `performance-*` ones in a release's verify where the performance gate's code changed | Yes (#1; #33) |
| The parent has no property that demotes a check, and a child's switch to turn off or demote a gate has no effect | Yes (#1) |
| A first release, `0.1.1`, installed from a tag | Yes (#1) |
| Each child (`soliscode-test`, `soliscode-common`, `soliscode-quant`) builds on a release of this parent | Not yet: each child's own task |
