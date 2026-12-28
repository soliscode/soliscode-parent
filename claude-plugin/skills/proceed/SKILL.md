---
name: proceed
description: "Work a filed task from start to ready-to-merge — read the issue, branch, mark it in progress, read and write the design and review it, implement every acceptance criterion, run the gates, review the branch, tick the boxes, report. Use when the user says \"proceed with #N\" (or T-####), \"do #N\" or \"finish #N\". Stops before committing; committing and merging is the soliscode:commit-and-merge skill, on the user's word."
argument-hint: "<#N or T-####>"
---

# Proceed with $ARGUMENTS

The user's "proceed with #N" is the go-ahead for this whole loop, including the GitHub writes in it: the task's label swap, comments on its issue, and child tasks under it for its own steps (`soliscode:github-task`, "Child tasks"). Anything else on GitHub, and any commit, push or merge, waits for the user. The task procedure is the `soliscode:github-task` skill; read it if it is not loaded.

The project's own parts of this procedure are in its project file, `.claude/soliscode-project.md` (read it now, if it is not read yet in this session; the session's start names it and its GitHub values): "Design" for steps 4 and 5, "Implement" for step 6, "Decisions that are the user's" for step 2. Without a project file, stop and tell the user.

1. **Read the task**: `gh issue view N --comments`. Note every acceptance criterion; that list is the deliverable. The title and opening paragraph say what the task is; where they and a later section disagree, ask. If the list is too large for one session, say so now and ask (split, descope, or attempt it all) before starting. If it is `workflow::blocked`, say by what, and ask before working around the blocker.
2. **Decisions first.** If the task names decisions that are the user's, ask them now (AskUserQuestion, recommended option first) and record the answers on the issue.
3. **Branch** before the first edit: `git checkout main && git pull --ff-only`, then `git checkout -b T-####-<kebab-slug>`. A child task (its body starts `Part of #P`) is worked on #P's branch instead. Swap the label, from whichever it has (a blocked task the user said to start included): `gh issue edit N --remove-label workflow::planned,workflow::blocked --add-label workflow::in-progress`.
4. **Read the design** the task touches, as the project file's "Design" says. Where the docs and the code disagree, the code says what exists; fix the doc in the task, or say why not.
5. **Design review.** Once the task's design is written (where the project file's "Design" says), and before its implementation: the `soliscode:codex-review` skill's design review, the `soliscode:design-reviewer` agent until it approves, then Codex once. A task with no design change skips it; say so in the report.
6. **Implement**, as the project file's "Implement" says: a bug reproduced first by a test that is kept, a property test's find pinned as an `.example(...)` before the work goes on, what a change must come with, the documents kept in step (marking what is built and what is only designed). A regression the work exposes is fixed in this task.
7. **Gates**: the project's `gates` skill for what changed. All green. While implementing, the iteration category after each change; at the end, the pre-merge category once (the shared rules, "The categories of a build"), and its timing report on the issue where the project's log has timestamps.
8. **Code review**: the `soliscode:codex-review` skill's code review, the `soliscode:code-reviewer` agent until it approves, then Codex once on the approved branch, again only after changes in behaviour. Re-run the gates a fix touches.
9. **Tick and record**: tick the issue's boxes and add its Outcome (`soliscode:github-task`, "Finishing") only once every criterion is met. Comments on the issue for decisions and findings worth keeping.
10. **Report** to the user, outcome first: what was built, what the tests found, the gate results, the reviews and their verdicts, anything unusual or routed around, and that it is ready for "commit and merge". Don't commit unless asked. If the task is finished, recommend clearing the context in one line (the shared rules, "Context").
