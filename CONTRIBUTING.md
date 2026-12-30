# Contributing

Thank you for wanting to help with soliscode-parent, the shared build of the SolisCode Java libraries. This page says how a change is proposed, what it must pass, and how to sign the contributor licence agreement (CLA) that every outside contribution needs.

> **Not open yet.** The CLA is a template awaiting a lawyer's review ([`CLA.md`](CLA.md)). Until that review is done, no contribution from anyone other than the copyright holder is merged. Issues and discussion are welcome now.

## Proposing a change

1. **Open an issue first** in [soliscode/soliscode-parent](https://github.com/soliscode/soliscode-parent/issues), saying what you would change and why. A change to a gate (making one stricter or looser, a new Checkstyle rule, a new managed version) is the maintainer's decision, so it is settled on the issue before any code is written.
2. **Make the change on a branch** of your fork, and open a pull request that names the issue.
3. **Pass the verify**, `scripts/verify.sh`, from the repository's root, with Java 25, Maven 3.9 or later and Claude Code (`claude`) on the `PATH`, git 2.41 or later, and `uv`, Node.js, `osv-scanner` and `gitleaks` (`brew install uv node osv-scanner gitleaks`) and Python 3.11 or later for the script checks. Where your branch changes anything the build reads, it builds every module and the child projects that show each gate pass and fail; where it changes only the plugin, scripts outside the build or documents, it runs their tests alone. `scripts/verify.sh --full` builds everything whatever changed. [`CLAUDE.md`](CLAUDE.md) and [the user guide's chapter for maintainers](docs/guide/08-maintainers.md) say how the build works.
4. **Start every new source file with the copyright header.** Java files:

   ```java
   /*
    * Copyright 2025 Evan Bergstrom
    * SPDX-License-Identifier: Apache-2.0
    */
   ```

   Scripts carry the same two lines as `#` comments, after the shebang line if there is one. Checkstyle fails a Java file without the header.

## Signing the CLA

Every outside contribution needs a signed [SolisCode Individual Contributor License Agreement](CLA.md), at its current version, before it is merged. Under it you keep the copyright in your contribution and grant the project a licence to use it, including under other licences later. Read it before you sign.

To sign, in your first pull request:

1. Add your row to the Signatures table in [`CLA-SIGNATURES.md`](CLA-SIGNATURES.md): your name, the email you commit with, your GitHub username, the CLA's version, the date, and your pull request's number (`#N`).
2. Commit that change **on its own**, from the email in your row, with this message, word for word for the version you sign:

   ```text
   I have read and agree to the SolisCode Individual CLA, version 1.0.
   ```

3. Tick the CLA box in the pull request's description.

That commit is your signature. You sign once; a later pull request needs nothing more, unless the CLA has a new version by then, when you sign again by raising your row's version in the same way.

**If you cannot commit a signature** (your employer's rules, say), sign a copy of `CLA.md` and send it by email to <evan.bergstrom@icloud.com>. The maintainer adds your row, marked `by email`.

**If you are contributing for your employer**, or your employer may have rights in your work, get in touch before you start: a corporate agreement may be needed, and there is none yet.

## For maintainers: taking a pull request in

Merges to `main` are squash commits made with the `soliscode:commit-and-merge` skill, so a pull request is not merged on GitHub itself:

1. Fetch it as a local task branch: `git fetch origin pull/<M>/head:T-####-<slug>`.
2. Work it as any task: review it, run the gates.
3. Merge it with the skill, passing the pull request's number. Its CLA check (`check_cla.py`, [licensing.md](docs/design/reference/licensing.md), "The check") lists the commits, their authors and co-authors, and the rows that sign for them. Compare them with the pull request's author (`gh pr view <M>`) before you confirm.
4. The skill then closes the pull request with a comment naming the squash commit.
