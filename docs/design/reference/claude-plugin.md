# The Claude Code plugin

The Claude Code assets the SolisCode libraries share: what is in the plugin, how a child turns it on and pins it to a release, how the plugin checks the pin, what stays each project's own, and how this repository works on the plugin without a release. Each part is marked **Built** or **Designed** (with the issue that builds it).

Built (#13). Until #13, soliscode-common, soliscode-quant and soliscode-test each kept a copy of the same files under `.claude/`, which had drifted: `protect-generated.py` was the same everywhere, `gitlab-task` differed only in values (the GitLab project, its ID, its labels), and soliscode-quant's `guard-maven-settings.py` and `commit-and-merge` were older and looser. A skill that drives a gate has to change with the gate, so the shared assets are versioned and released with the parent (the user's decisions on #13, 2026-11-10: a plugin from this repository, not a Maven artifact and not a sync script; pinned to each release).

## Layout

Built (#13). Two directories at the repository's root:

| Path | What |
|------|------|
| `.claude-plugin/marketplace.json` | The marketplace, listing one plugin, `soliscode`, at the relative source `./claude-plugin`. Its name is `soliscode-main` on `main` and `soliscode-X.Y.Z` on the tag `vX.Y.Z` ("Versions"). It gives the plugin no `version`: `plugin.json` is the one place a version is written |
| `claude-plugin/.claude-plugin/plugin.json` | The plugin `soliscode`: its name, description, author, licence, and on a release tag only, its `version` |
| `claude-plugin/skills/` | `proceed`, `commit-and-merge` (with `scripts/check_cla.py`, the CLA check before the squash, #32), `github-task` (with `scripts/issue_body.py`; `gitlab-task` until #45), `codex-review` and, since #34, `docs`, which applies soliscode-parent's documentation templates in a library and sets up its Javadoc on Pages ([documentation.md](documentation.md), section 2.4) |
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
| `proceed`, `commit-and-merge`, `github-task`, `codex-review` | The plugin | They differ only in values and in the steps that name a project's documents, which they read from the project file |
| `code-reviewer`, `design-reviewer` | The plugin | Their method and output are shared; what each reads first, looks for and may run in a project comes from the project file |
| `review-standard.md` | The plugin, with each project's part in its project file | |
| The shared rules of `CLAUDE.md` | The plugin's `rules.md`, loaded by the session hook | A plugin cannot supply a `CLAUDE.md` (the user's decision on #13: a `SessionStart` hook) |
| `docs` (#34) | The plugin | The same in every library; it fetches the templates from soliscode-parent at the tag of the child's parent version, not from the plugin's directory, which a marketplace may cache without them |
| `gates`, `release` | Each project's `.claude/skills/` | Each project builds and releases differently |
| `guide`, `guide-reviewer` | This repository's `.claude/` | Only this repository has a user guide; `guide-reviewer` reads the review standard at the plugin's path from now on |
| `.claude/settings.json`, the project file, `CLAUDE.md`, `AGENTS.md` | Each project | |

## The project file

Built (#13). Each project that turns the plugin on has `.claude/soliscode-project.md`. The shared skills and agents read their per-project values from it. It opens with front matter that `issue_body.py` reads, and has these sections, which the shared skills name:

```markdown
---
github-repo: soliscode/soliscode-parent
---
# <project>: the project file for the soliscode plugin

## Project
<What the project is, in a sentence: the reviewers' role line.>

## Labels
<The project's own labels besides the workflow:: ones, and when each is used.>

## Other projects
<The GitHub repository (`owner/name`) of each other SolisCode project, for a blocker.>

## Decisions that are the user's
<The project's own examples, beside the shared rule.>

## Design
<What to read before a change (proceed, step 4), and where a task's design is written (step 5).>

## Implement
<How a bug is reproduced, what a change must come with, and which documents to keep in step (proceed, step 6).>

## Review focus
<For the code review and the design review: what to read first, what to look for, and the read-only commands a reviewer may run (a targeted test, an effective POM).>
```

The session hook adds the shared rules to Claude's context, and with them the project file's path and its front matter's values, not the whole file: Claude Code keeps only a short preview of a hook's context past about 10,000 characters (seen for #13, with the rules and this repository's project file at 11.7 KB), and the rules must arrive whole; a test holds the context under 9,000. A shared skill reads the file when it needs a section; a subagent reads it at the path its brief gives. A shared skill that finds no project file stops and says so. `issue_body.py` reads `github-repo` from it and refuses to run without one. Built (#45): `github-repo` (`owner/name`) replaced `gitlab-project` and `gitlab-project-id`, since GitHub's APIs take the repository's name ([github.md](github.md), section 1).

## The shared rules

Built (#13). `rules.md` holds what each project's `CLAUDE.md` said in the same words: the tasks (issue #N is `T-N`, the status labels), the rules (commit only when the user asks; one branch per task; ship the whole acceptance list; the title and opening paragraph say what the task is; a blocked task waits for the user; decisions that are the user's go to the user; GitHub issues are the only tracker), what is pushed (`main`, and what the project's own `release` skill says it pushes), when to recommend clearing the context, the reviews (the stand-in, then Codex once), the commit conventions, never printing or changing the Maven settings file, and, since #33, when performance tests run (before a release, not a merge, and only where main code changed: D-23, design.md section 12.8).

A project's `CLAUDE.md` keeps what is its own (its modules, its build, its gates, its decisions, its approval list) and says two things about the plugin: that the shared rules come from it, and that if they are not in the context (the session hook did not run, because the plugin is not installed or not loaded), Claude stops and tells the user how to load it before doing anything else. `rules.md` says that where a project's `CLAUDE.md` departs from a shared rule, `CLAUDE.md` wins; such a `CLAUDE.md` names the rule it departs from.

## Hooks

Built (#13). Each hook is a Python script run with `python3 -I`; each reads the event from standard input and never blocks on an event it cannot read.

| Hook | Event | What it does |
|------|-------|--------------|
| `protect-generated.py` | `PreToolUse`, `Edit\|Write\|MultiEdit\|NotebookEdit` | Refuses (exit 2) an edit under `target/` or `generated-(test-)sources/`, or to `.flattened-pom.xml`. As before |
| `guard-maven-settings.py` | `PreToolUse`, `Bash` | Refuses (exit 2) a command that names `.m2` and `settings`, prints the effective settings, or refers to the `.m2` directory outside `repository/`. As before |
| `approval-flags.py` | `PreToolUse`, `Bash`; since #30 also `Edit\|Write\|MultiEdit\|NotebookEdit` | Asks the user (below) |
| `session-start.py` | `SessionStart`, every source (`startup`, `resume`, `clear`, `compact`) | Checks the pin ("Versions"), and adds `rules.md` and the project file's path and values to the context, so they are there again after a compaction |

### The approval hook

Built (#13), by the user's decision on #13: `CLAUDE.md`'s list of what is never used without the user's approval in the current session becomes a hook that **asks** the user, through Claude Code's permission prompt, when a shell command uses an entry of the list. It returns `{"hookSpecificOutput": {"hookEventName": "PreToolUse", "permissionDecision": "ask", "permissionDecisionReason": "<the rule>"}}`, naming the rule; the user's answer to the prompt is the approval, for that command only. It refuses nothing itself, and `CLAUDE.md` keeps the list.

A command is checked when it runs Maven (`mvn`, `mvnw`, `./mvnw`, `mvnd`) or one of the project's scripts (`scripts/verify.sh`, `scripts/release/release.sh`), or sets a JVM options variable, and, since #30, any command that writes under `src/performance/baselines` (below); and since #48 any that writes to `mutastic.yaml` or `.mutastic/ignores.yaml`, or runs the command `mutastic`; since #52 any that writes to `osv-scanner.toml`, `.gitleaks.toml` or `.gitleaksignore`; and since #45 one that runs `deploy.sh`. The hook asks when the command has:

| In the command | The rule |
|----------------|----------|
| `-Dinvoker.skip` | never in a verify |
| `-DskipTests`, `-Dmaven.test.skip.exec` (#35) or `-Djacoco.skip`, with `verify` as a goal | never in a full verify; fine in a child's install gate, which runs `install` |
| `-Djacoco.check.skip`, with `verify` as a goal | a full verify never passes it |
| `-DskipITs`, with `verify` as a goal, and `-P '!soliscode-integration-test'` | skip the integration tests: never in a merge's or a release's verify (#43, the user's decision; [categories.md](categories.md), section 3) |
| `-Djacoco.minimum.coverage` | lowers the coverage gate (added to the list by the user's decision on #13) |
| `-Dcheckstyle.skip`, `-Dmaven.javadoc.skip`, `-Denforcer.skip` | never, even where the parent fixes them |
| `-Dmaven.test.skip`, `-Dmaven.test.failure.ignore`, `-Djacoco.haltOnFailure` | never |
| `-DforkCount=0`, `-DargLine`, `-Denforcer.rules`, `-Denforcer.skipRules`, `-Drules` | never (the gate guard refuses each, since #7) |
| a property that narrows a gate: `-Dcheckstyle.includes`, `-Dcheckstyle.excludes`, `-Dcheckstyle.suppressions.location`, `-Dcheckstyle.suppression.expression`, `-Dcheckstyle.violation.ignore`, `-Dlicense.includedTypes`, `-Dlicense.missingLicensesFileArtifact`, `-DexcludePackageNames`, `-Dmaven.javadoc.skippedModules` | never |
| a gate's profile deactivated: `-P` or `--activate-profiles` with `!` or `-` before `error-prone`, `checkstyle-main`, `checkstyle-test`, `coverage`, `license-main`, `license-test`, since #17 `architecture`, since #30 `performance`, since #48 `mutation`, since #50 `spotbugs`, or since #51 `api-compatibility` | never |
| `-Dmutation.minimum.score`, `-Dsoliscode.mutation.base`, `-Dmutastic.skip`, `.testsFrom`, `.jdk`, `.failOnNew`, `.suite`, `.operators` or `.excludeTests` (since #48); `-Dmutastic.threshold` or `.since` without `-P soliscode-iterate` | skips, narrows or lowers the mutation gate ([mutation-testing.md](mutation-testing.md), section 3) |
| a property whose name starts `spotbugs.` or `mdep.analyze.`, and `-DfailOnWarning`, `-DignoreNonCompile`, `-DignoreUnusedRuntime` (since #50) | never, even where the parent fixes them: skips or narrows the bug pattern gate or the dependency analysis ([bug-patterns-and-dependencies.md](bug-patterns-and-dependencies.md), section 4) |
| a property whose name starts `japicmp.`, `-Dsoliscode.api.unreleased`, `-Dsoliscode.api.baseline`; `-Dcompare.fail`; `-Dcyclonedx.skip` (since #51) | skips or narrows the API compatibility gate, or changes the release it compares with; lets a release whose second build differs pass; leaves the SBOM out of a deploy ([api-compatibility-and-releases.md](api-compatibility-and-releases.md), section 6) |
| Mutastic's `ignore`, as the Maven goal or the command, but a proposal (`propose`) that is not accepted with it (since #48) | leaves a mutant out of the mutation gate |
| a write to `mutastic.yaml` or `.mutastic/ignores.yaml` (since #48), by a writer of the list below, in any command | leaves a test or a mutant out of it |
| a write to `osv-scanner.toml`, `.gitleaks.toml` or `.gitleaksignore` (since #52), by a writer of the list below, in any command | accepts a known vulnerability or a secret ([script-checks.md](script-checks.md), section 6). The script checks have no flag that skips one |
| `deploy.sh`, a dry run included, by its path or through a shell, `.` or `source`; Maven with `-P soliscode-publish` and `deploy`, or with the goal `central-publishing:publish` (since #45) | uploads a release to the Maven Central Portal ([maven-central.md](maven-central.md), section 6) |
| the performance gate's `baseline` goal (since #30): `soliscode-performance:baseline`, or `com.soliscode:soliscode-performance-maven-plugin[:<version>]:baseline`, each with or without `@<id>` | a baseline is recorded, updated, accepted or removed only with the user's approval |
| a write to a path naming `src/performance/baselines` (since #30), by a writer of the list below, in any command | a baseline changed by other means |
| an ErrorProne option that turns a check off or demotes it: `-XepAllErrorsAsWarnings`, `-XepDisableAllChecks`, `-Xep:<Check>:WARN` or `:OFF` | never |
| `MAVEN_OPTS`, `JAVA_TOOL_OPTIONS`, `_JAVA_OPTIONS` or `JDK_JAVA_OPTIONS` set, in the command, to a value with `-D`; `MAVEN_ARGS` set | never (`verify.sh` and `release.sh` refuse one) |

Since #30 the hook also reads an edit (`Edit`, `Write`, `MultiEdit`, `NotebookEdit`), by the event's `tool_name`, and asks when its `file_path` or `notebook_path` has a part `src/performance/baselines/`, in any case: a baseline of the performance gate ([design.md](../performance/design.md), sections 7.3 and 12.7). It asks for this project's child projects' baselines too, which need no approval; a false prompt costs a click. Since #48 it asks in the same way before an edit of, or a shell command that writes to, `mutastic.yaml` or `.mutastic/ignores.yaml`, the files that leave a test or a mutant out of the mutation gate; and since #52 before one of the three files that accept a vulnerability or a secret. On the shell, in any command, Maven or not, a part asks when it writes to a path naming `src/performance/baselines` (in any case): its program (past `NAME=value` words, a leading redirection and the wrappers `sudo`, `env`, `command`, `builtin`, `exec`, `nohup`, `time`, `nice`, `timeout`, since #46 `caffeinate`, `noglob`, `nocorrect` and the shell's keywords such as `if` and `do`, with their options and an option's argument, by its base name) `rm`, `rmdir`, `mv`, `cp`, `ln`, `tee`, `touch`, `truncate`, `dd`, `install`, `rsync`, `unlink`, `xargs`, `parallel`, or `sed` or `perl` with an `i` in a short-option group or `--in-place`; `git` (past its options and `-C`/`-c` values) `rm`, `mv`, `checkout`, `restore`, `reset`, `stash`, `clean` or `apply`; `find` with `-delete`, `-exec`, `-execdir`, `-ok` or `-okdir`; a redirection (`>`, `>>`, `N>`, `&>`, `>|`, attached or not) whose target names it; a writer's command substitution counted as its own words; or `xargs`, `parallel` or a shell after a part of its pipeline that names it. A writer asks when any of its words names the directory, so `cp` of a baseline out of it asks too. Readers, `2>/dev/null` and the lines of a commit message pass, unless such a line itself reads as a writer (one of the hook's two splits, below, takes lines without regard to quotes); a command that changes a baseline without naming the directory is not seen, nor a redirection whose quoted target holds a separator (`> "$(cd a && pwd)/.gitleaksignore"`) (design.md, 12.7), and `CLAUDE.md`'s rule holds for each.

A continued line (`\` at a line's end) is joined first. The command is then split into parts on lines, `;`, `&&`, `||`, `|`, `$(`, backticks and parentheses, so each part, a subshell's included, is checked on its own, and each part into words with `shlex`; a part that does not split is matched as written. Since #46 it is also split a second way, by the shell's quoting (below). A command handed to `bash -c`, `sh -c`, `zsh -c` or, since #46, `dash -c`, since #46 past other options too (`-o pipefail -c`), is checked as well. A property is `-D<name>`, `-D <name>` or `--define <name>`, followed by `=` or the end of the word, so `-DskipTestsFoo` is not `-DskipTests`; a goal is a word of the same part. A `-P` value is split on commas, with or without a space after `-P` (`-P'!coverage'`, `-Pfoo,!coverage`), and an optional profile's `?` is ignored (`!?coverage`). `forkCount` asks when its value, unquoted, is `0`, `0.0` or `0C`. What is in a POM (a gate's plugin configured in a child, a `system`-scope dependency, an execution of a gate's id) is not a command: the gate guard refuses it in the build (since #7), and a review refuses the rest. A false prompt costs the user a click; a missed one is what the list is there to prevent, so where the hook cannot tell (a command built from a variable, say), the rule in `CLAUDE.md` still holds.

**What may come before a command** (Built, #46). The split above knows no quotes: `X="$(a b)" scripts/release/deploy.sh X.Y.Z` became `X="`, `a b` and `" scripts/release/deploy.sh X.Y.Z`, whose program could not be told, so the hook let a deploy through. Skipping the stray quote would be no fix, since `cat "$(a b)" scripts/release/deploy.sh` leaves the same rest. So the hook also splits the command as the shell does:

- A separator inside quotes ends nothing. A substitution (`$(…)`, backticks, `<(…)`), quoted or not, is one piece of the word it stands in, and what it runs is checked as a command of its own. `${…}`, `$'…'`, `\`, comments and the patterns of a `case` are read as the shell reads them, and a single `&` ends a command.
- A here-document is read as a text of its own, since a shell may run it, so an apostrophe there hides nothing after it. Each line of the command is also split on its own.
- A command is checked by both splits, and asks if either finds a reason. So no command that runs what it asked about stops asking since #46, and the commands a quoted text holds are still read. The second split leaves redirections out, attached to a word or not, so that `X="$(a b)"< /dev/null` hides no program and `verify>/tmp/log` no goal; a file it reads from is still seen (`X="$(a b)" bash < scripts/release/deploy.sh`); what a redirection writes to is the first split's to check, whatever comes before it, since a `>` in a quoted message would look like one.

| Before the command | Example |
|--------------------|---------|
| an assignment, unquoted or in single or double quotes, whatever the value holds | `X=1`, `X='a; b'`, `X="a b"`, `X+=1` |
| one with a command substitution, quoted or not, nested or in backticks | `X=$(a b)`, `X="$(a "$(b)" \| c)"` |
| several, on one line or continued with `\` | `X="$(a)" Y=2` |
| any of these through `env`, by any path and with its options, but `-S` | `env -u Z X="$(a b)"` |
| any of these after a wrapper or a shell keyword | `caffeinate -i env X="$(a b)"`, `if X="$(a b)"` |
| any of these after `cd x &&`, another command, or in `bash -c '…'` | `bash -c 'X="$(a b)" …'` |

These hold for every rule that depends on the program: `deploy.sh`, the command `mutastic`, and the writers of a protected file. The rules for Maven and the project's scripts look for their name anywhere in a part, so they already asked after a quoted substitution; but a substitution between a flag and the goal (`mvn -P soliscode-publish -Dx="$(a b)" deploy`) put the two in different parts, and is seen since #46. Not seen, as before, among others: a program named by a variable, run by `eval`, `xargs` or `env -S '…'`, after a wrapper the hook does not know (`arch`, `coproc`), on the line after a comment that ends in `\`, after one of zsh's own redirections (`>!`, `&>|`), or in a substitution after an apostrophe in an unquoted here-document; nor a protected file's name piped to `xargs`, `parallel` or a shell that comes after an assignment whose substitution holds a pipe of its own (`echo .gitleaksignore | X="$(a | b)" xargs rm`), since the check of a pipeline splits at every `|`; `CLAUDE.md`'s rule holds for each.

## Versions, the pin and the check

Built (#13).

**One tag for all three.** A release's tag, `vX.Y.Z`, covers the parent POM, soliscode-build-tools and the plugin. On the tag, `plugin.json` says `"version": "X.Y.Z"`, and the marketplace is named `soliscode-X.Y.Z`. On `main`, `plugin.json` has no `version`, so the plugin is `1.2-SNAPSHOT`, and the marketplace is `soliscode-main`. A plugin without a version is known to Claude Code by its commit, so a child that follows `main` gets each commit with an update, where a fixed version string would keep it on the copy it first installed.

**A marketplace name per release.** Claude Code keeps one copy of a marketplace per user, by name, wherever the projects that name it are. Two projects that named one marketplace `soliscode` at different tags would share that copy, and whichever was installed or updated last would decide the other's version. With a name per release, a project on `1.1.0` and one on `1.2.0` name two marketplaces, each a copy at its own tag.

**A child pins the marketplace** in its checked-in `.claude/settings.json`, and enables the plugin:

```json
{
  "extraKnownMarketplaces": {
    "soliscode-X.Y.Z": {
      "source": {"source": "git", "url": "https://github.com/soliscode/soliscode-parent.git", "ref": "vX.Y.Z"}
    }
  },
  "enabledPlugins": {"soliscode@soliscode-X.Y.Z": true}
}
```

A child on `1.2-SNAPSHOT` names `soliscode-main` at `ref` `main`. Since #45 the URL is GitHub's, `https://github.com/soliscode/soliscode-parent.git`, which the session hook checks; a child on a release before 1.1.0 keeps the GitLab URL it has (`https://gitlab.com/soliscode/soliscode-parent.git`, whose tags stay there), and moves to GitHub's with its move to 1.1.0 or later ([github.md](github.md), section 1). The release appears in four places, the `<parent>` version, the marketplace's name, its `ref` and the enabled plugin, and the child changes all four in the same commit. Claude Code reads a repository's `.claude/settings.json` once the folder is trusted, but enabling a plugin there does not install it: each person installs it once per release, with the two commands below.

**Checked for #13**, with Claude Code 2.1.322 and a copy of the layout served over HTTP from the scratchpad, each in a configuration directory of its own:

- `claude plugin marketplace add <url>#<tag>` records a `git` source with a `ref` (`{"source": "git", "url": …, "ref": "v0.1.1"}`), and the plugin, at its relative source, comes from that tag.
- Adding the same marketplace name again at another tag changes nothing ("already on disk"), and a project-scope install then takes the version of the copy already there: two projects at different tags under one name both got `0.1.1`.
- With a name per release (`soliscode-0.1.3`, `soliscode-0.1.4`), two projects install side by side, each its own version, each recorded with its project's path.

Checked at the release of 0.1.8, against GitLab, which serves the repository publicly since then: the two commands below, at `v0.1.8`, install the plugin `0.1.8` in a trial library, and its session hook matches a library on `0.1.8` and reports one whose `<parent>` is `0.1.7`. Not checked: that a session registers a marketplace declared in a project's settings by itself, which Claude Code's documentation says it does once the folder is trusted. The commands below work either way.

**The commands** that move a person's install to the pinned release, from the child's root, then a restart:

```bash
claude plugin marketplace add https://github.com/soliscode/soliscode-parent.git#vX.Y.Z
claude plugin install soliscode@soliscode-X.Y.Z --scope project
```

They change nothing for another project. The install of the release before stays recorded, and is no longer enabled, since the child's settings no longer name it; `claude plugin uninstall soliscode@soliscode-<old release> --scope project` removes it, and `claude plugin marketplace remove soliscode-<old release>` removes the old marketplace's copy once no project on the machine names it.

**The check.** At session start, `session-start.py` compares the version the project builds with and the plugin's version:

- The project's version is read from `pom.xml` at `$CLAUDE_PROJECT_DIR`: the `<parent>` version where the parent is `com.soliscode:soliscode-parent`. A project with no `pom.xml`, or another parent, is not checked.
- The plugin's version is `plugin.json`'s `version` at `${CLAUDE_PLUGIN_ROOT}`, or `1.2-SNAPSHOT` without one: the constant `SNAPSHOT`, which a test holds to the root POM's `revision` (#55; [maven-central.md](maven-central.md), section 5).
- Since #55, a child on another snapshot than `SNAPSHOT` pins `soliscode-main` at `main` all the same, and gets a message of its own: on an older one, to set its `<parent>` version to `SNAPSHOT`, since nothing updates the old one; on a newer one, that the plugin is what is behind, and how to update it.
- It also reads the child's `.claude/settings.json` and `AGENTS.md`: the enabled plugin and the marketplace must be `soliscode-<the parent version>` (`soliscode-main` for `1.2-SNAPSHOT`), a `git` source at this repository's URL with the `ref` `v<the parent version>` (`main`), and a path in `AGENTS.md` under `plugins/marketplaces/` must name the same marketplace. Settings it cannot read (not JSON, or a value of the wrong type) are a mismatch, never a crash: the rules are added to the context either way.
- On a mismatch, the hook adds to the context, ahead of the rules, an instruction to tell the user and do nothing else until the pin is fixed, and shows the user a message (`systemMessage`): what differs, what to set, and the two commands above.
- In this repository, whose own coordinates are `com.soliscode:soliscode-parent`, the versions are not compared (a checkout of a release tag has `revision` `1.2-SNAPSHOT` and a plugin at `X.Y.Z`). It checks instead that the plugin was loaded from the working copy (`${CLAUDE_PLUGIN_ROOT}` is `claude-plugin/` under `$CLAUDE_PROJECT_DIR`), which both supported loads give ("This repository's own copy"), and otherwise says to restart with `claude --plugin-dir claude-plugin`. Since #14 the message names the version and directory it got (a release's copy, another clone, or the clone a worktree was made from), both ways to load the working copy, and the release to disable; and in a child, a plugin loaded from a soliscode-parent working copy is a mismatch ("The desktop app").

## What a child adds to use the plugin

Built (#13), for the task in each child's project that moves it onto the plugin. The first release with the plugin is `0.1.8`; a child on an earlier parent moves its `<parent>` first, and takes what each release since says ([`RELEASES.md`](../../../RELEASES.md)). The child:

1. Adds to `.claude/settings.json` the marketplace and the enabled plugin ("Versions"), and removes its `hooks` block: the hooks it names are the plugin's now, and a block left in place runs a missing script, whose exit 2 refuses every edit and command.
2. Removes its copies: `.claude/hooks/protect-generated.py` and `guard-maven-settings.py`, `.claude/review-standard.md`, `.claude/agents/code-reviewer.md` and `design-reviewer.md`, and `.claude/skills/proceed`, `commit-and-merge`, `gitlab-task` (now `github-task`) and `codex-review`. It keeps its `gates` and `release` skills and its `deny` rules.
3. Adds `.claude/soliscode-project.md` ("The project file"), with what its removed copies held of its own: the GitHub values and labels, the documents to read, the review focus.
4. Trims its `CLAUDE.md` to what is its own, with the two lines about the plugin ("The shared rules").
5. Points its `AGENTS.md` at the plugin's copy: `~/.claude/plugins/marketplaces/soliscode-X.Y.Z/claude-plugin/` (`review-standard.md`, `rules.md`, `agents/`), and at `.claude/soliscode-project.md`.
6. Has each person run the two commands once ("Versions").

The user guide's page on the plugin walks through these; [build-and-test.md](build-and-test.md), "What a child adds", lists what a child adds for the build, and links here for Claude Code.

## This repository's own copy

Built (#13). This repository works on the plugin from its working copy, so that a task that changes a gate and the skill that drives it tests both without a release:

- In a terminal, Claude Code is started from the root with `claude --plugin-dir claude-plugin`, which loads the plugin in place, for the session only; `/reload-plugins` picks up an edit without a restart.
- In the desktop app, which cannot pass `--plugin-dir`, the plugin is installed from a local-scope `directory` marketplace on the clone itself, one clone per user ("The desktop app", #14). Claude Code reads that plugin in place too. The note for #13 that a directory marketplace's plugin is used from a copy in the cache was wrong: the install is recorded under the cache, by commit, but the plugin is read from the clone (checked for #14, below).
- `.claude/settings.json` declares no marketplace and enables no plugin, so a released plugin is not loaded beside the working copy. It keeps the `deny` rules, and wires the two refusing hooks itself, from the working copy (`$CLAUDE_PROJECT_DIR/claude-plugin/hooks/protect-generated.py` and `guard-maven-settings.py`), so a session started without `--plugin-dir` still refuses those edits and commands; under `--plugin-dir` each runs twice, which refuses the same calls. It has one hook of its own, `.claude/hooks/plugin-dir.py`, at `SessionStart`, which adds a line to the context: the shared skills, the approval hook and the shared rules come from `claude-plugin/`, loaded with `--plugin-dir` (since #14: or from the local install in the desktop app, with the release to disable if the session hook reports another copy); if no `soliscode:` skill is available, stop and tell the user to load it one of those ways. It can only advise: a `SessionStart` hook cannot refuse a session.
- The copies under `.claude/` of the shared assets are removed, the same files a child removes. What stays: `.claude/skills/gates`, `release` and `guide`, `.claude/agents/guide-reviewer.md`, `.claude/hooks/plugin-dir.py` and `.claude/soliscode-project.md`.
- `AGENTS.md` points Codex at `claude-plugin/review-standard.md`, `claude-plugin/rules.md`, `claude-plugin/agents/` and the project file.
- `CLAUDE.md` says that `main` and the release tags are pushed here.

## The desktop app

Built (#14), by the user's decisions on #14 (2026-11-11), and checked in the desktop app (below): the Claude desktop app is supported for a session on this repository, with the plugin from the working copy, and for a child on a release. A child trying the plugin from `main` as its own work, and one session with this repository and a child open together, are not covered; what the desktop setup here does to a child on `1.2-SNAPSHOT` on the same machine is ("One name per user").

**What the desktop app shares with the terminal.** A local session in the desktop app reads the same settings files as `claude` in a terminal (`~/.claude/settings.json`, the project's `.claude/settings.json` and `.claude/settings.local.json`), and installs a plugin from the **+** button beside the prompt, **Plugins** (Claude Code's documentation, "Install plugins" and "Desktop"). That it uses the same installs under `~/.claude/plugins/` is inferred, and checked in the app below. It cannot pass `--plugin-dir`. `CLAUDE_CODE_PLUGIN_DIRS` loads a directory as `--plugin-dir` does, but only from the environment or `~/.claude/settings.json`, so it would load the working copy in every project on the machine, a child included, over the child's release; it is not used (the user's decision on #14).

**This repository: a local-scope directory marketplace.** Each person runs, once, from the root of their clone on `main`:

```bash
claude plugin marketplace add "$PWD" --scope local
claude plugin install soliscode@soliscode-main --scope local
```

The first declares the marketplace `soliscode-main` as `{"source": "directory", "path": "<the clone>"}` in `.claude/settings.local.json`, which is git-ignored, and the second enables `soliscode@soliscode-main` there. The checked-in `.claude/settings.json` still declares no marketplace and enables no plugin. Then:

- **The working copy, in place.** A plugin at a relative source in a directory marketplace is read from the directory: `claude plugin list --json` gives its `installPath` under `~/.claude/plugins/cache/soliscode-main/soliscode/<commit>/`, but `readFromFolder` `<the clone>/claude-plugin`, and a hook's `${CLAUDE_PLUGIN_ROOT}` is the plugin's directory. So `session-start.py`'s check of this repository passes unchanged. An edit, committed or not, is picked up at the next session start, or by `/reload-plugins` where the desktop app offers it, without a new install; a new commit or a branch switch needs nothing either.
- **Never twice.** A plugin loaded with `--plugin-dir` replaces an installed one of the same name for that session (documented, "Name conflicts"): `claude --plugin-dir claude-plugin` loads one copy, the working copy, with the local install in place. The refusing hooks still run twice, once from `.claude/settings.json` and once from the plugin, as under `--plugin-dir` alone. In a terminal `--plugin-dir` stays the advice: it needs no setup, and is right in a worktree too.
- **A release in the way.** Where a released `soliscode` (`soliscode@soliscode-X.Y.Z`) is also enabled for this repository, at user scope, only one of the two loads, and in the check below it was the other marketplace's. Its `${CLAUDE_PLUGIN_ROOT}` is not `claude-plugin/` here, so its session hook reports it; but that hook is the release's own, and 0.1.8's says only to restart with `claude --plugin-dir claude-plugin`. So the fix is in `.claude/hooks/plugin-dir.py`, which this repository's settings run whichever plugin loads: if the session hook reports the plugin loaded from elsewhere, `claude plugin disable soliscode@soliscode-X.Y.Z --scope local` writes `false` for that release to this repository's `.claude/settings.local.json`, which overrides the user-scope `true` (checked below), and a restart loads the working copy. `session-start.py` from #14 on names the version and directory it got, both ways to load, and the same command, but only for a release (`soliscode-X.Y.Z`, read from the root's `plugins/cache/<marketplace>/` or `plugins/marketplaces/<marketplace>/` part, else the plugin's version): for a `soliscode-main` copy that is not this clone (the name taken by a child's git source, or another clone) it says the name now points elsewhere and to run the two commands below again, since disabling `soliscode@soliscode-main` would disable this clone's own setup.
- **One name per user.** Claude Code keeps one marketplace per name per user. `soliscode-main` is also the name a child on `1.2-SNAPSHOT` gives the git copy of `main` ("Versions"), and a second clone of this repository gives its own directory. Whichever source is added last wins for every project that names `soliscode-main` (Claude Code says so: "Plugins already installed from it now update from the new source"; checked below in both orders):
  - A child on `1.2-SNAPSHOT` on the same machine then loads this clone's working copy, at whatever branch is checked out. Its session hook reports a plugin loaded from a soliscode-parent working copy as a mismatch (the user's decision on #14). The rule: `dirname(realpath(${CLAUDE_PLUGIN_ROOT}))/pom.xml` has the coordinates `com.soliscode:soliscode-parent`, and the root is not under a `plugins/cache/` or `plugins/marketplaces/` directory (a git marketplace's clone, `~/.claude/plugins/marketplaces/soliscode-X.Y.Z/`, has this repository's `pom.xml` beside `claude-plugin/`, though its plugin loads from the cache, `~/.claude/plugins/cache/soliscode-X-Y-Z/soliscode/X.Y.Z/`). The same holds for `--plugin-dir <a clone>/claude-plugin` in a child, which from #14 on is a mismatch too. The fix it gives is the child's two commands again, which add the git source last; this clone's sessions then load the git copy of `main`, and report it, until its own two commands are run again. One machine has one `soliscode-main` at a time.
  - A second clone that runs the two commands takes the name from the first; the first's sessions then load the second's working copy, and report it as another working copy, since its `${CLAUDE_PLUGIN_ROOT}` is not under the first. One clone per user is set up for the desktop app at a time.
- **Worktrees.** A session in a git worktree (`claude -w`, or the desktop app's worktree option) loads the local install of the clone it was made from: `${CLAUDE_PLUGIN_ROOT}` is the clone's `claude-plugin/`. Where the worktree shows differs: with `claude -w` in a terminal, `$CLAUDE_PROJECT_DIR` was the worktree (checked below); Claude Code's documentation ("Worktrees", what a worktree shares with the main checkout) says a session keeps `$CLAUDE_PROJECT_DIR`, settings and hooks at the main checkout and gives the worktree as the hook event's `cwd`; there the root check alone would pass. Which shape the desktop app gives was not recorded, but its worktree session's message named the worktree (below); the rule catches both. It would test the clone's plugin, not the branch's, so a desktop session on this repository runs on the clone itself, without a worktree. `session-start.py` reports the worktree case by name. The rule: the workspace is the `SessionStart` event's `cwd` where it has one, else `$CLAUDE_PROJECT_DIR`; the nearest `.git` at or above it is a file whose `gitdir:`, resolved against the file's directory when relative (git's `worktree.useRelativePaths`) and compared by `realpath`, lies under `<the plugin's clone>/.git/worktrees/`. It is a mismatch whether or not `$CLAUDE_PROJECT_DIR` is the clone, so both shapes are caught. It is applied at `startup` (and to an event without a `source`) only: on `resume`, `clear` and `compact` the `cwd` is wherever the session last moved to, and a worktree session was already reported when it started. A plugin from any other working copy is "another clone". Its message says the plugin is the clone's, whose edits are not this worktree's, with the fix to open the clone without a worktree in the desktop app, or `claude --plugin-dir claude-plugin` in the worktree from a terminal.
- **On `main`.** On a release tag the directory's marketplace is named `soliscode-X.Y.Z`. After a checkout of `v0.1.8` in a scratch clone, `claude plugin list` still showed `soliscode@soliscode-main` enabled from the clone, and again after going back to `main`; whether a session on the tag loads it was not checked, and working on a tag is not supported.

**A child on a release** needs nothing new: its pin ("Versions") is in its checked-in `.claude/settings.json`, which the desktop app reads, and the two commands of "Versions", run from a terminal at the child's root, install it for the desktop app too. Whether the desktop app's **Plugins** screen offers the child's declared marketplace and installs from it, as a second way, and whether a child's session in a worktree sees its project-scope install, were not checked (below).

**Checked for #14**, with Claude Code 2.1.322 in a terminal, each in a configuration directory of its own under the scratchpad (`CLAUDE_CONFIG_DIR`), with a probe plugin laid out as this repository's (a marketplace whose plugin is at the relative source `./p`), whose `SessionStart` hook wrote `${CLAUDE_PLUGIN_ROOT}` and `$CLAUDE_PROJECT_DIR` to a file:

- On a clone of this repository, the two commands wrote the marketplace and the enabled plugin to `.claude/settings.local.json`, and `claude plugin list --json` gave `readFromFolder` `<clone>/claude-plugin`.
- The probe's hook saw `${CLAUDE_PLUGIN_ROOT}` as `<marketplace>/p`. An edit to its `hooks.json` showed at the next session, uncommitted and again committed, with no install.
- With `--plugin-dir` on a copy of the probe, the hook ran once, from the copy.
- With a second marketplace's plugin of the same name enabled at user scope, the hook ran once, from the second; after `claude plugin disable <second> --scope local`, once, from the directory marketplace.
- This repository's git `main` (`claude plugin marketplace add https://gitlab.com/soliscode/soliscode-parent.git#main`, project-scope install in a trial child) and a clone's directory source, under the one name `soliscode-main`, in both orders: `known_marketplaces.json` held the source added last, and `claude plugin list` gave both projects that source's plugin: `<clone>/claude-plugin`, or `plugins/cache/soliscode-main/soliscode/<commit>` for the git copy. (A first attempt with a `file://` git source did not register it and is not counted.)
- In a worktree made by `claude -w`, the hook ran from the clone's install, with `$CLAUDE_PROJECT_DIR` the worktree.

**In the desktop app**, Claude 5.1231.2 (269122, 2026-11-10), which runs its own Claude Code 2.1.321, checked by the user on 2026-11-11:

- This repository's clone, after the two commands, in a session without a worktree: the four `soliscode:` skills and the two agents were there, with no mismatch; the shared rules were in the context; `mvn -B -DskipTests verify` brought the approval hook's prompt; an edit under `target/` was refused; an edit to `rules.md` showed in the next session's context; with worktree isolation on, the session's message named the worktree.
- A first session opened on another, older clone (`~/dev/soliscode-parent`, from before #1, with no `claude-plugin/`) had no `soliscode:` skills: the install is for the folder the commands ran in. The guide's maintainers page says so.
- A trial child on `0.1.8` (`~/aidev/trial-child`: its `<parent>` `0.1.8`, the pin `soliscode-0.1.8` at `v0.1.8`, a project file, `AGENTS.md` naming the release's copy), set up as the guide's page says, checked by the user on 2026-11-14: after the two commands of "Versions" from its root (`scope: project`), a local session on it had the `soliscode:` skills and the two agents, with no mismatch. A terminal session on it (Claude Code 2.1.325) had them too, and the release's `session-start.py`, run on it with the event of a start, gave the shared rules and no message. The two commands run first from the folder above the child installed the release for that folder instead (`projectPath` `~/aidev`, and a `.claude/settings.json` there enabling it): as for this repository, the install is for the folder the commands ran in.

Not checked, and not needed for either case: whether the **Plugins** screen offers a child's declared marketplace; whether the desktop app gives the `claude` command (the guide says to install it); whether a library's session in a worktree sees its project-scope install; and whether a session start on the clone takes the name `soliscode-main` back from a git source added after it, from its `.claude/settings.local.json` ("One name per user" assumes not).

**The other documents** that name `--plugin-dir` as the only way change with this section: `CLAUDE.md` ("Claude Code setup"), `docs/design/system/architecture.md`, `build-and-test.md`'s command list, the project file's "Implement", and the guide's pages on Claude Code and for maintainers. A child sees one change, the mismatch for a plugin from a soliscode-parent working copy (by the desktop setup here, or by `--plugin-dir`), which goes under `## Unreleased` in `RELEASES.md`.

## Releases

Built (#13). `scripts/release/release.sh` releases the plugin with the parent:

1. Before it builds, it refuses a `plugin.json` that has a `version`, and a `marketplace.json` whose name is not `soliscode-main` or which gives the plugin a version.
2. After the install, it writes `"version": "X.Y.Z"` into `plugin.json` and the name `soliscode-X.Y.Z` into `marketplace.json`, and runs `scripts/test-plugin.sh` on them, which validates both with no warning allowed and refuses a marketplace name that does not agree with the plugin's version. It refuses a release whose versions differ: `plugin.json`'s version, the marketplace's name, and the version of the parent POM it installed (`.flattened-pom.xml`) must all be `X.Y.Z`. It commits both with the `RELEASES.md` entry, as `Release X.Y.Z`, and tags that commit `vX.Y.Z`. The trap that restores `RELEASES.md` on a failure restores the two manifests too.
3. It commits the two manifests again as they were on `main`, as `Start 1.2-SNAPSHOT after X.Y.Z`, so `main` goes on as `1.2-SNAPSHOT`.
4. It pushes the tag, `git push origin refs/tags/vX.Y.Z`, so that a child can fetch the plugin at it. The tag is pushed alone: GitHub then holds a tag on the two commits `main` has not pushed yet, which reach it with the push of `main` that the `release` skill makes after the guide's commit. The pre-push hook checks only `main`; both commits passed the pre-commit hook.

A failure after the tag (the second commit, or the push) leaves the tag in place, and a re-run refuses it ("the tag exists already"); the script prints the command for the step that failed, as it does for a failed tag.

Through 0.1.19 a release stayed local for the Maven artifacts, installed into `~/.m2`, and only its tag was pushed. Since #45, from 1.1.0, a release is also deployed to Maven Central by hand (the user's decision on #13, built in #45; [maven-central.md](maven-central.md)); the plugin is not on Central: a child fetches it from the tag.

## Tests

Built (#13). `scripts/test-plugin.sh` runs `claude plugin validate --strict --json` on the marketplace and on the plugin, and `scripts/lib/check_plugin_validation.py` fails it on any error or warning, in the manifest or in a component the validator read (a skill, an agent, `hooks.json`: the result's `contents`), but one: on `main`, where the plugin has no version on purpose, the validator's warning that it has none. It checks that the marketplace lists the plugin once, at `./claude-plugin`, without a version, and is named for the plugin's version (`soliscode-main` without one). Then it runs the hooks' tests, `python3 -I -B -m unittest discover -s claude-plugin/tests` (`-B`, so that no `__pycache__` changes the working copy, which the verify's record is keyed by; `.gitignore` excludes `__pycache__/` too). The tests feed each hook the events it sees:

- the approval hook: a command for each row of its table that must ask, and near misses that must not (`-DskipTests` with `install`, `-DskipTestsFoo`, `-P error-prone`, a command that runs no Maven); since #30, the `baseline` goal by each spelling and the plugin's other goals passing, `-P '!performance'`, each edit tool under `src/performance/baselines/` and an edit beside it passing, and the shell's writers of a baseline asking and its readers, `2>/dev/null` and a multi-line commit message passing; since #48, the mutation gate's properties, profile, ignore goal and command and the two exclusion files asking, and the commands used while coding, a proposal, and reads and a `git add` of those files passing; since #50, the bug pattern gate's and the dependency analysis's properties and `-P '!spotbugs'` asking, and the analysis run by hand, `-P spotbugs` and a search for a property's name passing; since #51, the API compatibility gate's properties and profile, `-Dcompare.fail` and `-Dcyclonedx.skip` asking, and `artifact:compare`, `-P api-compatibility` and the timestamp passing; since #46, `deploy.sh` and the `mvn` deploy after each form of assignment in "What may come before a command", the other guarded commands after a quoted substitution, and a reader of `deploy.sh` after one passing;
- the session hook: a child on the plugin's release; one on another release; one on `1.2-SNAPSHOT` with a released plugin; one on a release with the plugin from `main`; since #55, one on an older and one on a newer snapshot, and the hook's `SNAPSHOT` against the root POM; one whose settings or `AGENTS.md` name another release; one with no `pom.xml`; and this repository, with the plugin from the working copy and from elsewhere, where the message names the version and directory it got, both ways to load the working copy, and the release to disable, and a `soliscode-main` copy that is not this clone (no disable advice), and a worktree in both shapes, with an absolute and a relative `gitdir:`, at `startup` and not at `compact` (`$CLAUDE_PROJECT_DIR` the worktree; `$CLAUDE_PROJECT_DIR` the clone with the event's `cwd` the worktree, a `.git` file pointing into the clone's `.git/worktrees/`), and a child whose plugin is a soliscode-parent working copy, beside a child whose plugin root is a cache directory or a marketplace's clone holding this repository's `pom.xml`, which is not one (#14); `plugin-dir.py`'s line names both loads and the release to disable (#14);
- the cases the two refusing hooks were written for;
- since #32, the CLA check, `check_cla.py` (`test_cla.py`): each rule of [licensing.md](licensing.md), "The check", on a small git repository;
- the validation checker, on results with a broken `hooks.json` and a component's warning;
- each skill and agent's front matter (its `name` and `description`), which the validator does not check, and that `hooks.json` names each hook and each exists.

`scripts/verify.sh` runs `scripts/test-plugin.sh` before Maven, so a full verify, and the record a release needs, includes the plugin. The full verify needs `claude` on the `PATH`, beside Java 25 and Maven 3.9.
