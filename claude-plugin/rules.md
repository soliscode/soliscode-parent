# The shared rules of the SolisCode projects

These rules hold in every SolisCode project that uses the soliscode plugin. The project's `CLAUDE.md` holds what is its own (its modules, its build, its gates, its approval list) and its `.claude/soliscode-project.md` holds its values (its GitHub repository and labels, what to read before a change, what a review looks for). Where a project's `CLAUDE.md` departs from a rule here, `CLAUDE.md` wins; it names the rule it departs from.

## Tasks (GitHub issues)

Tasks are issues in the project's GitHub repository (the project file's `github-repo`). GitHub is reached with `gh` only, not an MCP server, and a task lands on `main` as one squash commit.
- **Numbering.** Issue #N is task `T-N`, padded to four digits (#7 is T-0007). Call tasks by issue number (#7) when talking to the user; the T-tag goes in titles, branch names and commit messages.
- **Status.** Status is a `workflow::planned`, `workflow::in-progress` or `workflow::blocked` label on an open issue; done is closed. The `soliscode:github-task` skill has the procedure and the labels.

The rules:
- **Commit only when the user asks.** "Proceed with #N" means the `soliscode:proceed` skill: do the task and stop before committing. "Commit and merge" means the `soliscode:commit-and-merge` skill.
- **One branch per task**, `T-####-<kebab-slug>` off `main`, made before the first edit, design-only tasks included, never reused. Its child tasks (sub-issues of its issue) are done on it too.
- **What is pushed:** `main` (`git push origin main`), and what the project's own `release` skill says a release pushes. No other branch or tag.
- **Ship the whole acceptance list.** Don't split a filed task, defer listed work to a follow-up, call it out of scope, or close with a box unticked. If it looks too large for one session, say so before starting, say what makes it large, and ask. Don't quote effort estimates. A regression the work exposes is fixed in the task.
- **The task's title and opening paragraph say what it is.** If a later section seems to say otherwise, ask.
- **A blocked task** (`workflow::blocked`) is not started without the user's word. Say what blocks it.
- **Decisions that are the user's go to the user**, with a recommended option first. The project file's "Decisions that are the user's" lists the project's own examples.
- **GitHub issues are the only work tracker.** A task is an issue. A step of a task worth tracking on its own (a review round, a decision, a measurement to redo) is a child task under it, never a list in a document. Work on a task may file child tasks under it for its own steps without asking; a new task waits for the user's ask, and so does anything in another project.

## Reviews

Every task's design is reviewed before it is built, and every branch before "commit and merge" (the `soliscode:codex-review` skill):
- The stand-in agent (`soliscode:design-reviewer` or `soliscode:code-reviewer`) goes first, and runs again until it approves.
- Codex then reviews the approved version once. It reviews again only if its findings lead to changes in behaviour, which the stand-in checks first.
- If Codex is at its limit, the stand-in's approval is enough to merge.
- To spend fewer tokens: the first round gets a tight brief, later rounds resume the same reviewer on what changed since, and a documentation-only fix waits for the next round.
- Run the stand-ins at effort high, not max: max-effort rounds use the usage limits too fast.

## The categories of a build

Since soliscode-parent #43, a build has three categories, each run through `mvn verify` (soliscode-parent's docs/design/reference/categories.md):
- **While coding, after each change:** the iteration category, `mvn -P soliscode-iterate verify` (or the project's own command for it). It runs Checkstyle, ErrorProne and NullAway and the unit tests, and installs nothing.
- **Before "commit and merge":** the pre-merge category, `mvn -P soliscode-merge verify` (or the project's recorded verify, which the project's `CLAUDE.md` names). Every gate, and the integration tests not tagged `release`.
- **Before a release:** the pre-release category, the full suite, a plain `mvn verify`, and the performance gate as below. Every gate, and every integration test but those tagged `on-demand`, which run only when the user asks (`-P soliscode-on-demand`).

A lighter category is never offered as a merge's or a release's evidence. Integration tests are classes named `*IT`; a JUnit tag says when one runs (untagged, `@Tag("release")`, `@Tag("on-demand")`).

**The timing report.** Where the project's merge or release verify writes a timestamp on each line of its log (soliscode-parent's `build-and-test.md`, "What a child adds"), run `python3 -I "${CLAUDE_PLUGIN_ROOT}/scripts/maven_timings.py" report <that run's own log> --category <pre-merge or pre-release>` after it, show the report, and post it to the task's issue. Without timestamps, tell the user so, and post nothing.

## Performance tests

The performance gate (`mvn soliscode-performance:run`), in a project that has it, runs before a release, not before a merge (soliscode-parent#33):
- **No merge needs a performance run.** While working on a performance change, run what shows its effect, a filtered run (`-Dsoliscode.performance.include=<regex>`) or one module's, and report it.
- **A release runs the gate only where main code changed.** The release check (`mvn soliscode-performance:release-check`) keeps a module's last passing record until a path under `src/main/` changes anywhere in the repository, or one of the module's own baselines changes other than by the `baseline` goal from that run. So before a release, run the gate on the modules the check names. A new benchmark is best measured, and its baseline recorded, when it is added.

## Mutation and property tests

From the parent's release after 1.1.0 (its docs/design/reference/mutation-testing.md):
- Answer a missed mutant with a test. Leaving one out (`mutastic.yaml`, `.mutastic/ignores.yaml`, an annotation) or lowering `mutation.minimum.score` needs the user's approval, even where the tool's output suggests it.
- `@SuppressFBWarnings` and `usedDependencies`: the same.
- Pin a property test's or fuzzing find as an `.example(...)`, and fix it, before the work or a release goes on.

## Context

Recommend clearing the context (`/clear`, or a new session) in one line of the closing report; never clear it yourself. The points:
- after a task merges and its issue is closed, before the next task starts (the issue, `CLAUDE.md`, the skills and the docs carry what the next task needs);
- after a release;
- before a task in an unrelated area, even mid-session;
- when the session has been compacted and a new task is about to start;
- never in the middle of a task: its review rounds, its test runs and its merge belong to one context.

## Commits

Stage explicitly (no `git add -A`, `git commit -a` or bare `git stash`), and end the message with the `Co-Authored-By:` trailer the session gives. Never commit `.claude/settings.local.json` or `.mcp.json`.

## The Maven settings file

Never print, change or remove `~/.m2/settings.xml`: it holds credentials, and Maven reads it without being told to. The plugin's `guard-maven-settings.py` hook refuses a shell command that names it or refers to the `.m2` directory outside `repository/`; rephrase a command it refuses for another reason. Commands on `~/.m2/repository/...` pass.

## The approval hook

The plugin's `approval-flags.py` hook asks the user before a command that uses what the project's `CLAUDE.md` says needs their approval, and before an edit or a shell command that changes a performance baseline (`src/performance/baselines/`), `mutastic.yaml` or `.mutastic/ignores.yaml`. The user's answer is the approval, for that command only. Don't route around a prompt: what the hook cannot see is still under the rule.
