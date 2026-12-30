# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
"""Tests of the CLA check, check_cla.py: each builds a small git repository in a temporary directory, with a main
and a task branch, and runs the check as soliscode:commit-and-merge does, a separate python3 -I from the
repository's root (docs/design/reference/licensing.md in soliscode-parent, "The check").

Run from the repository root: python3 -I -B -m unittest discover -s claude-plugin/tests
"""

import os
import shutil
import subprocess
import sys
import tempfile
import unittest

CHECK = os.path.join(
    os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "skills", "commit-and-merge", "scripts", "check_cla.py"
)
HOLDER = ("Evan Bergstrom", "holder@example.com")
ALICE = ("Alice Doe", "alice@example.com")
BOB = ("Bob Roe", "bob@example.com")
STATEMENT = "I have read and agree to the SolisCode Individual CLA, version {}."

AGREEMENT = "# SolisCode Individual Contributor License Agreement\n\nVersion {}\n\nThe terms{}.\n"
HEAD = """# CLA signatures

## Copyright holder

| Name | Email |
|------|-------|
| Evan Bergstrom | holder@example.com |

## Signatures

| Name | Email | GitLab username | CLA version | Date | Merge request |
|------|-------|-----------------|-------------|------|---------------|
"""


def row(person: tuple[str, str], version: str = "1.0", request: str = "!7", date: str = "2026-11-21") -> str:
    return f"| {person[0]} | {person[1]} | {person[1].split('@')[0]} | {version} | {date} | {request} |\n"


class Repo:
    """A repository with a main branch holding the CLA, and the helpers to commit on a task branch."""

    def __init__(self, cla: bool = True) -> None:
        self.path = tempfile.mkdtemp()
        self.git("init", "-q", "-b", "main")
        if cla:
            self.write("CLA.md", AGREEMENT.format("1.0", ""))
            self.write("CLA-SIGNATURES.md", HEAD)
        self.write("README.md", "a project\n")
        self.commit(HOLDER, "Start")
        self.git("checkout", "-q", "-b", "T-0001-task")

    def git(self, *args: str) -> str:
        return subprocess.run(["git", *args], cwd=self.path, check=True, capture_output=True, text=True).stdout

    def write(self, name: str, text: str, append: bool = False) -> None:
        with open(os.path.join(self.path, name), "a" if append else "w") as file:
            file.write(text)

    def read(self, name: str) -> str:
        with open(os.path.join(self.path, name)) as file:
            return file.read()

    def commit(self, person: tuple[str, str], message: str, name: str = "work.txt", text: str | None = None) -> None:
        if text is not None:
            self.write(name, text, append=True)
        self.git("add", "-A")
        env = {
            **os.environ,
            "GIT_AUTHOR_NAME": person[0],
            "GIT_AUTHOR_EMAIL": person[1],
            "GIT_COMMITTER_NAME": person[0],
            "GIT_COMMITTER_EMAIL": person[1],
        }
        subprocess.run(["git", "commit", "-q", "--allow-empty", "-m", message], cwd=self.path, check=True, env=env)

    def sign(
        self,
        person: tuple[str, str],
        version: str = "1.0",
        request: str = "!7",
        by: tuple[str, str] | None = None,
        statement: bool = True,
    ) -> None:
        self.write("CLA-SIGNATURES.md", row(person, version, request), append=True)
        self.commit(by or person, STATEMENT.format(version) if statement else "Add my name")

    def check(self, *args: str, branch: str = "T-0001-task") -> subprocess.CompletedProcess[str]:
        return subprocess.run(
            [sys.executable, "-I", CHECK, *args, "main", branch],
            cwd=self.path,
            capture_output=True,
            text=True,
            check=False,
        )

    def close(self) -> None:
        shutil.rmtree(self.path, ignore_errors=True)


class CheckCla(unittest.TestCase):
    def setUp(self) -> None:
        self.repo = Repo()

    def tearDown(self) -> None:
        self.repo.close()

    def merge_main(self, person: tuple[str, str], message: str, **change: str) -> None:
        """A commit on main after the branch forked."""
        self.repo.git("checkout", "-q", "main")
        self.repo.commit(person, message, **change)
        self.repo.git("checkout", "-q", "T-0001-task")

    def assertPasses(self, result: subprocess.CompletedProcess[str]) -> None:
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("check_cla: pass", result.stderr)

    def assertConfirms(self, result: subprocess.CompletedProcess[str], *texts: str) -> None:
        self.assertEqual(result.returncode, 2, result.stderr + result.stdout)
        for text in texts:
            self.assertIn(text, result.stderr)

    def assertRefuses(self, result: subprocess.CompletedProcess[str], *texts: str) -> None:
        self.assertEqual(result.returncode, 1, result.stderr + result.stdout)
        for text in texts:
            self.assertIn(text, result.stderr)

    def test_no_cla(self) -> None:
        repo = Repo(cla=False)
        try:
            repo.commit(ALICE, "Unsigned work", text="x\n")
            result = repo.check()
            self.assertPasses(result)
            self.assertIn("takes no CLA", result.stderr)
        finally:
            repo.close()

    def test_branch_that_adopts_the_cla(self) -> None:
        repo = Repo(cla=False)
        try:
            repo.write("CLA.md", AGREEMENT.format("1.0", ""))
            repo.write("CLA-SIGNATURES.md", HEAD)
            repo.commit(HOLDER, "Adopt the CLA")
            result = repo.check()
            self.assertPasses(result)
            self.assertIn("adopts the CLA", result.stderr)
            self.assertIn("nothing on the branch was checked", result.stderr)
        finally:
            repo.close()

    def test_branch_that_adopts_a_version_not_numbers(self) -> None:
        repo = Repo(cla=False)
        try:
            repo.write("CLA.md", AGREEMENT.format("1.0-draft", ""))
            repo.write("CLA-SIGNATURES.md", HEAD)
            repo.commit(HOLDER, "Adopt the CLA")
            self.assertRefuses(repo.check(), "at version 1.0-draft, which is not numbers")
        finally:
            repo.close()

    def test_base_without_a_version(self) -> None:
        self.repo.git("checkout", "-q", "main")
        self.repo.write("CLA.md", "# No version line\n")
        self.repo.commit(HOLDER, "Drop the version")
        self.repo.git("checkout", "-q", "T-0001-task")
        self.assertRefuses(self.repo.check(), "has no 'Version <N>' line")

    def test_base_without_the_agreement(self) -> None:
        self.repo.git("checkout", "-q", "main")
        self.repo.git("rm", "-q", "CLA.md")
        self.repo.commit(HOLDER, "Remove the agreement")
        self.repo.git("checkout", "-q", "T-0001-task")
        self.assertRefuses(self.repo.check(), "CLA.md in main is missing")

    def test_holder_branch(self) -> None:
        self.repo.commit(HOLDER, "Work\n\nCo-Authored-By: Claude <noreply@anthropic.com>", text="x\n")
        result = self.repo.check()
        self.assertPasses(result)
        self.assertEqual(result.stdout, "")

    def test_signed_contributor_on_a_merge_request(self) -> None:
        self.repo.sign(ALICE)
        self.repo.commit(ALICE, "Fix a typo", text="x\n")
        result = self.repo.check("--pull-request", "7")
        self.assertConfirms(
            result,
            "pull request #7",
            "gh pr view 7",
            "Alice Doe <alice@example.com>",
            "the row of Alice Doe <alice@example.com>, version 1.0, is added by commit",
            "contributor Alice Doe <alice@example.com>",
        )
        result = self.repo.check("--merge-request", "7", "--confirmed")
        self.assertPasses(result)
        self.assertIn("CLA: Alice Doe <alice@example.com> signed version 1.0 in !7, commit", result.stdout)
        self.assertIn("> " + STATEMENT.format("1.0"), result.stdout)
        body, trailers = result.stdout.rstrip("\n").rsplit("\n\n", 1)
        self.assertEqual(trailers, "Co-Authored-By: Alice Doe <alice@example.com>")
        self.assertNotIn("Co-Authored-By", body)

    def test_unsigned_contributor(self) -> None:
        self.repo.commit(ALICE, "Unsigned work", text="x\n")
        self.assertRefuses(
            self.repo.check(), "alice@example.com", "has not signed the CLA at version 1.0", "CONTRIBUTING.md"
        )

    def test_contributor_signed_at_an_older_version(self) -> None:
        self.repo.git("checkout", "-q", "main")
        self.repo.write("CLA-SIGNATURES.md", row(ALICE, "1.0"), append=True)
        self.repo.write("CLA.md", AGREEMENT.format("2.0", ", changed"))
        self.repo.commit(HOLDER, "Version 2.0, and Alice's 1.0 signature")
        self.repo.git("checkout", "-q", "T-0001-task")
        self.repo.git("merge", "-q", "main")
        self.repo.commit(ALICE, "More work", text="x\n")
        self.assertRefuses(self.repo.check(), "alice@example.com", "has not signed the CLA at version 2.0")

    def test_row_without_the_statement(self) -> None:
        self.repo.sign(ALICE, statement=False)
        self.assertRefuses(
            self.repo.check(), "the row of alice@example.com is added by commit", f"without '{STATEMENT.format('1.0')}'"
        )

    def test_row_added_by_another_email_without_its_statement(self) -> None:
        self.repo.sign(ALICE, by=BOB, statement=False)
        self.assertRefuses(self.repo.check(), "the row of alice@example.com")

    def test_row_for_an_email_absent_from_the_branch(self) -> None:
        self.repo.sign(ALICE)
        self.repo.write("CLA-SIGNATURES.md", row(BOB), append=True)
        self.repo.commit(ALICE, "Add Bob too")
        self.assertRefuses(self.repo.check(), "the row of bob@example.com")

    def test_row_corrected_in_a_later_commit(self) -> None:
        self.repo.sign(ALICE)
        text = self.repo.read("CLA-SIGNATURES.md").replace("| Alice Doe |", "| Alice M. Doe |")
        self.repo.write("CLA-SIGNATURES.md", text)
        self.repo.commit(ALICE, "Fix my name")
        self.assertConfirms(self.repo.check(), "the row of Alice M. Doe <alice@example.com>")
        self.assertPasses(self.repo.check("--confirmed"))

    def test_by_email_row(self) -> None:
        self.repo.commit(ALICE, "Work", text="x\n")
        self.repo.sign(ALICE, request="!7, by email", by=HOLDER, statement=False)
        result = self.repo.check("--merge-request", "7")
        self.assertConfirms(result, "is marked by email", "confirm the signed CLA was received")
        result = self.repo.check("--merge-request", "7", "--confirmed")
        self.assertPasses(result)
        self.assertIn("signed version 1.0 by email, confirmed by the maintainer", result.stdout)

    def test_by_email_row_on_a_holder_branch(self) -> None:
        self.repo.sign(ALICE, request="by email", by=HOLDER, statement=False)
        self.assertConfirms(self.repo.check(), "is marked by email")
        self.assertPasses(self.repo.check("--confirmed"))

    def test_signature_on_a_local_branch_is_confirmed(self) -> None:
        self.repo.sign(ALICE)
        self.assertConfirms(
            self.repo.check(), "the row of Alice Doe <alice@example.com>", "confirm the person it names signed it"
        )

    def test_returning_contributor(self) -> None:
        self.repo.git("checkout", "-q", "main")
        self.repo.write("CLA-SIGNATURES.md", row(ALICE, request="!3"), append=True)
        self.repo.commit(HOLDER, "Squash of Alice's first pull request")
        self.repo.git("checkout", "-q", "-B", "T-0001-task")
        self.repo.commit(ALICE, "Second contribution", text="x\n")
        result = self.repo.check()
        self.assertPasses(result)
        self.assertIn("CLA: <alice@example.com> signed version 1.0 earlier (CLA-SIGNATURES.md)", result.stdout)
        self.assertFalse(any(line.startswith(">") for line in result.stdout.splitlines()), result.stdout)
        self.assertIn("Co-Authored-By: Alice Doe <alice@example.com>", result.stdout)

    def test_renewal(self) -> None:
        self.repo.git("checkout", "-q", "main")
        self.repo.write("CLA-SIGNATURES.md", row(ALICE, "1.0", "!3"), append=True)
        self.repo.write("CLA.md", AGREEMENT.format("2.0", ", changed"))
        self.repo.commit(HOLDER, "Version 2.0")
        self.repo.git("checkout", "-q", "-B", "T-0001-task")
        text = self.repo.read("CLA-SIGNATURES.md").replace("| 1.0 | 2026-11-21 | !3 |", "| 2.0 | 2026-11-22 | !9 |")
        self.repo.write("CLA-SIGNATURES.md", text)
        self.repo.commit(ALICE, STATEMENT.format("2.0"))
        self.repo.commit(ALICE, "Work", text="x\n")
        self.assertConfirms(self.repo.check(), "version 2.0, is added by commit")
        result = self.repo.check("--confirmed")
        self.assertPasses(result)
        self.assertIn("signed version 2.0 in !9", result.stdout)

    def test_renewal_without_the_statement(self) -> None:
        self.repo.git("checkout", "-q", "main")
        self.repo.write("CLA-SIGNATURES.md", row(ALICE, "1.0", "!3"), append=True)
        self.repo.write("CLA.md", AGREEMENT.format("2.0", ", changed"))
        self.repo.commit(HOLDER, "Version 2.0")
        self.repo.git("checkout", "-q", "-B", "T-0001-task")
        text = self.repo.read("CLA-SIGNATURES.md").replace("| 1.0 | 2026-11-21 | !3 |", "| 2.0 | 2026-11-22 | !9 |")
        self.repo.write("CLA-SIGNATURES.md", text)
        self.repo.commit(ALICE, "Bump my version")
        self.assertRefuses(self.repo.check(), "without '" + STATEMENT.format("2.0") + "'")

    def test_new_version_of_the_agreement(self) -> None:
        self.repo.write("CLA.md", AGREEMENT.format("2.0", ", changed"))
        self.repo.commit(HOLDER, "Version 2.0")
        self.assertConfirms(self.repo.check(), "the branch changes CLA.md, to version 2.0")

    def test_changed_text_that_keeps_its_version(self) -> None:
        self.repo.write("CLA.md", AGREEMENT.format("1.0", ", changed"))
        self.repo.commit(HOLDER, "Reword")
        for args in ((), ("--confirmed",)):
            self.assertRefuses(self.repo.check(*args), "changes CLA.md's text under version 1.0")

    def test_changes_to_the_holder_table_and_rows(self) -> None:
        self.repo.git("checkout", "-q", "main")
        self.repo.write("CLA-SIGNATURES.md", row(ALICE, request="!3") + row(BOB, request="!4"), append=True)
        self.repo.commit(HOLDER, "Two signatures")
        self.repo.git("checkout", "-q", "-B", "T-0001-task")
        text = self.repo.read("CLA-SIGNATURES.md")
        text = text.replace(
            "| Evan Bergstrom | holder@example.com |",
            "| Evan Bergstrom | holder@example.com |\n| Mallory | mallory@example.com |",
        )
        text = text.replace("| !3 |", "| !5 |").replace(row(BOB, request="!4"), "")
        self.repo.write("CLA-SIGNATURES.md", text)
        self.repo.commit(HOLDER, "Edit the table")
        self.assertConfirms(
            self.repo.check(),
            "changes the holder table",
            "changes the row of alice@example.com",
            "removes the row of bob@example.com",
        )
        self.assertPasses(self.repo.check("--confirmed"))

    def test_merge_request_under_the_holder_email(self) -> None:
        self.repo.commit(HOLDER, "Looks like the holder's", text="x\n")
        result = self.repo.check("--merge-request", "8")
        self.assertConfirms(result, "pull request #8", "are under the holder's email holder@example.com")

    def test_co_author_on_a_merge_request(self) -> None:
        self.repo.sign(ALICE)
        self.repo.sign(BOB)
        self.repo.commit(ALICE, "Joint work\n\nco-authored-by: Bob Roe <BOB@Example.com>", text="x\n")
        result = self.repo.check("--merge-request", "7")
        self.assertConfirms(
            result,
            "co-author Bob Roe <bob@example.com>",
            "contributor Bob Roe <bob@example.com>",
            "contributor Alice Doe <alice@example.com>",
        )
        result = self.repo.check("--merge-request", "7", "--confirmed")
        self.assertPasses(result)
        self.assertIn("Co-Authored-By: Bob Roe <bob@example.com>", result.stdout)

    def test_unsigned_co_author(self) -> None:
        self.repo.commit(HOLDER, "Work\n\nCo-Authored-By: Bob Roe <bob@example.com>", text="x\n")
        self.assertRefuses(self.repo.check(), "bob@example.com", "has not signed")

    def test_assistant_trailer_in_mixed_case(self) -> None:
        self.repo.commit(HOLDER, "Work\n\nCO-AUTHORED-BY: Claude <NoReply@Anthropic.com>", text="x\n")
        self.assertPasses(self.repo.check())

    def test_row_merged_on_main_after_the_fork(self) -> None:
        self.repo.commit(HOLDER, "Branch work", text="x\n")
        self.repo.git("checkout", "-q", "main")
        self.repo.write("CLA-SIGNATURES.md", row(BOB, request="!4"), append=True)
        self.repo.commit(HOLDER, "Bob's signature, merged")
        self.repo.git("checkout", "-q", "T-0001-task")
        result = self.repo.check()
        self.assertPasses(result)
        self.assertNotIn("removes", result.stderr)

    def test_merge_commit_on_the_branch(self) -> None:
        self.repo.sign(ALICE)
        self.merge_main(HOLDER, "Main moves on", name="other.txt", text="y\n")
        env = {
            **os.environ,
            "GIT_AUTHOR_NAME": BOB[0],
            "GIT_AUTHOR_EMAIL": BOB[1],
            "GIT_COMMITTER_NAME": BOB[0],
            "GIT_COMMITTER_EMAIL": BOB[1],
        }
        subprocess.run(
            ["git", "merge", "-q", "--no-ff", "-m", "Merge main", "main"], cwd=self.repo.path, check=True, env=env
        )
        self.assertRefuses(self.repo.check("--confirmed"), "bob@example.com", "has not signed")

    def test_base_or_branch_that_does_not_resolve(self) -> None:
        self.repo.commit(ALICE, "Unsigned work", text="x\n")
        result = subprocess.run(
            [sys.executable, "-I", CHECK, "mian", "T-0001-task"],
            cwd=self.repo.path,
            check=False,
            capture_output=True,
            text=True,
        )
        self.assertRefuses(result, "mian is not a commit")
        self.assertRefuses(self.repo.check(branch="T-9999-none"), "T-9999-none is not a commit")

    def test_quote_shown_before_it_is_confirmed(self) -> None:
        self.repo.write("CLA-SIGNATURES.md", row(ALICE), append=True)
        self.repo.commit(ALICE, STATEMENT.format("1.0") + "\n\nCloses #12")
        self.assertConfirms(self.repo.check(), "says nothing more than it should", "> Closes #12")

    def test_version_already_on_main(self) -> None:
        self.repo.git("checkout", "-q", "main")
        self.repo.write("CLA.md", AGREEMENT.format("1.1", ", changed on main"))
        self.repo.commit(HOLDER, "Version 1.1 on main")
        self.repo.git("checkout", "-q", "T-0001-task")
        self.repo.write("CLA.md", AGREEMENT.format("1.1", ", changed on the branch"))
        self.repo.commit(HOLDER, "Version 1.1 on the branch")
        for args in ((), ("--confirmed",)):
            self.assertRefuses(
                self.repo.check(*args), "under version 1.1, which is not a version of numbers after main's 1.1"
            )

    def test_old_version_reused(self) -> None:
        self.repo.git("checkout", "-q", "main")
        self.repo.write("CLA.md", AGREEMENT.format("1.1", ", changed on main"))
        self.repo.commit(HOLDER, "Version 1.1 on main")
        self.repo.git("checkout", "-q", "-B", "T-0001-task")
        self.repo.write("CLA.md", AGREEMENT.format("1.0", ", other terms"))
        self.repo.commit(HOLDER, "Other terms as 1.0")
        self.assertRefuses(self.repo.check("--confirmed"), "not a version of numbers after main's 1.1")

    def test_version_after_main_compared_as_numbers(self) -> None:
        self.repo.git("checkout", "-q", "main")
        self.repo.write("CLA.md", AGREEMENT.format("1.9", ", 1.9"))
        self.repo.commit(HOLDER, "Version 1.9")
        self.repo.git("checkout", "-q", "-B", "T-0001-task")
        self.repo.write("CLA.md", AGREEMENT.format("1.10", ", 1.10"))
        self.repo.commit(HOLDER, "Version 1.10")
        self.assertConfirms(self.repo.check(), "to version 1.10")

    def test_branch_carrying_mains_text(self) -> None:
        self.repo.git("checkout", "-q", "main")
        self.repo.write("CLA.md", AGREEMENT.format("1.1", ", changed"))
        self.repo.commit(HOLDER, "Version 1.1")
        self.repo.git("checkout", "-q", "T-0001-task")
        self.repo.write("CLA.md", AGREEMENT.format("1.1", ", changed"))
        self.repo.commit(HOLDER, "The same 1.1, cherry-picked")
        self.assertPasses(self.repo.check())

    def test_signatures_removed(self) -> None:
        self.repo.git("rm", "-q", "CLA-SIGNATURES.md")
        self.repo.commit(HOLDER, "Retire the CLA")
        self.assertConfirms(self.repo.check(), "removes CLA-SIGNATURES.md", "confirm the CLA is being retired")
        self.assertPasses(self.repo.check("--confirmed"))

    def test_agreement_left_without_a_version(self) -> None:
        self.repo.write("CLA.md", "# No version line\n")
        self.repo.commit(HOLDER, "Drop the version")
        for args in ((), ("--confirmed",)):
            self.assertRefuses(self.repo.check(*args), "without a 'Version <N>' line")
        self.repo.git("rm", "-q", "CLA.md")
        self.repo.commit(HOLDER, "Remove the agreement")
        self.assertRefuses(self.repo.check("--confirmed"), "without a 'Version <N>' line")

    def test_co_authored_by_in_the_body_is_not_a_trailer(self) -> None:
        self.repo.commit(
            HOLDER,
            "Work\n\nAn example of a trailer:\nCo-Authored-By: Bob Roe <bob@example.com>\n\n"
            "Then the real paragraph of the body.",
            text="x\n",
        )
        self.assertPasses(self.repo.check())

    def test_usage(self) -> None:
        result = self.repo.check("--merge-request")
        self.assertEqual(result.returncode, 1)
        self.assertIn("usage:", result.stderr)


if __name__ == "__main__":
    unittest.main()
