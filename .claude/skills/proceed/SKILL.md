---
name: proceed
description: "Work a filed task from start to ready-to-merge — read the issue, branch, mark it in progress, read and write the design and review it, implement every acceptance criterion, run the gates, review the branch, tick the boxes, report. Use when the user says \"proceed with #N\" (or T-####), \"do #N\" or \"finish #N\". Stops before committing; committing and merging is the commit-and-merge skill, on the user's word."
argument-hint: "<#N or T-####>"
---

# Proceed with $ARGUMENTS

The user's "proceed with #N" is the go-ahead for this whole loop, including the GitLab writes in it: the task's label swap, comments on its issue, and child tasks under it for its own steps (`gitlab-task`, "Child tasks"). Anything else in GitLab, and any commit, push or merge, waits for the user. The task procedure is the `gitlab-task` skill; read it if it is not loaded.

1. **Read the task**: `glab issue view N --comments`. Note every acceptance criterion; that list is the deliverable. The title and opening paragraph say what the task is; where they and a later section disagree, ask. If the list is too large for one session, say so now and ask (split, descope, or attempt it all) before starting. If it is `workflow::blocked`, say by what, and ask before working around the blocker.
2. **Decisions first.** If the task names decisions that are the user's, ask them now (AskUserQuestion, recommended option first) and record the answers on the issue.
3. **Branch** before the first edit: `git checkout main && git pull --ff-only`, then `git checkout -b T-####-<kebab-slug>`. A child task (its body starts `Part of #P`) is worked on #P's branch instead. Swap the label, from whichever it has (a blocked task the user said to start included): `glab issue update N --unlabel workflow::planned,workflow::blocked --label workflow::in-progress`.
4. **Read the design** the task touches: `docs/design/system/constitution.md` and `architecture.md` before changing the build, and `docs/design/reference/build-and-test.md` and `dependency-management.md`. Where the docs and the POMs disagree, the POMs say what exists; fix the doc in the task, or say why not.
5. **Design review.** Once the task's design is written under `docs/design/`, and before its implementation: the `codex-review` skill's design review, the `design-reviewer` agent until it approves, then Codex once. A task with no design change skips it; say so in the report.
6. **Implement.** For a bug, reproduce it first: a child project under `soliscode-parent-it/src/it/` whose build shows it, kept as a test. A change to what a child inherits (a gate, a version, a profile) gets a child project that shows it, passing or failing as it should. A regression the work exposes is fixed in this task. Keep the docs that describe what changed in step, marking what is built and what is only designed. If what a child sees changed, update the user guide too (the `guide` skill: every page that names it, with real output, the change marked `**From the next release:**`), run the guide's link check, and review the changed pages with the `guide-reviewer` agent until it approves.
7. **Gates**: the `gates` skill for what changed. All green.
8. **Code review**: the `codex-review` skill's code review, the `code-reviewer` agent until it approves, then Codex once on the approved branch, again only after changes in behaviour. Re-run the gates a fix touches.
9. **Tick and record**: tick the issue's boxes and add its Outcome (`gitlab-task`, "Finishing") only once every criterion is met. Comments on the issue for decisions and findings worth keeping.
10. **Report** to the user, outcome first: what was built, what the tests found, the gate results, the reviews and their verdicts, anything unusual or routed around, and that it is ready for "commit and merge". Don't commit unless asked. If the task is finished, recommend clearing the context in one line (`CLAUDE.md`, "Context").
