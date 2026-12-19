---
name: github-task
description: "The SolisCode task workflow on GitHub issues — what a task is (issue #N = T-N), its workflow:: labels, filing, blocking, the acceptance checkboxes, the Outcome, child tasks (sub-issues), and dependency reconciliation. Use when filing, starting, updating, blocking or closing a task, or when asked what to work on next or what a T-number is."
---

# GitHub task workflow

All work is tracked as issues, and child tasks under them (sub-issues), in the project's GitHub repository: its name is the project file's `github-repo` (written `<repo>` below, as `soliscode/soliscode-parent`). The project file is `.claude/soliscode-project.md`, whose GitHub values the session's start puts in the context; read its "Labels" and "Other projects" before filing or linking. Without one, stop and tell the user. The issues are the only record of what is planned, in flight, blocked or done; a document never holds a to-do list. Reach GitHub with `gh` (`-R <repo>`, or from the repository, where it is the default); no GitHub MCP server is used.

**Task identity:** issue #N is task `T-N`, padded to four digits (#7 is T-0007), and the title begins with the tag: `T-0007: <title>`. Speak of tasks to the user by issue number (#7); the T-tag goes in titles, branch names and commit messages.

## Status

| Status | Representation |
|--------|----------------|
| Planned | open + `workflow::planned` |
| In progress | open + `workflow::in-progress` |
| Blocked | open + `workflow::blocked` + a `**Blocked by:** #N` line at the top of the body + a *blocked by* dependency on each blocker. All three, never a subset. |
| Done | closed, no `workflow::` label, every acceptance checkbox ticked, an Outcome paragraph at the end |

**Labels:**
- `workflow::planned`, `workflow::in-progress`, `workflow::blocked`: the status. GitHub has no group labels, so each repository has its own copy of them (`gh label create`, once per repository).
- The project's own labels are in the project file's "Labels". Use no other, and don't create, rename or delete a label without the user's ask.

Swap a label with `gh issue edit N --remove-label workflow::planned --add-label workflow::in-progress`; don't rewrite the whole set.

**What's next:** `gh issue list --label workflow::planned` (and `workflow::in-progress` for anything started).

## Filing a task

Filing writes to GitHub, so file only when the user asks for a task to be filed (except child tasks for a task's own steps; see Child tasks).

1. Write the body to a file in the scratchpad (what and why, then `Acceptance criteria:` and a `- [ ]` list), and `gh issue create --title "<title>" --label "workflow::planned,<the project's labels for it>" --body-file <file>`. It prints the issue's URL; the number is its last part.
2. Prefix the title: `gh issue edit N --title "T-NNNN: <title>"`, the number padded to four digits.
3. If it is blocked, use `workflow::blocked`, put `**Blocked by:** #M` first in the body, and add the dependency, which takes the blocker's database `id`, not its number:

   ```bash
   gh api -X POST repos/<repo>/issues/N/dependencies/blocked_by -F issue_id=$(gh api repos/<repo>/issues/M --jq .id)
   ```

   A blocker in another repository is written fully qualified (`**Blocked by:** soliscode/soliscode-quant#M`), and its `id` read from that repository (`gh api repos/soliscode/soliscode-quant/issues/M --jq .id`), from the project file's "Other projects"; the dependency works across repositories.

## Child tasks

A step of a task worth tracking on its own (a review round, a decision, a measurement to redo) is a **sub-issue** of the task's issue, not a list in a comment or a document. Work on a task may file child tasks under it for its own steps without asking; a new task, or anything in another project, waits for the user's ask. Sub-issues share the repository's numbers with issues, so child #N is `T-N` too: title it `T-NNNN: <title>`, give it a `workflow::` label and the parent's other labels, and write its body as a task's (`Acceptance criteria:` and a `- [ ]` list), with `Part of #<parent>.` first. File it as an issue (`gh issue create`, as above), then attach it to the parent by its database `id`:

```bash
gh api -X POST repos/<repo>/issues/<parent>/sub_issues -F sub_issue_id=$(gh api repos/<repo>/issues/<child> --jq .id)
```

`gh issue edit`, `gh issue view` and `issue_body.py` work on it as on any issue. List a task's children, with their state:

```bash
gh api repos/<repo>/issues/<parent>/sub_issues --jq '.[] | "#\(.number) \(.state) \(.title)"'
```

A child task is worked on its parent's branch, never one of its own, and finished with its parent (see Finishing).

## While working

- Decisions and findings worth keeping go as comments: `gh issue comment N --body-file <file>` (or `--body "..."` for a line). Decisions that are the user's go to the user first (AskUserQuestion, recommended option first).
- Read a task with `gh issue view N --comments`.

## Finishing (done by the `soliscode:commit-and-merge` skill)

- Tick every box with `python3 -I "${CLAUDE_PLUGIN_ROOT}/skills/github-task/scripts/issue_body.py" tick N`, run from the project's root, where it reads the project file (it changes only `- [ ]` to `- [x]`, code blocks included), and add the Outcome with `python3 -I "${CLAUDE_PLUGIN_ROOT}/skills/github-task/scripts/issue_body.py" outcome N <file>`: what was built, what the tests found, the gates and their results, and where the logs are. Never tick a box whose work is not done.
- **Child tasks** are finished with their parent, in the same `soliscode:commit-and-merge`: list them (above); each open child has every box ticked and its Outcome, or the parent is not ready; the squash commit carries a `Closes #M` for each, beside the parent's.
- The squash commit on `main` says `Closes #N`, which closes the issue when pushed to the default branch. Then remove the `workflow::` label from it and each child, whichever it has: `gh issue edit N --remove-label workflow::planned,workflow::in-progress,workflow::blocked`.
- **Dependency reconciliation.** List `gh issue list --label workflow::blocked`. For each, read its blockers' states (`gh api repos/<repo>/issues/N/dependencies/blocked_by --jq '.[] | "\(.html_url) \(.state)"'`); where all are closed, swap to `workflow::planned` and annotate its line: `**Blocked by:** #M — cleared YYYY-MM-DD`.

## Ship the whole acceptance list

When the user says to execute a filed task, the deliverable is every acceptance checkbox in its body.

- Don't split it into sub-scopes, file follow-up or carryover tasks for listed work, call listed work "out of scope", or close the task with a box unticked.
- If the list looks too large for one session, say so **before starting**, and ask whether to split it into filed tasks, descope it, or attempt it all. Don't quote effort estimates; say what concretely makes it large.
- A regression the work exposes is part of the task. The task doesn't close until it is fixed; the fix is not a new task.
