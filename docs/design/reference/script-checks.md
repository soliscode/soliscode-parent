# The script checks

Built (#52). The gates that Maven does not run: known vulnerabilities, secrets, and the linting of scripts, documents and workflows. One script, `scripts/checks.sh`, runs them all. They replace OWASP Dependency-Check, whose `dependency-check` profile, version property and guide page are removed.

The user's decisions on #52 (2026-12-29) settle how a child gets them, where the tools come from, how strict they are and what the approval hook asks about. They are named where they apply below.

## 1. What runs, and when

| Command | What it checks | Run by |
|---|---|---|
| `scripts/checks.sh lint` | Shell scripts, Python, documents, workflows (section 4) | `scripts/verify.sh`, in every run: `--iterate`, a scoped merge, a full merge, `--release`. Before Maven, beside the scripts' tests |
| `scripts/checks.sh ready` | That OSV-Scanner is there, new enough, and answers for one known package | `scripts/verify.sh`, in every full run, and `release.sh`, before Maven: a lost network should not cost a half-hour build |
| `scripts/checks.sh vulnerabilities <bom.json>` | Every resolved dependency of the reactor (section 2) | `scripts/verify.sh`, in every full run (a merge's and a release's), after Maven; `scripts/release/release.sh`, after its build and before anything is tagged |
| `scripts/checks.sh secrets-staged` | What a commit adds (section 3) | `scripts/git-hooks/pre-commit`, before anything else; `scripts/release/release.sh`, before its own commit |
| `scripts/checks.sh secrets-push <remote> <local commit> <remote commit>` | The commits a push sends (section 3) | `scripts/git-hooks/pre-push`, for a push to `main` |
| `scripts/checks.sh secrets-history` | Every commit of every branch and tag here (section 3) | `scripts/release/release.sh`, before it builds |

- The script takes one command, has no option that skips or narrows a check, and reads no such setting from the environment: it clears `SHELLCHECK_OPTS`, `GITLEAKS_CONFIG`, `GITLEAKS_CONFIG_TOML`, `ZIZMOR_CONFIG`, `MYPYPATH` and every `RUFF_*`, and names each configuration file on the command line. Where a tool would still merge or prefer a file of its own (`.markdownlint*`, in any directory but `scripts/checks/`), the script refuses such a file, one that git ignores included. cspell gets `--no-config-search` and an empty home directory, since it merges a settings file from the user's. npm and Node.js then see no settings of the user's either: a registry or proxy in `~/.npmrc`, or a version manager's choice of Node.js. That can make the check fail, not pass. zizmor gets `--no-config`.
- A tool that is missing, too old or fails for any other reason fails the check. Nothing is reported as passed that did not run.
- Each linter prints how many files it read. One with no file to read says `no files` and passes: a child may have no Python or no workflow. A failed listing (`git ls-files`) fails the check, and a test asserts that here every linter has files.
- **A scoped merge has no vulnerability check**, unless the last scan found something (below). No path on its list can change a dependency, and it starts no Maven to resolve them. A vulnerability published since the last full run is then found by the next one, at the latest by the release's own scan.
- **What a record stands for.** A verify's record names a tree, and until now the result depended on the tree alone. A vulnerability can be published the day after. So `release.sh` scans again, the SBOM of the very build it installs, and a scan of either script's build that finds something removes the tree's older record.
- **The marker.** `verify.sh` and `release.sh`, for the SBOM of the build they just made, leave a marker when the scan finds something: `vulnerability-found`, beside the records, shared by the clone's worktrees. While it is there `verify.sh` runs a merge's verify in full, whatever changed, so a scoped run cannot make the tree green again without a scan. Only such a scan that passes removes it; one that could not finish changes nothing. `checks.sh vulnerabilities` run by hand, of any file, does neither. So while a finding has neither a fix nor an accepted exception, nothing merges from this clone, a change to the documents included, and the reason `verify.sh` prints says so.
- **One lock.** Noting a scan's result (the marker, and the removal of the tree's record) and writing any record are each one step under one lock, `verified/.lock` (`records.sh`: `locked`, `note_scan`, `publish_record`), which replaces the lock per tree of #43. The write looks for the marker again under it, and writes nothing if it is there. So a run in another worktree that chose its scope before the finding cannot record green after it, unless another build's scan has passed in between (below). A full run is refused too if another worktree found something after its own scan passed: a repeat build, and rare.
- **What stays open:**
  - A merge may rest on a record made before the vulnerability was published. A branch that adds a library can then bring the vulnerability to `main`; the next full run, or the release's own scan, finds it.
  - A passing build's scan, of any tree, removes the marker, so a branch without the fix can then be scoped again. It changes no dependency, so the vulnerability is one `main` already has.

## 2. Known vulnerabilities

**The list of dependencies.** Maven writes it, not OSV-Scanner. The scanner's own reading of a `pom.xml` leaves test dependencies out (its documentation, "Transitive dependency scanning"), and resolves versions with a resolver of its own, not Maven's. So `verify.sh`, and `release.sh` for its own build, add one goal to their Maven run, after `verify` or `install`:

```bash
mvn -B … -Dcyclonedx.skipNotDeployed=false -Dcyclonedx.skipAttach=true -DincludeTestScope=true \
    -DoutputReactorProjects=false clean verify org.cyclonedx:cyclonedx-maven-plugin:makeAggregateBom
```

It writes one CycloneDX file for the whole reactor, `target/bom.json`, every scope included, at the version the parent already manages for a deploy's SBOM (#51). `skipNotDeployed` is false because no build but a deploy counts as deployed. The file is not attached and not published. It is a goal of the same run, not a second one, so that a module's dependency on another module resolves from this build. Tried here: 71 components, none known to be vulnerable. The run needs `clean`, so that the file is always this build's.

**The scan.** `osv-scanner scan source -L target/bom.json --config osv-scanner.toml --format json`. The script reads the result itself:

- **High and Critical fail**: a score of 7.0 or more, from the group's `max_severity`.
- **A finding with no score fails too**, unless each of its advisories rates it `LOW` or `MODERATE`. A malicious package's entry (`MAL-…`) has no score, and an unrated finding cannot be shown to be below High.
- Anything lower is printed and passes.
- `release.sh` scans after its build has installed the release into the local repository, as it compares its two builds. A finding then leaves the version there, with no tag, and the next run replaces it.
- The scanner's exit status must be 0 (nothing found) or 1 (something found). Any other fails: 127 is an error, a lost network among them, and 128 is a file with no packages, so an empty list never passes. The status and what was read must agree: 1 with no finding read, or 0 with one, fails, in case a newer scanner writes another format.

**The exit status.** `checks.sh vulnerabilities` exits 0 for a pass, 3 for a finding that fails, and 1 when it could not finish. The callers rely on the difference: only a 3 leaves the marker and takes back a record.

**What is sent.** The scanner asks `api.osv.dev` about each package by name and version. These are public coordinates; no source or path is sent. A full verify therefore needs the network.

**Accepting one.** An entry in `osv-scanner.toml`, at the root, with the user's approval. The script allows one form, `[[IgnoredVulns]]` with `id`, `reason` and, if wanted, `effectiveUntil`, and refuses every other key: `[[PackageOverrides]]` can silence a package, or all of Maven, for findings nobody has seen. It prints what was accepted, and how many libraries the list has, so that one cut short shows. It reads the file with Python's `tomllib`, so it needs Python 3.11. The approval hook asks before an edit of the file (section 6).

**What it does not see:** the Maven plugins a build runs and the annotation processors it compiles with (ErrorProne, NullAway), which the SBOM leaves out; a version the parent manages that no module here uses, which the child that uses it finds; and jars a dependency has shaded into itself. A child's own configuration of the SBOM plugin wins over the `-D` flags, and could narrow the list; a review looks for one.

## 3. Secrets

gitleaks, with `.gitleaks.toml` at the root, which extends its default rules.

- **At each commit**, the pre-commit hook scans what is staged, before it builds and before it writes its record. It refuses if `.gitleaks.toml` or `.gitleaksignore` differs from what is staged, by their contents, since git can be told to say nothing of a change: the scan reads the working copy's. The history's scan compares them with `HEAD`.
- **At a push to `main`**, the pre-push hook scans every commit it sends, beside its check of the records. For a branch new on the remote that is its whole history: what this clone remembers of the remote's branches may be out of date. It takes `.gitleaks.toml` and `.gitleaksignore` from the commit pushed, not from the working copy: it scans the git directory, since gitleaks reads a `.gitleaksignore` in the directory it scans whatever its option says, and refuses one in the git directory itself. A pushed commit with no `.gitleaks.toml` fails; one with no `.gitleaksignore` is normal. The staged scan alone would miss a secret committed with `--no-verify` and then amended with the hook, since the amended commit stages nothing new.
- **At a release**, `release.sh` scans every commit reachable from any ref, after its checks of the version and the record and before it builds. It refuses a shallow clone, whose history is cut short. Then it scans what its own commit adds, before it commits: the changes come from a file outside the repository, and the pre-push hook does not read a push of a tag.
- The last two read a merge commit too, against its first parent (`--diff-merges=first-parent`): git shows no change for one otherwise, and a secret added in the merge itself would pass.
- Each prints a finding with its secret redacted, and ignores `gitleaks:allow` comments (`--ignore-gitleaks-allow`): an exception is made in a file the approval hook watches, or not at all.
- **gitleaks exits 0 when its `git` fails** (seen with 8.30.1: a bad revision, a missing object). So the status is not enough. The script also runs the same `git log -p` or `git diff --staged` itself, which must succeed, and fails if gitleaks logs an error. A scan of a push or the history also fails if gitleaks read no commit though git's own log adds a line of text. A commit that only deletes, renames or changes the mode of a file, or changes a binary one, adds none, and gitleaks counts none.

- **git's settings and attributes** decide what gitleaks sees, since it reads what git prints. Colour (`color.ui=always`) hides every line, `log.showRoot=false` the first commit, and a `-diff` attribute the files it names; each made a scan pass over a planted token (found by the code review). So the script overrides those settings (`GIT_CONFIG_COUNT`), clears every `GIT_*` variable but those that say where the repository is (`git -c` reaches a hook in one), leaves out the system's attributes, grafts and replaced objects, puts the empty tree in place of every `.gitattributes` (`GIT_ATTR_SOURCE`, which needs git 2.41), and refuses a clone whose own `info/attributes` has `diff` or `binary`.

**The exception here.** gitleaks takes the performance gate's host key for an API key. A host key names a machine's processor, memory, system and JDK, and ends in eight hexadecimal digits. There were 20 hits over 170 commits on 2026-12-29, all in the child projects' fixtures, and no other hit. `.gitleaks.toml` allows a match of the rule `generic-api-key` only where all of these hold (`condition = "AND"`; the default is either):

- the path is a baseline, `src/performance/baselines/*.json`, or `performance-passing/verify.groovy`;
- the match is a field `hostKey`, or `host.key ==`, with a value of a host key's form, `[a-z0-9]+(-[a-z0-9]+)+-[0-9a-f]{8}`, between its quotes, so that a longer value does not match.

This entry is itself an exception, so it is the user's to approve before the merge.

## 4. The linters

Each runs on the files git knows and those it would add (`git ls-files --cached --others --exclude-standard`), so a new file is checked before it is staged. They run at the same time, each to a log of its own, and every failure is printed, not the first alone.

| What | Tool | Files | Settings |
|---|---|---|---|
| Scripts | ShellCheck 0.12.0 | Under `scripts/`: `*.sh`, and files whose first line names `sh` or `bash` (the git hooks) | Every level, but SC2016 (a `$` in single quotes, which is meant) and SC1091 (a sourced file it cannot find) |
| Python | Ruff 0.17.8, `check` and `format --check` | Every `*.py` | The default rules, 120 columns, Python 3.11 |
| Python | mypy 2.5.0 | Every `*.py` | `--strict`, Python 3.11 |
| Documents | markdownlint-cli2 0.25.0 | `*.md` at the root and under `docs/` | The default rules, but MD013 (line length) and MD060 (table style); MD024 allows a heading repeated under another parent |
| Documents | cspell 10.7.0 | The same | US and British English and its software dictionaries, plus the project's words; code spans, code blocks and URLs are not read |
| Workflows | actionlint 1.7.12 | `.github/workflows/` | The defaults, with ShellCheck on each `run:` step |
| Workflows | zizmor 1.34.0 | `.github/workflows/` | The defaults, offline |

- **`doc-templates/`** is not linted: its pages hold placeholders. A child lints them once they are filled in.
- **actionlint** runs ShellCheck only if it finds it, and says nothing if not, so the script names the pinned one, and a test has a workflow whose only fault is in a `run:` step.
- **Python inside a shell script** (a here-document) is read by none of them.
- **An exception in a file** (`# shellcheck disable=`, `# noqa`, `# type: ignore`, `<!-- markdownlint-disable-line -->`, `cspell:ignore`, `# zizmor: ignore`) is allowed with its reason beside it, and is for a review to judge.

**Where the tools come from** (the user's decision). The linters are pinned in the script and fetched on first use: ShellCheck, Ruff, mypy, actionlint and zizmor by `uvx`, from PyPI; cspell and markdownlint-cli2 by `npx`, from npm. `shellcheck-py` and `actionlint-py` are community packages of the official programs. `actionlint-py` downloads the program from its GitHub release when it is installed.

- A pinned tool still has dependencies of its own, cspell's dictionaries among them, which would move. Both launchers get one cut-off time as well (`uvx --exclude-newer`, `npx --before`), so every machine resolves the same set. Changing a version moves the cut-off with it. npm's launcher keys its cache by the tool's version, not by the cut-off, so it gets a cache of its own, named for the cut-off, in the clone's `.git/soliscode/`.
- OSV-Scanner and gitleaks come from Homebrew. The script requires at least the versions it was tested with, 2.8.1 and 8.30.1. Newer ones are taken as they come: what they find depends on data that changes daily, or on rules that should be the newest.
- So the prerequisites gain git 2.41 or later, `uv`, Node.js with `npx`, `osv-scanner` and `gitleaks`. Python's minimum moves from 3.10 to 3.11.
- **The network.** Each launcher is tried offline first, from its cache, and fetches only when that fails. A small probe (`--version`, or an empty program) tells the two apart, not the linter's own status. So the linters need the network once for each set of versions; the vulnerability scan needs it every time.

## 5. The files, and what a child copies

| File | Whose |
|---|---|
| `scripts/checks.sh` | Shared: a child copies it unchanged |
| `scripts/checks/`: `shellcheckrc`, `ruff.toml`, `mypy.ini`, `.markdownlint-cli2.jsonc`, `cspell.json`, `osv_report.py` (reads the scan's result), `actionlint.yaml` (empty), `words-soliscode.txt` (names the SolisCode projects share) | Shared, the same |
| `scripts/tests/test-checks.sh` | Shared, the same |
| `.gitleaks.toml` | The project's: it starts from this one, whose baseline exception holds for every child |
| `osv-scanner.toml` | The project's: it starts empty |
| `cspell-words.txt` | The project's own words |

A child cannot inherit a script through its POM. By the user's decision it copies these, as it does `publish-javadoc.sh`, in a task of its own, from the tag of its parent's release. It adds:

1. the files above;
2. `scripts/checks.sh lint` and `scripts/checks.sh vulnerabilities target/bom.json` in its `verify.sh`, with the goal of section 2 in its Maven run, and `scripts/checks.sh ready` before it;
3. `scripts/checks.sh secrets-staged` first in its pre-commit hook, `secrets-push` in its pre-push hook; and in its `release.sh`, `ready` and `secrets-history` before the build, the goal of section 2 in its Maven run, with `clean`, `vulnerabilities` before it tags, and `secrets-staged` before it commits;
4. the prerequisites of section 4, in its developer guide.

When it moves to a later release it copies the shared files again: `git diff v<old> v<new> -- scripts/checks.sh scripts/checks scripts/tests/test-checks.sh` shows what changed. `RELEASES.md` names them, and names `publish-javadoc.sh`, `pages-site.sh` and `pages.yml` if the linters change any of them in this task: a child copies the three together.

Nothing in the parent checks that it did. Until it does, a child has no check for known vulnerabilities, since the `dependency-check` profile is gone. Maven then answers `-P dependency-check` with a warning that no such profile exists, and builds on.

## 6. The approval hook

By the user's decision it asks before an edit of, or a shell command that writes to, `osv-scanner.toml`, `.gitleaks.toml` or `.gitleaksignore`: the files that accept a vulnerability or a secret. The linters' settings and word lists are left to review.

No flag is added. The new checks have none, and those #52 names are asked about since #48 (`mutastic.skip`), #50 (`spotbugs.`) and #51 (`japicmp.`); Spotless was dropped with #49. A test names each of them. `git commit --no-verify` skips the staged scan, and is not on the list: the pre-push scan covers it.

**The order of the work.** An edit of the hooks, their settings, the `commit-and-merge` skill or the approval list is made with the user present (`CLAUDE.md`). So these come last, and the branch is not merged until they are in.

## 7. This repository

- `scripts/lib/scope.sh` puts `scripts/checks/`, `.gitleaks.toml` and `cspell-words.txt` on the scoped list: the scoped run's linters or the hook read them. `osv-scanner.toml`, `scripts/checks.sh` and `scripts/checks/osv_report.py` are not on it, since only a full run scans; the last is matched before its directory is.
- `scripts/tests/test-checks.sh` shows each check failing on a finding and passing without it, in throwaway repositories:
  - one bad file for each linter, a stray configuration file, a failed listing;
  - a planted random token, staged, in a push, in history, added in a merge commit, behind a `gitleaks:allow` comment, and committed with `--no-verify` then amended; a broken history; a push that only deletes a file, or changes a binary one, passing; an exception file in the working copy that the pushed commit lacks; and three near misses of the exception (another field in a baseline, a `hostKey` elsewhere, a `hostKey` whose value is no host key);
  - with a stub in place of the scanner: High, Critical, unrated, Medium, accepted, accepted without a reason, both forms of `PackageOverrides`, an error, an empty list, and a status that disagrees with the result.
- The callers are tested too: a failed scan leaves no pre-commit record, a failed history or vulnerability scan leaves nothing tagged (`test-release.sh`), and a failed lint or vulnerability check leaves no verify record. A finding, from `verify.sh` or `release.sh`, followed by a scoped change runs in full, and a passing scan ends that; a scan by hand does not. A finding noted while a scoped run's tests go on, or while its record waits for the lock, leaves no green record (`test-verify.sh`).
- `verify.sh` runs these with the other scripts' tests.
- What the linters found in the files here when they came is fixed.

## 8. The documents

**The constitution** changes in four places, and `CLAUDE.md`'s "Design constraints", which repeats three of them, with it, since these gates are not Maven's:

- Goal 2, a child gets every gate by inheriting: the script checks are copied, not inherited, because Maven runs none of them.
- Plugins and dependencies come from Maven Central only: that stays true of the build. The checks' tools come from PyPI, npm, GitHub and Homebrew, at the versions section 4 gives.
- Every version in one place, the parent POM: the linters' versions and their cut-off are in `scripts/checks.sh`. `dependency-management.md` says where, and how to change one.
- Every gate is shown failing by a child project: these are shown by `test-checks.sh`.

**The rest:**

- `CLAUDE.md` and `build-and-test.md`: the gates' table loses OWASP Dependency-Check and gains the five checks (vulnerabilities, secrets, scripts, documents, workflows), each marked as copied, not inherited.
- `build-and-test.md` and `categories.md`, where they describe #43's lock per tree: one lock now.
- `categories.md`: "every gate" means every gate of the build; the table says which checks `verify.sh` adds in each category.
- The user guide: `03-gates/dependency-check.md` goes, and a page for each of the five comes, with every page that names the old one.
- `doc-templates/`: the two pages that link to the dependency check.
- The old check's other mentions: `dependency-management.md`, `architecture.md`, `constitution.md` and the `guide` skill.
- `RELEASES.md`: the removed profile, and what a child copies.
