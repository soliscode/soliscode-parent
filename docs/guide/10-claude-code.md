# Claude Code: the shared plugin

This page helps you turn on the SolisCode plugin for Claude Code in your library, pin it to your parent's release, and move the pin when you move to a new release.

**Since 0.1.8:** the plugin is new in 0.1.8. A library on 0.1.7 or earlier has no plugin to pin. Move your `<parent>` to 0.1.8 or later first ([Moving to a new release](05-new-release.md)).

## What the plugin is

The SolisCode libraries are developed with [Claude Code](https://claude.com/claude-code). Each library used to keep its own copy of the same Claude Code files: the skills that run a task from the issue to the merge, the code and design reviewers, the hooks that guard the build, and the rules in `CLAUDE.md`. The copies drifted apart. Now they are one Claude Code [plugin](09-glossary.md#plugin), `soliscode`, kept in the parent's repository and released with the [parent](09-glossary.md#parent) at the same [release](09-glossary.md#release).

| The plugin gives you | What it does |
|----------------------|--------------|
| `soliscode:proceed`, `soliscode:commit-and-merge`, `soliscode:github-task`, `soliscode:codex-review` | The task workflow: you say "proceed with #12" or "commit and merge", and Claude works the GitHub issue to a merge. **Since 1.1.0:** `soliscode:github-task` and GitHub issues, worked with `gh`, in place of `soliscode:gitlab-task`, GitLab issues and `glab` |
| `soliscode:docs` | **Since 0.1.14:** your library's documentation from the parent's templates, its Javadoc published to Pages (**since 1.1.0:** GitHub Pages), and both updated when you move to a new release ([Everyday work](04-everyday-work.md#your-librarys-documentation)) |
| `soliscode:code-reviewer`, `soliscode:design-reviewer` | The reviewer agents that check a design or a branch first, before the review by OpenAI's Codex |
| Two hooks that refuse | An edit to build output (`target/`, generated sources, `.flattened-pom.xml`), and a command that could show or change your Maven settings file |
| A hook that asks you | Before a command with a flag on the shared approval list ([Ground rules](07-ground-rules.md)), such as `-DskipTests` in a verify or `-Dcheckstyle.skip`. Claude Code shows you the command and the rule, and you approve or refuse it. **Since 0.1.11:** also before the performance gate's `baseline` command, `-P '!performance'`, and an edit of a file under `src/performance/baselines/` or a shell command that writes to that directory by name ([Performance](03-gates/performance.md#recording-a-baseline)). **Since 1.2.0:** also before the flags of the mutation gate, SpotBugs, the dependency analysis and the API compatibility gate, before `mutastic:ignore`, and an edit of `mutastic.yaml` or `.mutastic/ignores.yaml` ([Mutation](03-gates/mutation.md#a-mutant-no-test-can-catch)), or of `osv-scanner.toml`, `.gitleaks.toml` or `.gitleaksignore` ([Known vulnerabilities](03-gates/vulnerabilities.md), [Secrets](03-gates/secrets.md)). It also recognizes a listed command after a variable set to a quoted `"$(…)"`. On 1.1.0, a deploy to [Maven Central](09-glossary.md#maven-central) through a script named `deploy.sh`, written `MAVEN_GPG_PASSPHRASE="$(…)" scripts/release/deploy.sh <version>`, ran without asking; without the quotes, it asked. So did `mvn … -P soliscode-publish … deploy`, unless a `$(…)` stood between the profile and `deploy`. A flag that only your `CLAUDE.md` lists is not asked about: that rule still holds, but nothing checks it |
| A hook at session start | Loads the shared rules, and the path and GitHub values of your project file, and checks that the plugin's release is your parent's |

Your library keeps its own `gates` and `release` skills: they build and release your library, which no other library does the same way.

## Turn it on

You do this once, in the change that moves your library onto the plugin. Use your parent's release wherever this page says `X.Y.Z`, such as `1.2.0` (on 0.1.19 and earlier, a `0.1.N`).

1. **Pin the plugin** in `.claude/settings.json`, beside your `permissions`:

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

   **Since 1.1.0:** the `url` is GitHub's, as above. A release before it is fetched from GitLab, `https://gitlab.com/soliscode/soliscode-parent.git`, where its tag is.

   Keep your `deny` rules on the Maven settings file: a plugin cannot carry them. Remove the `hooks` block: those hooks are the plugin's now. A `hooks` block left behind names scripts you are about to delete, and Claude Code then refuses every edit and command, because each hook fails.
2. **Remove your copies** of what the plugin now holds:

   ```bash
   git rm .claude/hooks/protect-generated.py .claude/hooks/guard-maven-settings.py \
     .claude/review-standard.md .claude/agents/code-reviewer.md .claude/agents/design-reviewer.md
   git rm -r .claude/skills/proceed .claude/skills/commit-and-merge .claude/skills/gitlab-task .claude/skills/codex-review
   ```

   Two skills with the same job would both match "proceed with #12", so the copies go in the same change.
3. **Add your project file**, `.claude/soliscode-project.md`. The shared skills read your library's own values from it. Start from the parent's, [`.claude/soliscode-project.md`](../../.claude/soliscode-project.md), and fill each section with what your removed copies said of your library:

   | Section | What goes in it |
   |---------|-----------------|
   | front matter | `github-repo: soliscode/<your-library>` (**since 1.1.0**; before it, `gitlab-project` and `gitlab-project-id`) |
   | Project | What your library is, in a sentence |
   | Labels | Your issue labels besides `workflow::`, and when each is used |
   | Other projects | The other SolisCode projects' GitHub repositories, such as `soliscode/soliscode-test` |
   | Decisions that are the user's | Your own examples |
   | Design | What to read before a change, and where a task's design is written |
   | Implement | How a bug is reproduced, what a change comes with, which documents to keep in step |
   | Review focus | What a reviewer reads first, looks for, and may run |

4. **Trim your `CLAUDE.md`** to what is your library's own: its modules, build, gates and approval list. The task rules, the review rounds and the advice on clearing the context come from the plugin's [`rules.md`](../../claude-plugin/rules.md) now. Add this paragraph near the top:

   ```markdown
   The task workflow, the reviewers and the shared rules come from the soliscode plugin (pinned in `.claude/settings.json`), whose session hook adds the rules, and the path and GitHub values of `.claude/soliscode-project.md`, to the context. If no `soliscode:` skill is available, or the shared rules are not in the context, stop and tell the user to install the plugin before doing anything else.
   ```

5. **Point `AGENTS.md` at the plugin's copy**, so that Codex reads the same review standard. The copy is the directory `~/.claude/plugins/marketplaces/soliscode-X.Y.Z/claude-plugin/`; name in it `review-standard.md`, `rules.md` and `agents/`, and name your own `.claude/soliscode-project.md`. The parent's [`AGENTS.md`](../../AGENTS.md) is a model, with `claude-plugin/` where yours has the directory above.
6. **Install it.** Turning a plugin on in `.claude/settings.json` does not install it, so each person who works on the library runs, once, from the library's root:

   ```bash
   claude plugin marketplace add https://github.com/soliscode/soliscode-parent.git#vX.Y.Z
   claude plugin install soliscode@soliscode-X.Y.Z --scope project
   ```

   On a `0.1.N` release, the first command names GitLab instead: `https://gitlab.com/soliscode/soliscode-parent.git#v0.1.N`.

   Then restart Claude Code. For 0.1.8, in a trial library, they printed:

   ```text
   ✔ Successfully added marketplace: soliscode-0.1.8 (declared in user settings)
   Installing plugin "soliscode@soliscode-0.1.8"...✔ Successfully installed plugin: soliscode@soliscode-0.1.8 (scope: project)
   ```

   The parent's repository is public, so the commands need no GitHub login.

   "Declared in user settings" is expected: `marketplace add` also records the marketplace in your own Claude Code settings, beside the project's. The install is for this library alone (`scope: project`).

## In the Claude desktop app

The desktop app's Code sessions use the plugin you install with `claude` in a terminal, so a library needs nothing extra for it:

1. If your library is not on the plugin yet, do the steps of [Turn it on](#turn-it-on) first. If it already is, run only the two commands of step 6, in a terminal, from the library's root. They need Claude Code's command-line tool, `claude`, on your `PATH` ([installing Claude Code](https://code.claude.com/docs/en/setup)); the desktop app alone doesn't give you that.
2. In the desktop app, start a local Code session on the library's folder.
3. Check the session: the five `soliscode:` skills (**Since 0.1.14:** with `soliscode:docs`; four before it) and the two reviewer agents are there, and no message says the plugin does not match.

The desktop app cannot start Claude Code with extra options such as `--plugin-dir`. You don't need any: a library takes the plugin from its release, through the pin in `.claude/settings.json`.

## Move the pin with your parent

Your parent's release appears in four places now: the `<parent>` version in your POM, and the marketplace's name, its `ref` and the enabled plugin in `.claude/settings.json`. Change all four in one commit, with the path in `AGENTS.md`, when you [move to a new release](05-new-release.md). **Since 1.1.0:** with the move to 1.1.0, change the marketplace's `url` to `https://github.com/soliscode/soliscode-parent.git` in the same commit ([Moving from 0.1.19 to 1.1.0](05-new-release.md#moving-from-0119-to-110)), and your project file's front matter to `github-repo: soliscode/<your-library>`, in place of `gitlab-project` and `gitlab-project-id`; its "Other projects" names each repository, with no ID. Then run the two commands of step 6 again with the new release, and restart Claude Code.

Each release has a marketplace of its own name, `soliscode-X.Y.Z`, so two libraries on different releases on one machine each keep their own copy, and moving one does not move the other. In each library you moved, `claude plugin uninstall soliscode@soliscode-<old release> --scope project`, from its root, removes the old install; once no library on the machine names that release, `claude plugin marketplace remove soliscode-<old release>` removes its copy. These two have not been run against the plugin yet.

A library on the [snapshot](09-glossary.md#snapshot), `1.3-SNAPSHOT` today (`1.2-SNAPSHOT`, `1.1-SNAPSHOT` and `0.1-SNAPSHOT` before), names `soliscode-main` at `ref` `main`, and installs it with `claude plugin marketplace add https://github.com/soliscode/soliscode-parent.git#main` and `claude plugin install soliscode@soliscode-main --scope project`. It stays on the commit it installed until `claude plugin marketplace update soliscode-main` and `claude plugin update soliscode@soliscode-main --scope project` fetch a newer one; then restart Claude Code ([claude-plugin.md](../design/reference/claude-plugin.md#versions-the-pin-and-the-check)).

## When the versions differ

At every session start, the plugin compares your parent's release with its own, and checks that `.claude/settings.json` and `AGENTS.md` name that release. If they differ, Claude Code shows you a message saying what differs and the commands to run, and Claude is told to do nothing else until you fix it. The usual cause is a `<parent>` moved without the pin, or a pin moved without running the two commands.

**Since 0.1.9:** the check also reports a plugin loaded from a working copy of the parent's repository instead of a release. That happens in two ways:

- **With `--plugin-dir` pointed at a clone of the parent.** Start Claude Code without it.
- **On the snapshot, when you have also set up a clone of the parent for the desktop app**, under the same user account ([For maintainers](08-maintainers.md#working-in-the-claude-desktop-app)). Claude Code keeps one marketplace named `soliscode-main` per user, and the source added last is used for every project that names it. The library and that clone can't both work under one account: run the pair of commands for the one you are working on, and the other reports a mismatch until its own commands are run again.

## See also

- [Moving to a new release](05-new-release.md)
- [Ground rules and asking for changes](07-ground-rules.md): the approval list the plugin's hook asks about
- [claude-plugin.md](../design/reference/claude-plugin.md): the plugin in full, with [what a library adds](../design/reference/claude-plugin.md#what-a-child-adds-to-use-the-plugin) and [the version check](../design/reference/claude-plugin.md#versions-the-pin-and-the-check)
