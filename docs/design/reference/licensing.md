# Licensing, copyright and contributions

This document covers:

- who holds the copyright in this repository, and how that is stated;
- the copyright header every Java file carries, and the Checkstyle rule that checks it;
- what the shipped jars carry;
- how an outside contribution is accepted under a contributor licence agreement (CLA).

Each part is marked **Built** or **Designed**, with the issue that builds it. All of it is Built (#32).

Built (#32). The user's decisions of 2026-11-21 on #32 are recorded on the issue:

- an individual CLA only, no corporate one yet;
- a copyright header on every source file, checked by a Checkstyle rule that accepts any copyright holder and any SPDX licence id;
- the first year alone in the copyright lines;
- headers on scripts too, with no check;
- a signature committed to a file in the contributor's first merge request, and checked before the squash merge by a script in the plugin.

## The licence and the copyright holder

Built (#32). The licence stays Apache 2.0 (`LICENSE.txt`, and `<licenses>` in `pom.xml`). SolisCode is not a legal entity yet, so the copyright holder is **Evan Bergstrom**.

A copyright line gives the first year alone, `Copyright 2025 Evan Bergstrom`, 2025 being the POM's `inceptionYear`. The line is never updated, so a header goes stale neither at the turn of a year nor in a child. A file added later carries the same line. The project's first year is what the line records, by the user's decision, not the file's own.

If a SolisCode entity is formed, the copyright is assigned to it, and the holder changes everywhere in one task. The CLA names Evan Bergstrom's successors and assigns as receiving its rights too ("The CLA", below), so contributions pass to an entity with the rest.

The holder is stated in these places, and they agree:

| Where | What |
|-------|------|
| `NOTICE`, at the root | `Copyright 2025 Evan Bergstrom` (below) |
| each Java file's header | the same line ("The copyright header") |
| each script's header | the same line, as a `#` comment |
| `pom.xml` | `inceptionYear` 2025, as now, and a new `<organization>`: name `Evan Bergstrom`, url `https://soliscode.com`. The Javadoc's `bottom`, set by the parent in the plugin's configuration and the site's report, prints `Copyright © 2025 Evan Bergstrom.`, the first year alone, as the headers have it. The year comes from `${project.inceptionYear}`, so a child prints its own: the plugin's own `{inceptionYear}` placeholder is left in the text, unreplaced, when the build's year is the inception year. Its default ended the range at the year of `project.build.outputTimestamp`, which Maven's super POM sets to 1980, so it printed `2025–1980`. The site's footer, from the skin, prints a range to the year of the build (`© 2025–2026 Evan Bergstrom` today), which needs no update. `passing` checks the Javadoc's line |
| `claude-plugin/.claude-plugin/plugin.json` | its `author` and `license`, as now |

`<organization>` is inherited. A child that sets none prints the same holder in its site and Javadoc, where on 0.1.12 its Javadoc prints no holder and a range that ends in 1980 (`Copyright © 2025–1980. All rights reserved.`). All three children have the same holder. A child with another holder sets its own `<organization>`, which replaces the parent's.

## `NOTICE` and `LICENSE.txt`

Built (#32). `NOTICE` is in Apache's form: the product, its copyright, and its attribution.

```text
SolisCode Parent
Copyright 2025 Evan Bergstrom

This product includes software developed by Evan Bergstrom (SolisCode, https://soliscode.com).
```

**Third-party material.** The repository bundles one third-party file: `soliscode-build-tools/src/main/resources/soliscode/javadoc/stylesheet.css`, the JDK's Javadoc stylesheet. It is copyright Oracle and licensed under the Universal Permissive License 1.0 (UPL), as its own header says, and it ships in the build-tools jar. Under the ASF's practice, a permissively licensed bundled work is named in `LICENSE`, not `NOTICE`, unless its licence asks for a notice. The UPL asks only that its text, or a pointer to it, go with the copies.

So `LICENSE.txt` keeps the Apache 2.0 text unchanged and gains a short section after it. The section is worded to be true in every copy of the file, the jars that do not bundle the stylesheet included:

- it says that the `soliscode-build-tools` jar bundles `soliscode/javadoc/stylesheet.css`, copyright Oracle, under the UPL;
- it says that the UPL's text is in `licenses/UPL-1.0.txt` in this repository, and in `META-INF/licenses/UPL-1.0.txt` in that jar.

The section is kept short, since the host names a project's licence by matching its licence file against known texts (GitLab until #45, GitHub since). Whether it still shows Apache-2.0 is looked at once it is built.

The stylesheet keeps its own header, which is left unchanged.

A later change that bundles third-party code updates the same section: that is, a change that copies such code into a shipped jar, rather than depending on it.

## The copyright header

Built (#32). Every `.java` file starts with this comment. It comes before the file's `package` line, and before the Javadoc of a `package-info.java` or `module-info.java` (Checkstyle leaves `module-info.java` out since #42, since it cannot parse a module declaration, so no rule checks that file's header):

```java
/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */
```

`SPDX-License-Identifier` is the [SPDX](https://spdx.dev/learn/handling-license-info/) way to name a licence in one line, which licence-scanning tools read. The full licence text is kept in `LICENSE.txt` alone, so each file does not need Apache's fifteen-line boilerplate.

**Scripts** carry the same two lines as `#` comments, after the shebang line if there is one. These are the tracked `.sh` and `.py` files and the extensionless git hooks under `scripts/git-hooks/`.

- Seven scripts carry the long Apache header today. They now get the short one:
  - `scripts/verify.sh`, `scripts/test-plugin.sh`, `scripts/install-git-hooks.sh`, `scripts/lib/records.sh` and `scripts/release/release.sh`;
  - the two git hooks.
- The nine `.py` files have no header today, the plugin's hooks and tests among them. They get one.
- No check enforces the script headers, by the user's decision: they are a convention, caught in review. Checkstyle reads `.java` files alone.
- This changes the convention in `CLAUDE.md` ("Scripts: ... the Apache 2.0 header").
- The child projects' `verify.groovy` and `setup.groovy` files carry no header: they are test scripts, and not shipped.

### The Checkstyle rule

Built (#32). A new rule in `soliscode/checkstyle.xml`, with the `id` `CopyrightHeader`:

- it is Checkstyle's `RegexpHeader`, at the `Checker` level;
- it runs on main and test sources alike;
- its severity is error, like every other rule.

It compares the file's first lines with five patterns, one per header line. Line 3 is named in the rule's `multiLines`. Checkstyle matches such a line zero or more times. So one `Copyright` line is required (line 2), and more may follow, one per holder (line 3).

| Header line | Pattern | So |
|-------------|---------|----|
| 1 | `^/\*$` | a block comment, not a Javadoc comment (`/**`) and not `//` lines |
| 2 | `^ \* Copyright \d{4}(-\d{4})? \S.*$` | a year or a range, then any holder |
| 3 | the same as line 2, in `multiLines` | further holders, if any |
| 4 | `^ \* SPDX-License-Identifier: \S+$` | any SPDX id, or an expression with no spaces, such as `Apache-2.0` or `MIT` |
| 5 | `^ \*/$` | the end of the comment |

Any holder and any licence id pass, by the user's decision. So neither a child with another holder, nor an entity that takes over the copyright, needs a change to the rule. The pattern accepts a range too, for a child that already writes one.

The rule does not check that the holder is right, or that the id names a real licence. Those are for a review to check, alongside the licence gate's list of licences for the dependencies.

**The message.** It names the header, in place of Checkstyle's default (`Line does not match expected header line of '<pattern>'.`). It is written for `MessageFormat`, as the file's other messages are: `''` for each quote, and `{0}` for the header pattern that the line does not match.

```text
The file must start with the copyright header: ''/*'', '' * Copyright <year> <holder>'', '' * SPDX-License-Identifier: <id>'', '' */'' (this line does not match ''{0}'').
```

**When it fires.**

- The finding is at the first line that does not match, and names the pattern it was compared with.
- A file of fewer than four lines gets Checkstyle's `header.missing` message instead. That is five header lines less the one in `multiLines`. It is given the same text, without the pattern.
- The line Checkstyle prints, from `copyright-header-finding`:

  ```text
  [ERROR] …/src/main/java/com/soliscode/it/NoSpdx.java:3: The file must start with the copyright header: '/*', ' * Copyright <year> <holder>', ' * SPDX-License-Identifier: <id>', ' */' (this line does not match '^ \* SPDX-License-Identifier: \S+$'). [CopyrightHeader]
  ```

As with the other rules, there is no suppression for one file, and a `<SuppressionSingleFilter>` for one file stays on the flags never to use.

**What it changes for a child.** Every `.java` file of a child needs the header when the child moves to the release that has the rule.

- A count of the files tracked under `src/` on 2026-11-21 found none with a header:
  - soliscode-test, 776 files;
  - soliscode-common, 252;
  - soliscode-quant, 521;
  - soliscode-market, 2,371.
- The fix is mechanical: a header prepended to each file. Each child makes it in its own task.
- The entry under `## Unreleased` and the guide's Checkstyle page say so ("Where it is said", below).

**Child projects.** `copyright-header-finding` shows the rule fail, with Checkstyle's switches set as in `checkstyle-finding`.

- These files fail:
  - in main code, a file with no header;
  - a file whose header is a Javadoc comment (`/**`);
  - a file whose header has no `Copyright` line, only the SPDX line;
  - a file whose header lacks the SPDX line;
  - in test code, a file whose `Copyright` line has no year.
- Each is reported once, by its file and line and the whole message, with the pattern it names. No other rule reports anything.
- Beside them, these files pass:
  - one with another holder and `SPDX-License-Identifier: MIT`;
  - one with two `Copyright` lines;
  - one with a range of years.
- `passing`, and every other child project, carries the header in each of its files, which shows it pass.
- Adding the header moves each file's lines down by five: the four lines and a blank one. The `verify.groovy` files that name a finding's line are updated by five: those of `complexity-cyclomatic-finding`, `complexity-npath-finding` and `method-length-finding`, and any other the build shows.

## The shipped jars

Built (#32). This repository ships four jars:

- `soliscode-build-tools`;
- `soliscode-architecture`;
- `soliscode-performance-api`;
- `soliscode-performance-maven-plugin`.

Each carries `META-INF/LICENSE.txt` and `META-INF/NOTICE`, as Apache 2.0 asks of a redistributed work (section 4). The build-tools jar also carries `META-INF/licenses/UPL-1.0.txt`, for the stylesheet it bundles.

**How they are copied.** Each module's POM copies the root's `LICENSE.txt` and `NOTICE` (and, in build-tools, `licenses/UPL-1.0.txt`) into `${project.build.outputDirectory}/META-INF/`.

- It does so with a `maven-resources-plugin` execution of its own, `soliscode-legal`, at `process-resources`. `<resources>` would replace the module's default resource directory. The plugin copies a file under its own name, so the licence is `META-INF/LICENSE.txt`, as the root's file is named.
- The execution is in the modules' POMs, not in the parent's `<build>`, which a child inherits: a child's files are its own to ship.
- `soliscode-performance-fixtures` is left out, since it is never installed outside `target/it-repo`. The parent is a POM, with no jar.

**The check.** A child project, `shipped-jars-legal`, checks that every shipped jar has them.

- Its `verify.groovy` opens each of the four jars in the invoker's test repository (`target/it-repo`), at this build's version, as the invoker installed them.
- It checks that `META-INF/LICENSE.txt` and `META-INF/NOTICE` are there, and are byte for byte the root's `LICENSE.txt` and `NOTICE`. It checks the UPL file in build-tools the same way.
- So a missing execution, a wrong output directory, or a later `<resources>` change fails the full verify.

## The CLA

Built (#32). `CLA.md` is the **SolisCode Individual Contributor License Agreement**, at **version 1.0**. It is adapted from the Apache Software Foundation's Individual Contributor License Agreement (ICLA). Under it, a contributor keeps the copyright in their contribution, and grants two licences.

- **A copyright licence**: perpetual, worldwide, non-exclusive, no-charge, royalty-free and irrevocable. It covers reproducing their contribution, preparing derivative works of it, displaying and performing it publicly, sublicensing it and distributing it, under any terms, open source or not. This is what lets the project be relicensed, or offered under a commercial licence, later.
- **A patent licence** of the same kind, for the claims their contribution infringes. As in the ICLA, it ends for anyone who sues over the contribution.

The contributor states:

- that the contribution is their original work, and theirs to grant;
- that their employer has waived its rights or given permission, where it has rights in their work;
- that they will submit any third-party material separately, marked as such, with its licence.

The rights go to **Evan Bergstrom, and Evan Bergstrom's successors and assigns**, so that they pass to a SolisCode entity with the copyright.

There is no corporate CLA yet, by the user's decision. `CONTRIBUTING.md` asks someone contributing for an employer to get in touch first, so that one can be arranged then.

The text is a template adapted from the ICLA, not legal advice. A lawyer reviews it before the first outside contribution is accepted, and again when an entity is formed. `CLA.md` says so at its top, and its `Version 1.0` line is the one the check reads.

A changed text is a new version (`1.1`, `2.0`). A contributor signs the new version before their next contribution is merged.

## Signing

Built (#32), by the user's decision of 2026-11-21. GitLab has no CLA service like GitHub's CLA Assistant, and this repository has no CI that could check one (its one pipeline, since #34, only publishes the Javadoc). So a signature is a committed row, checked when the branch is merged. Since #45 the repository is on GitHub, and a signature stays a committed row, checked the same way ([github.md](github.md), section 1).

**`CLA-SIGNATURES.md`**, at the root, holds two tables:

- **Copyright holder**: the copyright holder's commit emails. The holder signs nothing.
- **Signatures**: one row per contributor, with:
  - their name;
  - the email they commit with;
  - their GitHub username;
  - the CLA version;
  - the date;
  - the pull request they signed in.

**How a contributor signs.**

- They add their row in their first pull request, in a commit of its own whose message says `I have read and agree to the SolisCode Individual CLA, version 1.0.`
- That commit, made from their GitHub account, is the signature.
- `CONTRIBUTING.md` says how. The pull request template, `.github/pull_request_template.md` (`.gitlab/merge_request_templates/Default.md` until #45), has a checkbox for it and links to the CLA.
- A contributor who cannot commit a signature (an employer's rule, say) signs `CLA.md` and sends it by email. The maintainer adds their row, marked `by email`, in a commit on the branch.

**How the evidence survives the squash.** `soliscode:commit-and-merge` squashes a branch into one commit, made by the maintainer, so the signing commit itself does not reach `main`. Three things keep the record:

- The row names the pull request (`#N`), where the discussion stays. The signing commit itself is not relied on after the merge: it is on the contributor's fork and the pull request's ref, neither of which this repository's history keeps. (On GitLab, before #45, a closed merge request's head ref was removed after 14 days.)
- The squash commit carries a `Co-Authored-By: <name> <email>` trailer for each contributor whose commits it holds. This credits them in `main`'s history, so that it does not read as the maintainer's work alone.
- The squash commit also carries the evidence itself, on `main`, for each contributor:
  - a line `CLA: <name> <email> signed version <N> in !<M>, commit <hash>, <author> <author's email>, <date>`, for the commit that added their row, by email for a row marked `by email`;
  - below it, the signing commit's message, quoted whole, with its agreement statement.

  So the record survives the pull request's refs and the task branch alike. The maintainer's local task branch, which `soliscode:commit-and-merge` never deletes, keeps the commit too. The check prints these lines, and the trailers above ("The check", below).

**An outside pull request.** A contributor's pull request enters `soliscode:commit-and-merge` as follows:

- The maintainer fetches it as a local task branch: `git fetch origin pull/<M>/head:T-####-<slug>`.
- They work it as any task (review, gates), and merge it with the skill.
- The squash commit is not the pull request's own commit, so GitHub does not mark the pull request merged. The skill closes it with a comment naming the squash commit: `gh pr close <M> --comment <text>`.
- `CONTRIBUTING.md`'s section for maintainers says so. `soliscode:commit-and-merge` does it in its step 4, when the branch came from a pull request.

**Known gap.** A commit's email can be set to anything, so the check proves only that an email is listed. The maintainer checks by hand that the pull request comes from the account its row names.

Electronic signing (the E-SIGN Act in the United States, eIDAS in the EU) is one of the points for the lawyer's review.

### The check

Built (#32). The check is `check_cla.py`, in the plugin, under `claude-plugin/skills/commit-and-merge/scripts/`. It is there in place of the `scripts/check-cla.sh` first decided, by the user's decision on the design review:

- the check is the same in every SolisCode project that adopts the CLA;
- the merge that runs it is the plugin's `soliscode:commit-and-merge`;
- a plugin script is tested by `scripts/test-plugin.sh`, which `verify.sh` runs.

It is Python, run with `python3 -I`, as the plugin's other scripts are.

Run `python3 -I check_cla.py [--merge-request <M>] [--confirmed] <base> <branch>` from the repository's root. `<base>` is `main`, just updated by the skill's `git pull --ff-only`. `--merge-request <M>` says the branch was fetched from pull request `#M` (a merge request `!M` before #45).

A commit's email is not proof of who made it: anyone can set one. So the check does not try to establish identity from emails, by the user's decision of 2026-11-21, after review rounds that kept finding ways around a check that did. It refuses what it can tell is wrong. Everything else it lists, for the maintainer to confirm in person. The maintainer is the copyright holder, the one who pushes `main`.

1. **No CLA yet.** If `<base>` has no `CLA-SIGNATURES.md` at the root, the project has no CLA yet, and the check exits 0.
   - If the branch adds the file, its `CLA.md` must have a version of numbers, such as 1.0, which every later merge needs; otherwise the check fails. Then it prints that the branch adopts the CLA, that checking starts after this merge, and that nothing on the branch was checked. This covers #32's own merge, and each child's merge that adopts the CLA.
   - Otherwise it prints that the project takes no CLA.
2. **What it reads.** A base or branch that does not resolve to a commit fails the check, since it would otherwise read as a project with no CLA. It reads `CLA.md`'s `Version` line and the holder table from `<base>`. Where `<base>` has `CLA-SIGNATURES.md` but no `CLA.md`, or a `CLA.md` with no `Version <N>` line, the check fails. It reads the Signatures rows from `<base>` and from the branch's tip, so that a first pull request's own row counts. What the branch changed in the two files is taken from the merge base (`git merge-base <base> <branch>`) to the tip. So a row that reached `<base>` after the branch forked is not taken for a removal.
3. **Who wrote the branch.** It collects every email in the commits of `git rev-list <base>..<branch>`, merge commits included: each commit's author, and each `Co-Authored-By:` trailer, read by git's own trailer parser (`%(trailers:key=Co-Authored-By)`), so that such a line quoted in a message's body does not count. The trailer key and the emails are compared without regard to case. The addresses of the AI assistants this work uses are left out, since their output is the copyright holder's to commit: today, `noreply@anthropic.com` alone.
4. **What it refuses** (exit 1), naming each:
   - an email from step 3 that is not in the holder table and has no row at the current version, in `<base>` or added on the branch. The message says what to do: sign at the current version, as `CONTRIBUTING.md` says;
   - a change to `CLA.md`'s text under a version that is not after `<base>`'s, compared as numbers (1.10 after 1.9): a changed text is a new version ("The CLA", above), so that a signature is never read as assent to a text it did not see. Comparing with `<base>` stops two branches that each raise the version from merging under one number, and an old number from being reused. A version that is not numbers is refused, in `<base>` too. A branch whose `CLA.md` is `<base>`'s own, word for word, changes nothing. `--confirmed` does not override this;
   - a change that leaves `CLA.md` without a `Version <N>` line, or removes it, while the CLA stays adopted: every later merge would fail on it;
   - a row the branch adds, or whose version it raises, whose adding commit's message lacks the agreement statement for the row's version, word for word: `I have read and agree to the SolisCode Individual CLA, version <N>.` A row marked `by email` is the exception. The adding commit is the branch's earliest commit whose diff of `CLA-SIGNATURES.md` adds a line with the row's email at its version; a later commit may correct the row's other columns.
5. **What the maintainer confirms** (exit 2). The check lists each of these, if any:
   - **every row the branch adds or renews**, on any branch, with its adding commit, that commit's author, and the commit's whole message, which the squash commit will quote. The maintainer confirms that the person the row names signed it, and that the message says nothing it should not (a `Closes #N`, say);
   - **on a branch from a pull request**, every commit with its author and each of its `Co-Authored-By:` names and emails. For each contributor (an email not in the holder table), the check lists the commits that name them and the row that signs for them. The maintainer compares these with the pull request's author, which the skill shows (`gh pr view <M>`). They confirm, for each contributor, that the commits that name them are theirs and the row is their signature, and that commits under the holder's email are the holder's own;
   - a row marked `by email`: that the signed CLA was received;
   - a branch that removes `CLA-SIGNATURES.md`, listed first: every later merge then takes no CLA, so the maintainer confirms the CLA is being retired. Retiring the CLA removes `CLA-SIGNATURES.md` and keeps `CLA.md` as it is, since a branch that leaves `CLA.md` without a version is refused;
   - any change to the two files other than an added row or a raised version: a change to `CLA.md`, to the holder table or to a row, or a removed row.

   The skill puts the list to the user. On their word, it runs the check again with `--confirmed`, which accepts the list. Exit 0 is a pass, 1 a failure, and 2 a list to confirm. Only the skill's text makes the user's word come before `--confirmed`: no hook enforces it.
6. **What it prints for the commit.** On a pass, it prints the lines the skill adds to the squash commit's message:
   - a `Co-Authored-By:` trailer for each email from step 3 that is not the holder's;
   - for every row added or renewed on the branch, a `CLA:` line, `CLA: <name> <email> signed version <N> in !<M>, commit <hash>, <author> <author's email>, <date>`. Below it comes the adding commit's message, each line prefixed with `> `. A `by email` row gets `by email, confirmed by the maintainer` in place of the quote; <!-- markdownlint-disable-line MD038 -->
   - for a returning contributor, whose row is in `<base>`, a line `CLA: <email> signed version <N> earlier (CLA-SIGNATURES.md)`.

   The `CLA:` lines and quotes go in the message's body, and the trailers in its last paragraph. Git reads trailers from the last paragraph alone, so a quoted message's own trailers are never read as the squash commit's.

**Where the skill runs it.** `soliscode:commit-and-merge` runs it in step 3:

- after `git checkout main && git pull --ff-only`, and before `git merge --squash`;
- so that `main` is current, and step 2's commit (a `by email` row, say) is on the branch;
- as `python3 -I "${CLAUDE_PLUGIN_ROOT}/skills/commit-and-merge/scripts/check_cla.py" main <branch>`, with `--merge-request <M>` for a branch fetched from a pull request.

The skill stops on a failure. On exit 2 it asks the user, as step 5 says. It adds what the check prints to the squash commit's message. If `git merge --squash` reports a conflict in `CLA.md` or `CLA-SIGNATURES.md`, the skill stops and asks the user. In that case the branch is brought up to date, and the check runs again on it, before the merge.

**Tests.** They are in `claude-plugin/tests/test_cla.py`. Each builds a small git repository in a temporary directory, and they cover:

- no CLA file;
- a branch that adds `CLA.md` and `CLA-SIGNATURES.md` to a base without them (adopted, nothing checked), and one that adopts it at a version that is not numbers (refused);
- `CLA-SIGNATURES.md` in the base, and `CLA.md` missing or with no `Version` line (refused);
- a holder's own branch (pass, nothing to confirm);
- a contributor who signed in their own commit with the statement, on a pull request branch (exit 2 listing the commits and the row, then a pass with `--confirmed`, its `CLA:` line, quote and trailer printed);
- an unsigned contributor, and one signed at an older version (refused);
- a row added without the statement (refused), and one marked `by email` (exit 2);
- a renewal with the statement for the new version (exit 2, then signed with `--confirmed`), and one without (refused);
- a row added with its statement, then corrected in a later commit (exit 2, then signed with `--confirmed`);
- a returning contributor whose row is in the base (a `CLA: ... earlier` line);
- a branch that changes the holder table or a row, or removes one (exit 2);
- a branch that changes `CLA.md`'s text and its version (exit 2), and one that changes the text but keeps the version (refused, with `--confirmed` too);
- a signature row added on a local task branch, without `--merge-request` (exit 2, the row listed);
- a pull request branch whose commit names a second person in a `Co-Authored-By:` trailer (exit 2, both listed with their commits and rows);
- a pull request branch whose commits all claim the holder's email (exit 2, each commit listed);
- a row that reached the base after the branch forked, missing from the branch's tip (not a removal);
- a `Co-Authored-By:` trailer, the assistant's and a person's, in mixed case;
- a merge commit on the branch;
- a base or branch that does not resolve (refused);
- a branch that changes `CLA.md`'s text under a version `main` already has (refused), and one that leaves it without a `Version` line or removes it (refused);
- a `Co-Authored-By:` line in a message's body, not its trailers (not counted);
- an old version number reused for new terms (refused), 1.10 after 1.9 (accepted), a branch carrying `main`'s own text (no change), and `CLA-SIGNATURES.md` removed (exit 2);
- a signing message with more than the statement, shown whole in the list to confirm.

## Where it is said

Built (#32).

- **`CONTRIBUTING.md`** says:
  - how to propose a change: an issue first, then a pull request;
  - the gates a change must pass (`scripts/verify.sh`);
  - the header;
  - the CLA, and how to sign it;
  - the note for employers;
  - a section for maintainers, on taking a pull request in ("Signing", above).
- **`README.md`**'s "Licence" section links `LICENSE.txt`, `NOTICE`, `CONTRIBUTING.md` and `CLA.md`.
- **These name the new files**:
  - `CLAUDE.md`'s table of where things are, and its conventions;
  - `architecture.md`'s table of modules (build-tools' contents, with `META-INF/`);
  - the guide's maintainers' chapter;
  - `claude-plugin.md` (the check, in `soliscode:commit-and-merge`).
- **The guide's pages with a whole Java file or a Checkstyle finding's output** carry the header, or the output's new line numbers:
  - `02-getting-started.md`;
  - `03-gates/checkstyle.md`, which also describes the rule;
  - `04-everyday-work.md`;
  - `05-new-release.md`, which also says what a child fixes when it moves;
  - and any other page the guide's search for `package ` shows. <!-- markdownlint-disable-line MD038 -->
- **`RELEASES.md`**, under `## Unreleased`, has four entries for what a child sees:
  - the header rule, and the counts above;
  - the inherited `<organization>`, and what the footer and Javadoc now print;
  - the CLA check in `soliscode:commit-and-merge`, a no-op without `CLA-SIGNATURES.md`;
  - `META-INF/LICENSE.txt` and `NOTICE` in the jars it depends on.
