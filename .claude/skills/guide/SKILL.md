---
name: guide
description: Write or update the user guide under docs/guide/ — the Markdown guide for people who build a SolisCode library on the parent, and for its maintainers. Its audience, style rules, page layout and template, how to capture real build output for it, the link check, and when a task must update it. Use when writing a guide page, when a task changes what a child sees (a gate, a version, a required property or file), and at a release.
---

# The user guide

`docs/guide/` is the user guide: for **people**. Its readers are a developer who builds a SolisCode library on the parent (first) and whoever maintains the parent (chapter 8). The design documents under `docs/design/` are the full reference, for agents and maintainers; the guide explains and shows, and links to them for detail instead of repeating them. Markdown, read on GitLab; no PDF (the user's decision on #4).

## Pages

| File | Chapter |
|------|---------|
| `README.md` | The front page: what the guide is for, who it is for, the release it describes, the table of contents |
| `01-what-the-parent-gives-you.md` | 1. What the parent gives you |
| `02-getting-started.md` | 2. Getting started |
| `03-gates/README.md` | 3. The gates: the overview, linking one page per gate |
| `03-gates/<gate>.md` | `checkstyle`, `javadoc`, `errorprone-nullaway`, `coverage`, `mutation`, `spotbugs`, `dependency-analysis`, `api-compatibility`, `enforcer`, `licences`, `architecture`, `performance`; and the checks a library copies, `vulnerabilities`, `secrets`, `scripts`, `documents`, `workflows`, with `copying-the-checks` |
| `04-everyday-work.md` | 4. Everyday work |
| `05-new-release.md` | 5. Moving to a new release |
| `06-troubleshooting.md` | 6. Troubleshooting |
| `07-ground-rules.md` | 7. Ground rules and asking for changes |
| `08-maintainers.md` | 8. For maintainers of the parent |
| `09-glossary.md` | 9. Glossary |
| `10-claude-code.md` | 10. Claude Code: the shared plugin (turning it on in a library, the pin, moving it) |

## How to write it

- **For a person new to the project.** Write to "you", the library developer. Plain words, short sentences, one idea each. No project-internal shorthand: no task numbers as explanations, no "Built (#N)" markers (the guide describes `main`, as the next section says), no "child project" without its glossary link. The first use of a term on a page links to `09-glossary.md`.
- **Task first.** Each page opens with one line saying what it helps you do. Then the steps or the facts, then the reasons. A reason is short and concrete: what goes wrong without it.
- **Short.** A page a reader can finish in a few minutes. Split one that grows past that. Tables for things that compare; numbered lists for steps.
- **Every command works as written**, from the library's root unless the text says otherwise, in a fenced block with its language (`bash`, `xml`). Show a command you have run, with the output it gave.
- **Every sample of output is real**, copied from a build (below), trimmed only with a line `…` where lines are left out, and never edited otherwise. Paths from the machine it ran on become `…/` (`…/src/main/java/com/example/Greeter.java:5:1`).
- **Accurate against the POMs.** What the guide says a gate does is what `pom.xml` and `soliscode-build-tools` make it do. Where the guide and the POMs disagree, the POMs say what exists: fix the guide. Detail that a reader rarely needs (every switch the parent fixes, the self-build) stays in the design docs, linked.
- **Links are relative** (`[the gates](03-gates/README.md)`, `[build-and-test.md](../design/reference/build-and-test.md#licenses)`), so they work on GitLab and in a checkout. A link to a heading uses GitLab's anchor: the heading in lower case, with inline code and links reduced to their text; every character but letters, digits, `_`, `-` and spaces removed; spaces as `-`, and a run of `-` as one; a repeated heading gets `-1`, `-2`. The link check applies this rule.
- **Spelling:** `licence` for the noun, as the rest of the repository; `license` only where a tool or plugin spells it (`license-maven-plugin`, `<licenses>`).
- **Mermaid** only where a picture says more than a table, with no semicolons (Mermaid reads `;` as a statement end).

## Page template

````markdown
# <Chapter or page title>

This page helps you <do what>.

## <First task or topic>

<Steps or facts.>

```bash
<a command you ran>
```

```
<its real output, trimmed with …>
```

<Why, in a sentence or two.>

## See also

- [<related guide page>](<relative link>)
- [<design reference, for detail>](../design/reference/<file>.md#<anchor>)
````

## Capturing real output

- **A gate's failure**: after a full verify (`scripts/verify.sh`), each child project's log is `soliscode-parent-it/target/it/<project>/build.log`. Take the lines that show the finding and the failure, as the reader would see them. The project for each gate is in `docs/design/system/architecture.md`, section 4.
- **A library's build** (getting started, a multi-module library): a trial library in the scratchpad, never in the repository, that inherits the released parent from `~/.m2` (`<version>` the release on the front page, `<relativePath/>`). A change not yet released has no release to build against: take its output from the child project that shows it (above), whose log is from this branch's full verify. Build it with `mvn -B verify` from its root. Never `mvn install` the parent for it: that changes what every child on the machine builds with.
- **Never two Maven builds at once** (`CLAUDE.md`). When builds may overlap, as when agents work in parallel, take turns.

## Checks

- **Links:** `python3 -I .claude/skills/guide/scripts/check_links.py docs/guide`. It checks that every relative link in the guide names a file that exists and, where it has one, an anchor that file's headings make; it prints each broken one and exits non-zero. Run it after every change to the guide.
- **Commands:** each command shown was run, and its output is what the page shows. Say in the report which you ran.
- **Review:** the `guide-reviewer` agent, page by page, until it approves, and once more over the whole guide after a large change.

## What the guide describes, and keeping it current

The guide describes `main`: the release its front page names, and any change made since, marked as not yet released.

- **A task that changes what a child sees** (a gate, a managed version, a required property or file, a removed profile) updates the guide in the same task, as it updates `## Unreleased` in `RELEASES.md`. Find every page that names what changed: `grep -rn '<the old value or name>' docs/guide` (a version, a rule, a property), not a fixed list of pages. Change the prose, the tables and the commands; an output sample that shows the old value stays until it is captured again, and the mark says what is new. Where the change is described, mark it with a line of its own: `**From the next release:** <what changes>.` A library on the current release does not have it yet, and the mark says so.
- **A release** (the `release` skill) brings the guide up to the new version. `grep -rnF '<the old release>' docs/guide README.md docs/design` (`1.1.0`, say) lists the mentions; of those, change: the front page's release; every `<parent>` `<version>`, and `-Drevision=` and `git checkout <commit>` in a command (with the new release's commit from `RELEASES.md`), and the text describing those commands; the text in `02-getting-started.md` for a missing release; `README.md` and `build-and-test.md`'s `<parent>` block. And each `**From the next release:**` mark becomes `**Since <the release>:**`, or is dropped once the page reads right without it. What stays as it is: history (the worked example in `05-new-release.md`, the `RELEASES.md` excerpt in `08-maintainers.md`), every output sample, and each line saying which release a sample was built on, until that sample is captured again. A sample is never edited to show a version it was not built with.
