# The Claude Code plugin

The Claude Code assets the SolisCode libraries share: what is in the plugin, how a child turns it on and pins it to a release, how the plugin checks the pin, what stays each project's own, and how this repository works on the plugin without a release. Each part is marked **Built** or **Designed** (with the issue that builds it).

Built (#13). Until #13, soliscode-common, soliscode-quant and soliscode-test each kept a copy of the same files under `.claude/`, which had drifted: `protect-generated.py` was the same everywhere, `gitlab-task` differed only in values (the GitLab project, its ID, its labels), and soliscode-quant's `guard-maven-settings.py` and `commit-and-merge` were older and looser. A skill that drives a gate has to change with the gate, so the shared assets are versioned and released with the parent (the user's decisions on #13, 2026-11-10: a plugin from this repository, not a Maven artifact and not a sync script; pinned to each release).

## Layout

Built (#13). Two directories at the repository's root:

| Path | What |
|------|------|
| `.claude-plugin/marketplace.json` | The marketplace, listing one plugin, `soliscode`, at the relative source `./claude-plugin`. Its name is `soliscode-main` on `main` and `soliscode-0.1.N` on the tag `v0.1.N` ("Versions"). It gives the plugin no `version`: `plugin.json` is the one place a version is written |
| `claude-plugin/.claude-plugin/plugin.json` | The plugin `soliscode`: its name, description, author, licence, and on a release tag only, its `version` |
| `claude-plugin/skills/` | `proceed`, `commit-and-merge`, `gitlab-task` (with `scripts/issue_body.py`) and `codex-review` |
| `claude-plugin/agents/` | `code-reviewer` and `design-reviewer` |
| `claude-plugin/hooks/hooks.json` | The four hooks ("Hooks"), each `python3 -I "${CLAUDE_PLUGIN_ROOT}/hooks/<name>.py"` |
| `claude-plugin/review-standard.md` | The review standard every project shares: what to review against, how to report, what not to do during a review. What to read and look for in one project is that project's ("The project file") |
| `claude-plugin/rules.md` | The rules every project's `CLAUDE.md` held in common ("The shared rules") |
| `claude-plugin/tests/` | The hooks' tests (`test_hooks.py`, Python's `unittest`), run by `scripts/test-plugin.sh` ("Tests") |

Plugin skills and agents take the plugin's name as a prefix: `soliscode:proceed`, `soliscode:code-reviewer`. A skill is chosen by its description (the user says "proceed with #N", not `/proceed`), so the prefix does not change how a skill is found. Shared text that names another shared skill or agent uses the prefixed name; a project's own skills (`gates`, `release`) keep their plain names. A child removes its own copy of a shared skill in the change that turns the plugin on, so that two skills never match one request.

A plugin cannot carry `permissions`: the `deny` rules on the Maven settings file stay in each project's `.claude/settings.json`.

**Paths in a session.** `${CLAUDE_PLUGIN_ROOT}` is substituted in hook commands and in a skill's text, not in an agent's file, and a subagent does not see what the session hook adds to the context. So `codex-review`, a skill, gives each reviewer the absolute paths it needs in the brief: the plugin's `review-standard.md`, the reviewer's own brief (`agents/<name>.md`, for Codex), and the project file.

## What is shared and what is not

Built (#13).

| Asset | Where it lives | Why |
|-------|----------------|-----|
| `protect-generated.py`, `guard-maven-settings.py` | The plugin | The same in every project; soliscode-quant's older `guard-maven-settings.py` gives way to this repository's, which also refuses a command that refers to the `.m2` directory outside `repository/` |
| The approval hook, the session hook | The plugin | New (#13) |
| `proceed`, `commit-and-merge`, `gitlab-task`, `codex-review` | The plugin | They differ only in values and in the steps that name a project's documents, which they read from the project file |
| `code-reviewer`, `design-reviewer` | The plugin | Their method and output are shared; what each reads first, looks for and may run in a project comes from the project file |
| `review-standard.md` | The plugin, with each project's part in its project file | |
| The shared rules of `CLAUDE.md` | The plugin's `rules.md`, loaded by the session hook | A plugin cannot supply a `CLAUDE.md` (the user's decision on #13: a `SessionStart` hook) |
| `gates`, `release` | Each project's `.claude/skills/` | Each project builds and releases differently |
| `guide`, `guide-reviewer` | This repository's `.claude/` | Only this repository has a user guide; `guide-reviewer` reads the review standard at the plugin's path from now on |
| `.claude/settings.json`, the project file, `CLAUDE.md`, `AGENTS.md` | Each project | |

## The project file

Built (#13). Each project that turns the plugin on has `.claude/soliscode-project.md`. The shared skills and agents read their per-project values from it. It opens with front matter that `issue_body.py` reads, and has these sections, which the shared skills name:

```markdown
---
gitlab-project: soliscode/soliscode-parent
gitlab-project-id: 72688995
---
# <project>: the project file for the soliscode plugin

## Project
<What the project is, in a sentence: the reviewers' role line.>

## Labels
<The project's own labels besides the workflow:: ones, and when each is used.>

## Other projects
<The GitLab path and ID of each other SolisCode project, for a link or a blocker.>

## Decisions that are the user's
<The project's own examples, beside the shared rule.>

## Design
<What to read before a change (proceed, step 4), and where a task's design is written (step 5).>

## Implement
<How a bug is reproduced, what a change must come with, and which documents to keep in step (proceed, step 6).>

## Review focus
<For the code review and the design review: what to read first, what to look for, and the read-only commands a reviewer may run (a targeted test, an effective POM).>
```

The session hook adds the shared rules to Claude's context, and with them the project file's path and its front matter's values, not the whole file: Claude Code keeps only a short preview of a hook's context past about 10,000 characters (seen for #13, with the rules and this repository's project file at 11.7 KB), and the rules must arrive whole; a test holds the context under 9,000. A shared skill reads the file when it needs a section; a subagent reads it at the path its brief gives. A shared skill that finds no project file stops and says so. `issue_body.py` reads `gitlab-project` from it and refuses to run without one.

## The shared rules

Built (#13). `rules.md` holds what each project's `CLAUDE.md` said in the same words: the tasks (issue #N is `T-N`, the status labels), the rules (commit only when the user asks; one branch per task; ship the whole acceptance list; the title and opening paragraph say what the task is; a blocked task waits for the user; decisions that are the user's go to the user; GitLab work items are the only tracker), what is pushed (`main`, and what the project's own `release` skill says it pushes), when to recommend clearing the context, the reviews (the stand-in, then Codex once), the commit conventions, and never printing or changing the Maven settings file.

A project's `CLAUDE.md` keeps what is its own (its modules, its build, its gates, its decisions, its approval list) and says two things about the plugin: that the shared rules come from it, and that if they are not in the context (the session hook did not run, because the plugin is not installed or not loaded), Claude stops and tells the user how to load it before doing anything else. `rules.md` says that where a project's `CLAUDE.md` departs from a shared rule, `CLAUDE.md` wins; such a `CLAUDE.md` names the rule it departs from.

## Hooks

Built (#13). Each hook is a Python script run with `python3 -I`; each reads the event from standard input and never blocks on an event it cannot read.

| Hook | Event | What it does |
|------|-------|--------------|
| `protect-generated.py` | `PreToolUse`, `Edit\|Write\|MultiEdit\|NotebookEdit` | Refuses (exit 2) an edit under `target/` or `generated-(test-)sources/`, or to `.flattened-pom.xml`. As before |
| `guard-maven-settings.py` | `PreToolUse`, `Bash` | Refuses (exit 2) a command that names `.m2` and `settings`, prints the effective settings, or refers to the `.m2` directory outside `repository/`. As before |
| `approval-flags.py` | `PreToolUse`, `Bash` | Asks the user (below) |
| `session-start.py` | `SessionStart`, every source (`startup`, `resume`, `clear`, `compact`) | Checks the pin ("Versions"), and adds `rules.md` and the project file's path and values to the context, so they are there again after a compaction |

### The approval hook

Built (#13), by the user's decision on #13: `CLAUDE.md`'s list of what is never used without the user's approval in the current session becomes a hook that **asks** the user, through Claude Code's permission prompt, when a shell command uses an entry of the list. It returns `{"hookSpecificOutput": {"hookEventName": "PreToolUse", "permissionDecision": "ask", "permissionDecisionReason": "<the rule>"}}`, naming the rule; the user's answer to the prompt is the approval, for that command only. It refuses nothing itself, and `CLAUDE.md` keeps the list.

A command is checked when it runs Maven (`mvn`, `mvnw`, `./mvnw`, `mvnd`) or one of the project's scripts (`scripts/verify.sh`, `scripts/release/release.sh`), or sets a JVM options variable. The hook asks when the command has:

| In the command | The rule |
|----------------|----------|
| `-Dinvoker.skip` | never in a verify |
| `-DskipTests` or `-Djacoco.skip`, with `verify` as a goal | never in a full verify; fine in a child's install gate, which runs `install` |
| `-Djacoco.check.skip`, with `verify` as a goal | a full verify never passes it |
| `-Djacoco.minimum.coverage` | lowers the coverage gate (added to the list by the user's decision on #13) |
| `-Dcheckstyle.skip`, `-Dmaven.javadoc.skip`, `-Denforcer.skip` | never, even where the parent fixes them |
| `-Dmaven.test.skip`, `-Dmaven.test.failure.ignore`, `-Djacoco.haltOnFailure` | never |
| `-DforkCount=0`, `-DargLine`, `-Denforcer.rules`, `-Denforcer.skipRules`, `-Drules` | never (the gate guard refuses each, since #7) |
| a property that narrows a gate: `-Dcheckstyle.includes`, `-Dcheckstyle.excludes`, `-Dcheckstyle.suppressions.location`, `-Dcheckstyle.suppression.expression`, `-Dcheckstyle.violation.ignore`, `-Dlicense.includedTypes`, `-Dlicense.missingLicensesFileArtifact`, `-DexcludePackageNames`, `-Dmaven.javadoc.skippedModules` | never |
| a gate's profile deactivated: `-P` or `--activate-profiles` with `!` or `-` before `error-prone`, `checkstyle-main`, `checkstyle-test`, `coverage`, `license-main` or `license-test` | never |
| an ErrorProne option that turns a check off or demotes it: `-XepAllErrorsAsWarnings`, `-XepDisableAllChecks`, `-Xep:<Check>:WARN` or `:OFF` | never |
| `MAVEN_OPTS`, `JAVA_TOOL_OPTIONS`, `_JAVA_OPTIONS` or `JDK_JAVA_OPTIONS` set, in the command, to a value with `-D`; `MAVEN_ARGS` set | never (`verify.sh` and `release.sh` refuse one) |

A continued line (`\` at a line's end) is joined first. The command is then split into parts on lines, `;`, `&&`, `||`, `|`, `$(`, backticks and parentheses, so each part, a subshell's included, is checked on its own, and each part into words with `shlex`; a part that does not split is matched as written. A command handed to `bash -c`, `sh -c` or `zsh -c` is checked as well. A property is `-D<name>`, `-D <name>` or `--define <name>`, followed by `=` or the end of the word, so `-DskipTestsFoo` is not `-DskipTests`; a goal is a word of the same part. A `-P` value is split on commas, with or without a space after `-P` (`-P'!coverage'`, `-Pfoo,!coverage`), and an optional profile's `?` is ignored (`!?coverage`). `forkCount` asks when its value, unquoted, is `0`, `0.0` or `0C`. What is in a POM (a gate's plugin configured in a child, a `system`-scope dependency, an execution of a gate's id) is not a command: the gate guard refuses it in the build (since #7), and a review refuses the rest. A false prompt costs the user a click; a missed one is what the list is there to prevent, so where the hook cannot tell (a command built from a variable, say), the rule in `CLAUDE.md` still holds.

## Versions, the pin and the check

Built (#13).

**One tag for all three.** A release's tag, `v0.1.N`, covers the parent POM, soliscode-build-tools and the plugin. On the tag, `plugin.json` says `"version": "0.1.N"`, and the marketplace is named `soliscode-0.1.N`. On `main`, `plugin.json` has no `version`, so the plugin is `0.1-SNAPSHOT`, and the marketplace is `soliscode-main`. A plugin without a version is known to Claude Code by its commit, so a child that follows `main` gets each commit with an update, where a fixed version string would keep it on the copy it first installed.

**A marketplace name per release.** Claude Code keeps one copy of a marketplace per user, by name, wherever the projects that name it are. Two projects that named one marketplace `soliscode` at different tags would share that copy, and whichever was installed or updated last would decide the other's version. With a name per release, a project on `0.1.8` and one on `0.1.9` name two marketplaces, each a copy at its own tag.

**A child pins the marketplace** in its checked-in `.claude/settings.json`, and enables the plugin:

```json
{
  "extraKnownMarketplaces": {
    "soliscode-0.1.N": {
      "source": {"source": "git", "url": "https://gitlab.com/soliscode/soliscode-parent.git", "ref": "v0.1.N"}
    }
  },
  "enabledPlugins": {"soliscode@soliscode-0.1.N": true}
}
```

A child on `0.1-SNAPSHOT` names `soliscode-main` at `ref` `main`. The release appears in four places, the `<parent>` version, the marketplace's name, its `ref` and the enabled plugin, and the child changes all four in the same commit. Claude Code reads a repository's `.claude/settings.json` once the folder is trusted, but enabling a plugin there does not install it: each person installs it once per release, with the two commands below.

**Checked for #13**, with Claude Code 2.1.322 and a copy of the layout served over HTTP from the scratchpad, each in a configuration directory of its own:
- `claude plugin marketplace add <url>#<tag>` records a `git` source with a `ref` (`{"source": "git", "url": …, "ref": "v0.1.1"}`), and the plugin, at its relative source, comes from that tag.
- Adding the same marketplace name again at another tag changes nothing ("already on disk"), and a project-scope install then takes the version of the copy already there: two projects at different tags under one name both got `0.1.1`.
- With a name per release (`soliscode-0.1.3`, `soliscode-0.1.4`), two projects install side by side, each its own version, each recorded with its project's path.

Checked at the release of 0.1.8, against GitLab, which serves the repository publicly since then: the two commands below, at `v0.1.8`, install the plugin `0.1.8` in a trial library, and its session hook matches a library on `0.1.8` and reports one whose `<parent>` is `0.1.7`. Not checked: that a session registers a marketplace declared in a project's settings by itself, which Claude Code's documentation says it does once the folder is trusted. The commands below work either way.

**The commands** that move a person's install to the pinned release, from the child's root, then a restart:

```bash
claude plugin marketplace add https://gitlab.com/soliscode/soliscode-parent.git#v0.1.N
claude plugin install soliscode@soliscode-0.1.N --scope project
```

They change nothing for another project. The install of the release before stays recorded, and is no longer enabled, since the child's settings no longer name it; `claude plugin uninstall soliscode@soliscode-0.1.<old> --scope project` removes it, and `claude plugin marketplace remove soliscode-0.1.<old>` removes the old marketplace's copy once no project on the machine names it.

**The check.** At session start, `session-start.py` compares the version the project builds with and the plugin's version:
- The project's version is read from `pom.xml` at `$CLAUDE_PROJECT_DIR`: the `<parent>` version where the parent is `com.soliscode:soliscode-parent`. A project with no `pom.xml`, or another parent, is not checked.
- The plugin's version is `plugin.json`'s `version` at `${CLAUDE_PLUGIN_ROOT}`, or `0.1-SNAPSHOT` without one.
- It also reads the child's `.claude/settings.json` and `AGENTS.md`: the enabled plugin and the marketplace must be `soliscode-<the parent version>` (`soliscode-main` for `0.1-SNAPSHOT`), a `git` source at this repository's URL with the `ref` `v<the parent version>` (`main`), and a path in `AGENTS.md` under `plugins/marketplaces/` must name the same marketplace. Settings it cannot read (not JSON, or a value of the wrong type) are a mismatch, never a crash: the rules are added to the context either way.
- On a mismatch, the hook adds to the context, ahead of the rules, an instruction to tell the user and do nothing else until the pin is fixed, and shows the user a message (`systemMessage`): what differs, what to set, and the two commands above.
- In this repository, whose own coordinates are `com.soliscode:soliscode-parent`, the versions are not compared (a checkout of a release tag has `revision` `0.1-SNAPSHOT` and a plugin at `0.1.N`). It checks instead that the plugin was loaded from the working copy (`${CLAUDE_PLUGIN_ROOT}` is `claude-plugin/` under `$CLAUDE_PROJECT_DIR`), and otherwise says to restart with `claude --plugin-dir claude-plugin`.

## What a child adds to use the plugin

Built (#13), for the task in each child's project that moves it onto the plugin. The first release with the plugin is `0.1.8`; a child on an earlier parent moves its `<parent>` first, and takes what each release since says ([`RELEASES.md`](../../../RELEASES.md)). The child:
1. Adds to `.claude/settings.json` the marketplace and the enabled plugin ("Versions"), and removes its `hooks` block: the hooks it names are the plugin's now, and a block left in place runs a missing script, whose exit 2 refuses every edit and command.
2. Removes its copies: `.claude/hooks/protect-generated.py` and `guard-maven-settings.py`, `.claude/review-standard.md`, `.claude/agents/code-reviewer.md` and `design-reviewer.md`, and `.claude/skills/proceed`, `commit-and-merge`, `gitlab-task` and `codex-review`. It keeps its `gates` and `release` skills and its `deny` rules.
3. Adds `.claude/soliscode-project.md` ("The project file"), with what its removed copies held of its own: the GitLab values and labels, the documents to read, the review focus.
4. Trims its `CLAUDE.md` to what is its own, with the two lines about the plugin ("The shared rules").
5. Points its `AGENTS.md` at the plugin's copy: `~/.claude/plugins/marketplaces/soliscode-0.1.N/claude-plugin/` (`review-standard.md`, `rules.md`, `agents/`), and at `.claude/soliscode-project.md`.
6. Has each person run the two commands once ("Versions").

The user guide's page on the plugin walks through these; [build-and-test.md](build-and-test.md), "What a child adds", lists what a child adds for the build, and links here for Claude Code.

## This repository's own copy

Built (#13). This repository works on the plugin from its working copy, so that a task that changes a gate and the skill that drives it tests both without a release:
- Claude Code is started from the root with `claude --plugin-dir claude-plugin`, which loads the plugin in place, for the session only; `/reload-plugins` picks up an edit without a restart. A directory marketplace would not do: Claude Code copies a plugin installed from one into its cache, by version, so an edit would not show until the next install (seen for #13).
- `.claude/settings.json` declares no marketplace and enables no plugin, so a released plugin is not loaded beside the working copy. It keeps the `deny` rules, and wires the two refusing hooks itself, from the working copy (`$CLAUDE_PROJECT_DIR/claude-plugin/hooks/protect-generated.py` and `guard-maven-settings.py`), so a session started without `--plugin-dir` still refuses those edits and commands; under `--plugin-dir` each runs twice, which refuses the same calls. It has one hook of its own, `.claude/hooks/plugin-dir.py`, at `SessionStart`, which adds a line to the context: the shared skills, the approval hook and the shared rules come from `claude-plugin/`, loaded with `--plugin-dir`; if no `soliscode:` skill is available, stop and tell the user to restart that way. It can only advise: a `SessionStart` hook cannot refuse a session.
- The copies under `.claude/` of the shared assets are removed, the same files a child removes. What stays: `.claude/skills/gates`, `release` and `guide`, `.claude/agents/guide-reviewer.md`, `.claude/hooks/plugin-dir.py` and `.claude/soliscode-project.md`.
- `AGENTS.md` points Codex at `claude-plugin/review-standard.md`, `claude-plugin/rules.md`, `claude-plugin/agents/` and the project file.
- `CLAUDE.md` says that `main` and the release tags are pushed here.

## Releases

Built (#13). `scripts/release/release.sh` releases the plugin with the parent:
1. Before it builds, it refuses a `plugin.json` that has a `version`, and a `marketplace.json` whose name is not `soliscode-main` or which gives the plugin a version.
2. After the install, it writes `"version": "0.1.N"` into `plugin.json` and the name `soliscode-0.1.N` into `marketplace.json`, and runs `scripts/test-plugin.sh` on them, which validates both with no warning allowed and refuses a marketplace name that does not agree with the plugin's version. It refuses a release whose versions differ: `plugin.json`'s version, the marketplace's name, and the version of the parent POM it installed (`.flattened-pom.xml`) must all be `0.1.N`. It commits both with the `RELEASES.md` entry, as `Release 0.1.N`, and tags that commit `v0.1.N`. The trap that restores `RELEASES.md` on a failure restores the two manifests too.
3. It commits the two manifests again as they were on `main`, as `Start 0.1-SNAPSHOT after 0.1.N`, so `main` goes on as `0.1-SNAPSHOT`.
4. It pushes the tag, `git push origin refs/tags/v0.1.N`, so that a child can fetch the plugin at it. The tag is pushed alone: GitLab then holds a tag on the two commits `main` has not pushed yet, which reach it with the push of `main` that the `release` skill makes after the guide's commit. The pre-push hook checks only `main`; both commits passed the pre-commit hook.

A failure after the tag (the second commit, or the push) leaves the tag in place, and a re-run refuses it ("the tag exists already"); the script prints the command for the step that failed, as it does for a failed tag.

Before 1.0.0 a release stays local for the Maven artifacts, installed into `~/.m2`, and only its tag is pushed; from 1.0.0 a release also deploys the artifacts to a remote repository, which is not set up yet (the user's decision on #13).

## Tests

Built (#13). `scripts/test-plugin.sh` runs `claude plugin validate --strict --json` on the marketplace and on the plugin, and `scripts/lib/check_plugin_validation.py` fails it on any error or warning, in the manifest or in a component the validator read (a skill, an agent, `hooks.json`: the result's `contents`), but one: on `main`, where the plugin has no version on purpose, the validator's warning that it has none. It checks that the marketplace lists the plugin once, at `./claude-plugin`, without a version, and is named for the plugin's version (`soliscode-main` without one). Then it runs the hooks' tests, `python3 -I -B -m unittest discover -s claude-plugin/tests` (`-B`, so that no `__pycache__` changes the working copy, which the verify's record is keyed by; `.gitignore` excludes `__pycache__/` too). The tests feed each hook the events it sees:
- the approval hook: a command for each row of its table that must ask, and near misses that must not (`-DskipTests` with `install`, `-DskipTestsFoo`, `-P error-prone`, a command that runs no Maven);
- the session hook: a child on the plugin's release; one on another release; one on `0.1-SNAPSHOT` with a released plugin; one on a release with the plugin from `main`; one whose settings or `AGENTS.md` name another release; one with no `pom.xml`; and this repository, with the plugin from the working copy and from elsewhere;
- the cases the two refusing hooks were written for;
- the validation checker, on results with a broken `hooks.json` and a component's warning;
- each skill and agent's front matter (its `name` and `description`), which the validator does not check, and that `hooks.json` names each hook and each exists.

`scripts/verify.sh` runs `scripts/test-plugin.sh` before Maven, so a full verify, and the record a release needs, includes the plugin. The full verify needs `claude` on the `PATH`, beside Java 25 and Maven 3.9.
