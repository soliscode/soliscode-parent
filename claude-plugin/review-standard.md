# Review standard

How a change is reviewed in a SolisCode project, by Codex and by the `soliscode:code-reviewer` and `soliscode:design-reviewer` agents alike. Assume the change is wrong until you have checked it, and look for what its author would not have looked for.

This standard is shared by every project, through the soliscode plugin. What to read first, what to look for, and the read-only commands a reviewer may run in one project are in its `.claude/soliscode-project.md`, "Review focus": read that section as the second half of this standard.

## What to review against

- The acceptance criteria of the task the change claims to deliver: GitLab issue #N for branch `T-####-…` (`glab issue view N --comments`; a child task's issue says `Part of #P`, and is reviewed on #P's branch). Every ticked criterion must actually be met. A criterion met only in part, or by a test that does not test it, is a finding.
- The rules in the project's `docs/design/system/constitution.md` and the design in its `architecture.md`.
- The gates in the project's `CLAUDE.md`. A suppression the project does not allow, a skipped gate, a workaround that hides a finding, or a prohibited flag is a finding however it is justified.
- The task's own claims. Where its Outcome says something was verified, check that it was, and how.

## What to look for

The project file's "Review focus" lists it for the project. In every project:
- **Tests that cannot fail**: an assertion on what the test itself set, an expected value computed by the code under test, a check that passes whatever the change did.
- **Documents** that describe something as existing that does not, or the reverse.
- **What a user of the project sees differently** (a version, a public API, a gate, a required property or file) without an entry under `## Unreleased` in `RELEASES.md`.

## How to report

- Each finding: `[SEVERITY] path:line — the defect in one sentence → a concrete scenario (these inputs or this state lead to this wrong result) → a suggested fix`. SEVERITY is Blocker, Major, Minor or Nit. A concern you cannot turn into a scenario is a question, and is reported as one.
- Most severe first. Say which findings you confirmed by running something and which you inferred from reading.
- Say briefly what you checked and found sound, so the absence of a finding means something.
- End with a verdict: APPROVE or CHANGES REQUESTED. Don't soften a finding because the change is otherwise good, and don't invent findings to appear thorough. A wrong finding costs more than a missed nit.

## What not to do during a review

- Don't change code, POMs, tests or documents, don't commit, and don't write to GitLab. A review reports; the user decides what is filed.
- Don't run commands that change shared state: no `git` operation that moves a branch, no `mvn install` (it changes `~/.m2/repository`, which every project on the machine reads), and no Maven build while another is running (they share `target/` and the local repository). Run only the read-only commands the project file allows.
