# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
"""Change a task issue's body without touching anything else in it.

Run from the project's root, whose .claude/soliscode-project.md names the GitHub repository
(its front matter's "github-repo", owner/name):

  python3 -I issue_body.py show <N>
      print the body
  python3 -I issue_body.py tick <N>
      tick every acceptance box ("- [ ]" to "- [x]"); print how many
  python3 -I issue_body.py outcome <N> <file>
      append the file's text as the closing "Outcome" paragraph

The script is the soliscode plugin's, at ${CLAUDE_PLUGIN_ROOT}/skills/github-task/scripts/issue_body.py.
Only "- [ ]" becomes "- [x]", inside code blocks too; every other byte stays. Uses gh's stored login.
"""

import json
import os
import re
import subprocess
import sys
import tempfile

PROJECT_FILE = os.path.join(".claude", "soliscode-project.md")
REPO = re.compile(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")


def github_repo() -> str:
    """The GitHub repository, owner/name, from the project file's front matter."""
    try:
        with open(PROJECT_FILE, encoding="utf-8") as f:
            lines = f.read().splitlines()
    except OSError:
        sys.exit(f"issue_body.py: no {PROJECT_FILE} here; run it from the project's root")
    if not lines or lines[0].strip() != "---":
        sys.exit(f"issue_body.py: {PROJECT_FILE} has no front matter")
    for line in lines[1:]:
        if line.strip() == "---":
            break
        key, _, value = line.partition(":")
        if key.strip() == "github-repo" and value.strip():
            repo = value.strip()
            if not REPO.fullmatch(repo):
                sys.exit(f"issue_body.py: {PROJECT_FILE}'s github-repo is not owner/name: {repo}")
            return repo
    sys.exit(f"issue_body.py: {PROJECT_FILE} names no github-repo")


def gh(*args: str) -> str:
    r = subprocess.run(["gh", "api", *args], check=False, capture_output=True, text=True, encoding="utf-8")
    if r.returncode:
        sys.exit(r.stderr or r.stdout)
    return r.stdout


def issue_number(n: str) -> str:
    if not n.isdigit():
        sys.exit(f"issue_body.py: not an issue number: {n}")
    return n


def body(n: str) -> str:
    return json.loads(gh(f"repos/{github_repo()}/issues/{n}"))["body"] or ""


def put(n: str, text: str) -> None:
    """Replace the body with text, passed through a file so that gh sends it byte for byte."""
    with tempfile.TemporaryDirectory() as scratch:
        path = os.path.join(scratch, "body.md")
        with open(path, "w", encoding="utf-8", newline="") as f:
            f.write(text)
        gh("-X", "PATCH", f"repos/{github_repo()}/issues/{n}", "-F", f"body=@{path}")


def main() -> None:
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    action, n = sys.argv[1], issue_number(sys.argv[2])
    text = body(n)
    if action == "show":
        print(text)
    elif action == "tick":
        count = text.count("- [ ]")
        if count:
            put(n, text.replace("- [ ]", "- [x]"))
        print(f"ticked {count}; {text.count('- [x]') + count} ticked in all")
    elif action == "outcome":
        if len(sys.argv) < 4:
            sys.exit(__doc__)
        with open(sys.argv[3], encoding="utf-8") as f:
            outcome = f.read().strip()
        if not outcome.startswith("Outcome"):
            outcome = "Outcome: " + outcome
        put(n, text.rstrip("\n") + "\n\n" + outcome + "\n")
        print("outcome added")
    else:
        sys.exit(__doc__)


main()
