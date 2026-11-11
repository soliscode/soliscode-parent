# Instructions for Codex and other agents

This project's instructions are written for Claude Code and apply to every agent. Read them before reviewing or changing anything:

- [`CLAUDE.md`](CLAUDE.md): the modules, the gates a child gets, the design constraints, the conventions, and what is this project's own of the task workflow (GitLab issues; issue #N is task T-N).
- [`claude-plugin/rules.md`](claude-plugin/rules.md): the rules every SolisCode project shares (tasks, branches, reviews, commits), from the Claude Code plugin `soliscode` in `claude-plugin/`. Where `CLAUDE.md` departs from them, `CLAUDE.md` wins.
- [`claude-plugin/review-standard.md`](claude-plugin/review-standard.md): how a change is reviewed, by you and by the `soliscode:code-reviewer` and `soliscode:design-reviewer` agents alike ([`claude-plugin/agents/`](claude-plugin/agents/) has their briefs). Its second half is the "Review focus" of [`.claude/soliscode-project.md`](.claude/soliscode-project.md): what to read first, what to look for in this project, and the read-only commands you may run.
- [`claude-plugin/skills/`](claude-plugin/skills/) (`proceed`, `commit-and-merge`, `gitlab-task`, `codex-review`) and [`.claude/skills/`](.claude/skills/) (`gates`, `release`, `guide`): the procedures.
- [`docs/design/`](docs/design/): the system design and the reference docs; [`docs/design/reference/claude-plugin.md`](docs/design/reference/claude-plugin.md) for the plugin.

When reviewing, verify each finding against the POMs, scripts and documents and cite `path:line`. Give each a severity (Blocker, Major, Minor, Nit) and end with a verdict (APPROVE or CHANGES REQUESTED). A wrong finding costs more than a missed nit. A review reports: change nothing and write nothing to GitLab unless the user asks for a fix.

What a child inherits is best seen in the child projects the last build cloned and built, under `soliscode-parent-it/target/it/<project>/`, with their `build.log`s. Never run `mvn install` during a review: it changes the local Maven repository, which every child on the machine reads.
