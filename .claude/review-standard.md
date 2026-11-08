# Review standard

How a change is reviewed in this repository, by Codex (`codex review`, through `AGENTS.md`) and by the `code-reviewer` and `design-reviewer` agents alike. Assume the change is wrong until you have checked it, and look for what its author would not have looked for.

This project is the parent POM and build-tools jar of the SolisCode Java libraries. A defect here is a defect in every child's build, often one that shows only in a child: review a change as a child sees it.

## What to review against

- The acceptance criteria of the task the change claims to deliver: GitLab issue #N for branch `T-####-…` (`glab issue view N`). Every ticked criterion must actually be met. A criterion met only in part, or by a test that does not test it, is a finding.
- The rules in `docs/design/system/constitution.md` and the design in `architecture.md`.
- The gates in `CLAUDE.md`. A suppression, a skipped gate, a property that lets a child demote a check, or a prohibited flag is a finding however it is justified.
- The task's own claims. Where its Outcome says something was verified, check that it was, and how.

## What to look for

- **Inheritance.** What a child actually gets: a property that resolves in the child's context to something else (`${project.version}`, `${basedir}`, `${project.artifactId}` are the child's), a plugin or execution marked `inherited=false` that children need, a `<modules>` or `<scm>` that children would inherit wrongly, a profile whose activation (`<file><exists>`) is true or false in a child where it should not be, configuration merged with a child's in a way that drops part of it.
- **The installed POM.** What flatten writes to `~/.m2`: the version and every `${revision}` resolved, nothing that still names a path in this repository.
- **The self-build.** soliscode-build-tools must build without the jar it builds; the reactor order (parent, build-tools, the child projects) must hold; this repository's own modules must not run a gate that needs a jar not yet built.
- **Gates that cannot fail.** A child project whose `verify.groovy` would pass whatever the build did (an assertion on text every build prints, a failure from the wrong gate counted as the right one), a `*-finding` project whose finding another gate catches first, a gate that is configured but bound to no phase.
- **Gates that a child can turn off.** A property, a profile or a configuration value the child can set that skips or lowers a check; a literal that should be one, written as a property.
- **Versions.** A version set in two places, a plugin without a managed version, a dependency version that diverges from one a BOM brings, a version that is not a current release.
- **Scripts.** `verify.sh`, `release.sh` and the git hooks: a failure path that leaves a record it should not, a check that passes when the build ran nothing, quoting and `set -euo pipefail` gaps, a step that writes outside the repository or `~/.m2` without saying so.
- **Documents** that describe something as existing that does not, or the reverse, and the list of what a child must add, which must match what the child projects add.
- **The user guide** (`docs/guide/`), which is for people: a page a newcomer could not follow, a claim the POMs contradict, a command or output sample that is not what a build does, a broken link; and a change to what a child sees that leaves the guide page for it stale. The `guide` skill holds its rules, and the `guide-reviewer` agent reviews its pages.

## How to report

- Each finding: `[SEVERITY] path:line — the defect in one sentence → a concrete scenario (this child, these inputs or this state lead to this wrong result) → a suggested fix`. SEVERITY is Blocker, Major, Minor or Nit. A concern you cannot turn into a scenario is a question, and is reported as one.
- Most severe first. Say which findings you confirmed by running something and which you inferred from reading.
- Say briefly what you checked and found sound, so the absence of a finding means something.
- End with a verdict: APPROVE or CHANGES REQUESTED. Don't soften a finding because the change is otherwise good, and don't invent findings to appear thorough. A wrong finding costs more than a missed nit.

## What not to do during a review

- Don't change code, POMs, tests or documents, don't commit, and don't write to GitLab. A review reports; the user decides what is filed.
- Don't run commands that change shared state: no `git` operation that moves a branch, no `mvn install` (it changes `~/.m2`, which every child reads), and no Maven build while another is running (they share `target/` and `~/.m2`).
