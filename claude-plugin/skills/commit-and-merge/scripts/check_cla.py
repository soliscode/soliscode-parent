# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
"""The CLA check soliscode:commit-and-merge runs before a squash merge.

Usage: python3 -I check_cla.py [--pull-request <M>] [--confirmed] <base> <branch>, from the repository's root.
(--merge-request <M>, its name before #45, when the project was on GitLab, is the same option.)

Every email on a branch that is not the copyright holder's must have a row in CLA-SIGNATURES.md at the CLA's
current version, and a row the branch adds must come in a commit holding the agreement statement. A commit's
email proves nothing, so the check does not try to tell who made a commit: what it cannot tell, it lists for the
maintainer to confirm in person. Exit 0 is a pass, 1 a failure, 2 a list to confirm (then run again with
--confirmed, on the user's word). On a pass, standard output holds the lines for the squash commit's message: the
CLA records, then a blank line and the Co-Authored-By trailers. docs/design/reference/licensing.md in
soliscode-parent, "The check", is the design.
"""

import re
import subprocess
import sys
from collections.abc import Sequence
from typing import TypedDict

SIGNATURES = "CLA-SIGNATURES.md"
AGREEMENT = "CLA.md"
# The AI assistants whose trailers the copyright holder's commits carry: their output is the holder's.
ASSISTANTS = {"noreply@anthropic.com"}
STATEMENT = "I have read and agree to the SolisCode Individual CLA, version {}."
TRAILER = re.compile(r"^co-authored-by:\s*(.*?)\s*<([^>]+)>\s*$", re.IGNORECASE)


class Row(TypedDict):
    """A row of the Signatures table."""

    name: str
    email: str
    version: str
    request: str
    line: str


class Commit(TypedDict):
    """A commit on the branch."""

    sha: str
    author: str
    email: str
    date: str
    message: str
    coauthors: list[tuple[str, str]]


def git(*args: str) -> str:
    return subprocess.run(["git", *args], capture_output=True, text=True, check=True).stdout


def show(rev: str, path: str) -> str | None:
    """The file at a revision, or None where it has none."""
    result = subprocess.run(["git", "show", f"{rev}:{path}"], capture_output=True, text=True, check=False)
    return result.stdout if result.returncode == 0 else None


def cells(line: str) -> list[str] | None:
    """The cells of a Markdown table row, or None for a line that is not one, or is a separator."""
    line = line.strip()
    if not (line.startswith("|") and line.endswith("|")) or re.fullmatch(r"[|\s:-]+", line):
        return None
    return [cell.strip() for cell in line[1:-1].split("|")]


def tables(text: str | None) -> tuple[set[str], dict[str, Row]]:
    """The holder table's emails and the Signatures rows by lower-case email, from CLA-SIGNATURES.md."""
    holders: set[str] = set()
    rows: dict[str, Row] = {}
    section = None
    for line in (text or "").splitlines():
        if line.startswith("## "):
            section = line[3:].strip().lower()
            continue
        row = cells(line)
        if not row or row[0].lower() == "name":
            continue
        if section == "copyright holder" and len(row) >= 2:
            holders.add(row[1].lower())
        elif section == "signatures" and len(row) >= 6:
            rows[row[1].lower()] = {
                "name": row[0],
                "email": row[1].lower(),
                "version": row[3],
                "request": row[5],
                "line": line.strip(),
            }
    return holders, rows


def version(text: str | None) -> str | None:
    match = re.search(r"^Version (\S+)\s*$", text or "", re.MULTILINE)
    return match.group(1) if match else None


def commits(base: str, branch: str) -> list[Commit]:
    """The branch's commits, oldest first: each one's hash, author, email, date, message and co-authors."""
    found: list[Commit] = []
    for sha in git("rev-list", "--reverse", f"{base}..{branch}").split():
        author, email, date, message = git("show", "-s", "--format=%an%x00%ae%x00%aI%x00%B", sha).split("\x00", 3)
        # Git's own trailer parser (the key compared without regard to case), so that a Co-Authored-By line
        # quoted in a message's body is not taken for a trailer
        trailers = git("show", "-s", "--format=%(trailers:key=Co-Authored-By,unfold)", sha)
        coauthors = [
            (match.group(1), match.group(2).lower()) for match in map(TRAILER.match, trailers.splitlines()) if match
        ]
        found.append(
            {
                "sha": sha,
                "author": author,
                "email": email.lower(),
                "date": date,
                "message": message.strip(),
                "coauthors": coauthors,
            }
        )
    return found


def added_rows(sha: str) -> dict[str, Row]:
    """The Signatures rows a commit's diff of CLA-SIGNATURES.md adds, against its first parent."""
    parents = git("show", "-s", "--format=%P", sha).split()
    against = parents[0] if parents else git("hash-object", "-t", "tree", "/dev/null").strip()
    diff = git("diff", "--unified=0", against, sha, "--", SIGNATURES)
    added = [line[1:] for line in diff.splitlines() if line.startswith("+") and not line.startswith("+++")]
    return tables("\n".join(["## Signatures", *added]))[1]


def adding_commit(row: Row, history: list[Commit]) -> Commit | None:
    """The branch's earliest commit that adds a line with the row's email at its version."""
    for commit in history:
        added = added_rows(commit["sha"]).get(row["email"])
        if added and added["version"] == row["version"]:
            return commit
    return None


def numbers(text: str | None) -> tuple[int, ...] | None:
    """A version as a tuple of numbers, for comparing: 1.10 is after 1.9. None for one that is not numbers."""
    return tuple(int(part) for part in text.split(".")) if text and re.fullmatch(r"\d+(\.\d+)*", text) else None


def later(new: str | None, current: str) -> bool:
    """Whether a version is numbers, and after main's."""
    ours, theirs = numbers(new), numbers(current)
    return ours is not None and theirs is not None and ours > theirs


def changes(fork: str, base: str, branch: str, current: str, failures: list[str], confirm: list[str]) -> list[Row]:
    """What the branch changed in the two files since its merge base. Returns the rows that sign (added, or with
    a raised version). A new text must come under a version after main's; removing the signatures turns the
    check off for every later merge, so it is the maintainer's to confirm; anything else is listed to confirm."""
    old, new = show(fork, AGREEMENT), show(branch, AGREEMENT)
    # A branch that carries main's own text adds nothing to it, whatever its merge base had
    if old != new and new != show(base, AGREEMENT):
        if version(new) is None:
            failures.append(
                f"the branch leaves {AGREEMENT} without a 'Version <N>' line, which every later merge needs"
            )
        elif not later(version(new), current):
            # After main's, not only another: two branches that each raise the version, or an old number reused,
            # would let a signature stand for a text the signer did not see
            failures.append(
                f"the branch changes {AGREEMENT}'s text under version {version(new)}, which is not a"
                f" version of numbers after main's {current}: a changed text is a new version"
            )
        else:
            confirm.append(f"the branch changes {AGREEMENT}, to version {version(new)}")
    if show(fork, SIGNATURES) is not None and show(branch, SIGNATURES) is None:
        confirm.insert(
            0,
            f"the branch removes {SIGNATURES}: every later merge then takes no CLA, so confirm the"
            " CLA is being retired",
        )
    fork_holders, fork_rows = tables(show(fork, SIGNATURES))
    tip_holders, tip_rows = tables(show(branch, SIGNATURES))
    if fork_holders != tip_holders:
        confirm.append(f"the branch changes the holder table in {SIGNATURES}")
    signing = [row for email, row in tip_rows.items() if email not in fork_rows]
    for email, row in fork_rows.items():
        tip = tip_rows.get(email)
        if tip is None:
            confirm.append(f"the branch removes the row of {email}")
        elif tip["version"] != row["version"]:
            signing.append(tip)
        elif tip["line"] != row["line"]:
            confirm.append(f"the branch changes the row of {email}")
    return signing


def signatures(
    signing: list[Row], history: list[Commit], failures: list[str], confirm: list[str], records: list[str]
) -> dict[str, Row]:
    """Checks each row the branch adds or renews, lists it to confirm, and records it. Returns the rows that
    sign, by email."""
    signed: dict[str, Row] = {}
    for row in signing:
        if "by email" in row["request"].lower():
            confirm.append(
                f"the row of {row['name']} <{row['email']}>, version {row['version']}, is marked by email:"
                " confirm the signed CLA was received"
            )
            records.append(
                f"CLA: {row['name']} <{row['email']}> signed version {row['version']} by email,"
                " confirmed by the maintainer"
            )
            signed[row["email"]] = row
            continue
        commit = adding_commit(row, history)
        statement = STATEMENT.format(row["version"])
        if commit is None or statement not in commit["message"]:
            where = f"commit {commit['sha'][:12]}" if commit else "no commit on the branch"
            failures.append(f"the row of {row['email']} is added by {where} without '{statement}'")
            continue
        quote = ["> " + line if line else ">" for line in commit["message"].splitlines()]
        # The quote goes into main's history, so the maintainer sees it whole before confirming.
        confirm.append(
            f"the row of {row['name']} <{row['email']}>, version {row['version']}, is added by commit"
            f" {commit['sha'][:12]}, authored by {commit['author']} <{commit['email']}>, with the"
            " statement: confirm the person it names signed it, and that this message, quoted in the"
            " squash commit, says nothing more than it should:\n    " + "\n    ".join(quote)
        )
        records.append(
            f"CLA: {row['name']} <{row['email']}> signed version {row['version']} in {row['request']},"
            f" commit {commit['sha']}, {commit['author']} <{commit['email']}>, {commit['date']}"
        )
        records += quote
        signed[row["email"]] = row
    return signed


def resolves(rev: str) -> bool:
    return (
        subprocess.run(
            ["git", "rev-parse", "--verify", "--quiet", f"{rev}^{{commit}}"], capture_output=True, check=False
        ).returncode
        == 0
    )


def check(base: str, branch: str, merge_request: str | None, confirmed: bool) -> tuple[int, list[str]]:
    # A revision that does not resolve has no files, which would read as "no CLA" and pass.
    missing = [rev for rev in (base, branch) if not resolves(rev)]
    if missing:
        return 1, [f"{rev} is not a commit in this repository" for rev in missing]
    if show(base, SIGNATURES) is None:
        if show(branch, SIGNATURES) is not None:
            # Its version is checked here, once: every later merge needs it to be numbers
            adopted = version(show(branch, AGREEMENT))
            if numbers(adopted) is None:
                return 1, [
                    (
                        f"the branch adopts the CLA with {AGREEMENT} at version {adopted}, which is not numbers"
                        " such as 1.0: every later merge needs one"
                    )
                ]
            print(
                f"check_cla: {branch} adopts the CLA; checking starts after this merge, and nothing on the"
                " branch was checked",
                file=sys.stderr,
            )
        else:
            print("check_cla: this project takes no CLA", file=sys.stderr)
        return 0, []

    current = version(show(base, AGREEMENT))
    if current is None:
        return 1, [f"{AGREEMENT} in {base} is missing, or has no 'Version <N>' line"]
    holders, base_rows = tables(show(base, SIGNATURES))
    history = commits(base, branch)
    failures: list[str] = []
    confirm: list[str] = []
    records: list[str] = []
    if numbers(current) is None:
        return 1, [f"{AGREEMENT} in {base} has version {current}, which is not numbers such as 1.0"]
    signing = changes(git("merge-base", base, branch).strip(), base, branch, current, failures, confirm)
    signed = signatures(signing, history, failures, confirm, records)

    named: dict[str, list[str]] = {}
    for commit in history:
        for email in [commit["email"], *(email for _, email in commit["coauthors"])]:
            if email not in ASSISTANTS:
                named.setdefault(email, []).append(commit["sha"][:12])
    trailers = []
    for email, shas in named.items():
        if email in holders:
            continue
        row = signed.get(email) or base_rows.get(email)
        if row is None or row["version"] != current:
            failures.append(
                f"{email} (commits {', '.join(shas)}) has not signed the CLA at version {current}:"
                " sign it as CONTRIBUTING.md says"
            )
            continue
        if email not in signed:
            records.append(f"CLA: <{email}> signed version {row['version']} earlier ({SIGNATURES})")
        trailers.append(f"Co-Authored-By: {row['name']} <{email}>")
        if merge_request:
            confirm.append(
                f"contributor {row['name']} <{email}>: commits {', '.join(shas)} name them, and the"
                f" row at version {row['version']} signs for them: confirm both are theirs"
            )

    if merge_request:
        listed = [
            f"commit {c['sha'][:12]}: {c['author']} <{c['email']}>"
            + "".join(f", co-author {name} <{email}>" for name, email in c["coauthors"])
            for c in history
        ]
        held = [
            f"commits {', '.join(shas)} are under the holder's email {email}: confirm they are yours"
            for email, shas in named.items()
            if email in holders
        ]
        confirm[:0] = [
            (
                f"the branch came from pull request #{merge_request}: compare with its author"
                f" (gh pr view {merge_request})"
            ),
            *listed,
            *held,
        ]

    if failures:
        return 1, failures
    if confirm and not confirmed:
        return 2, confirm
    return 0, records + ([""] + trailers if trailers else [])


def main(argv: Sequence[str]) -> int:
    args: list[str] = []
    merge_request = None
    confirmed = False
    items = iter(argv)
    for arg in items:
        if arg == "--confirmed":
            confirmed = True
        elif arg in ("--pull-request", "--merge-request"):  # the second, GitLab's name, before #45
            merge_request = next(items, "").lstrip("!#")
        else:
            args.append(arg)
    if len(args) != 2 or merge_request == "":
        print("usage: check_cla.py [--pull-request <M>] [--confirmed] <base> <branch>", file=sys.stderr)
        return 1
    code, lines = check(args[0], args[1], merge_request, confirmed)
    if code == 0:
        if lines:
            print("\n".join(lines))
        print("check_cla: pass", file=sys.stderr)
    else:
        heading = "fails" if code == 1 else "needs the maintainer's confirmation (then run again with --confirmed)"
        print(f"check_cla: the CLA check {heading}:", file=sys.stderr)
        for line in lines:
            print(f"- {line}", file=sys.stderr)
    return code


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
