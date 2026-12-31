---
github-repo: soliscode/soliscode-parent
---
# soliscode-parent: the project file for the soliscode plugin

The values and the parts of the shared skills and reviewers that are this project's own (docs/design/reference/claude-plugin.md, "The project file").

## Project

soliscode-parent, the parent POM (`com.soliscode:soliscode-parent`), the build-tools jar (`com.soliscode:soliscode-build-tools`), the architecture rules jar (`com.soliscode:soliscode-architecture`) and the Claude Code plugin (`claude-plugin/`) of the SolisCode Java libraries. A defect here is a defect in every child's build, often one that shows only in a child: review a change as a child sees it.

## Labels

- `area::build` for the parent POM, the build-tools jar, the gates and the scripts; `area::ai-dev` for the agent instructions, the plugin, the skills and the reviewers. These are the project's own.
- `fix` (a bug) and `quality`.
- The status labels `workflow::planned`, `workflow::in-progress` and `workflow::blocked`. GitHub has no group labels: each of these is this repository's own copy. Never put another label on an issue here unless it is listed above.

New tasks are filed with `workflow::planned,area::build` unless they are about the agent setup (`area::ai-dev`).

## Other projects

soliscode-test is `soliscode/soliscode-test`, soliscode-common `soliscode/soliscode-common`, soliscode-quant `soliscode/soliscode-quant`, each a GitHub repository. A blocker there is written fully qualified (`**Blocked by:** soliscode/soliscode-quant#M`) and its dependency added with that issue's `id`, read from its repository (`soliscode:github-task`, "Filing a task").

## Decisions that are the user's

A new managed dependency, a gate made stricter or looser, a Checkstyle rule added or removed, an entry added to or removed from the approval list in `CLAUDE.md`, and a change that a child must act on when it moves to the next release (a new required property or file, a removed profile).

## Design

Read `docs/design/system/constitution.md` and `architecture.md` before changing the build, and `docs/design/reference/build-and-test.md`, `dependency-management.md` and, for the agent setup, `claude-plugin.md`, and for the documentation templates or the Javadoc's publication, `documentation.md`. Where the docs and the POMs disagree, the POMs say what exists; fix the doc in the task, or say why not. A task's design is written under `docs/design/`.

## Implement

- For a bug, reproduce it first: a child project under `soliscode-parent-it/src/it/` whose build shows it, kept as a test. A change to what a child inherits (a gate, a version, a profile) gets a child project that shows it, passing or failing as it should. A change to a plugin hook gets a test in `claude-plugin/tests/`.
- Keep the docs that describe what changed in step, marking what is built and what is only designed.
- If what a child sees changed, add it under `## Unreleased` in `RELEASES.md`, and update the user guide too (the `guide` skill: every page that names it, with real output, the change marked `**From the next release:**`), run the guide's link check, and review the changed pages with the `guide-reviewer` agent until it approves.
- If that change can fail a child's build, or take something from it, when the child changes only its `<parent>` version and its plugin pin, the next release is a minor (#55). Where the root POM's series has a release already (`bash -c 'source scripts/lib/records.sh && next_version'` prints a patch), the task moves the series too, as `docs/design/reference/maven-central.md`, section 5, "Moving the series", says.
- A change to the plugin is tried in this session with `/reload-plugins`, or in the desktop app at the next session start (the plugin is loaded from `claude-plugin/`, with `claude --plugin-dir claude-plugin` in a terminal, or from the local install in the desktop app: `claude-plugin.md`, "The desktop app").

## Review focus

**Read first:** `CLAUDE.md` (the modules, the gates a child gets, the conventions), `docs/design/reference/build-and-test.md` for what the change touches, and `claude-plugin.md` for a change to the plugin.

**What to look for:**
- **Inheritance.** What a child actually gets: a property that resolves in the child's context to something else (`${project.version}`, `${basedir}`, `${project.artifactId}` are the child's), a plugin or execution marked `inherited=false` that children need, a `<modules>` or `<scm>` that children would inherit wrongly, a profile whose activation (`<file><exists>`) is true or false in a child where it should not be, configuration merged with a child's in a way that drops part of it.
- **The installed POM.** What flatten writes to the local repository: the version and every `${revision}` resolved, nothing that still names a path in this repository.
- **The self-build.** soliscode-build-tools must build without the jar it builds, and soliscode-architecture must not depend on itself (no `src/main/java`); the reactor order (parent, build-tools, the rules jar, the child projects) must hold; this repository's own modules must not run a gate that needs a jar not yet built.
- **Gates that cannot fail.** A child project whose `verify.groovy` would pass whatever the build did (an assertion on text every build prints, a failure from the wrong gate counted as the right one), a `*-finding` project whose finding another gate catches first, a gate that is configured but bound to no phase.
- **Gates that a child can turn off.** A property, a profile or a configuration value the child can set that skips or lowers a check; a literal that should be one, written as a property.
- **Findings left out** (#50). A `@SuppressFBWarnings` or a `usedDependencies` entry the user did not approve; one whose reason does not hold, that covers more than the finding (a class, a package, a pattern name that starts another), or a library listed as used that could be removed. The hook cannot see either.
- **API compatibility** (#51). A package added to the gate's `excludes` that is exported, covers more than it says, or that the user did not approve; a `soliscode.api.baseline` of `none`, or older than the last release, where a newer one exists; an execution that sets `soliscode.api.unreleased`; and a `module-info.java` that stops exporting a package or drops a `requires transitive`, which the gate cannot see.
- **Versions.** A version set in two places, a plugin without a managed version, a dependency version that diverges from one a BOM brings, a version that is not a current release.
- **Scripts.** `verify.sh`, `release.sh`, `test-plugin.sh` and the git hooks: a failure path that leaves a record it should not, a check that passes when the build ran nothing, quoting and `set -euo pipefail` gaps, a step that writes outside the repository or the local repository without saying so.
- **The plugin.** A hook that blocks on an event it cannot read, a refusing hook a child can lose without noticing, an approval rule the hook misses or a command it prompts for wrongly, a version check that passes on a mismatch, a shared skill that names a value only one project has.
- **The list of what a child must add**, which must match what the child projects add, and what a child adds to use the plugin (`claude-plugin.md`).
- **The user guide** (`docs/guide/`), which is for people: a page a newcomer could not follow, a claim the POMs contradict, a command or output sample that is not what a build does, a broken link; and a change to what a child sees that leaves the guide page for it stale. The `guide` skill holds its rules, and the `guide-reviewer` agent reviews its pages.

**Commands a reviewer may run** (read-only): `git diff`, `git log`, `grep`, `gh issue view`, `scripts/test-plugin.sh`. To see what a child inherits, read the effective POM of a child project after a build: `soliscode-parent-it/target/it/<project>/` holds the cloned projects and their `build.log`s; `mvn help:effective-pom` in one of them (with `-Dmaven.repo.local=soliscode-parent-it/target/it-repo`) is read-only, and allowed only if no other build is running (`pgrep -f maven` shows none). Never `mvn install`.
