# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
"""Change a task issue's description without touching anything else in it.

Run from the project's root, whose .claude/soliscode-project.md names the GitLab project
(its front matter's "gitlab-project"):

  python3 -I issue_body.py show <N>
      print the description
  python3 -I issue_body.py tick <N>
      tick every acceptance box ("- [ ]" to "- [x]"); print how many
  python3 -I issue_body.py outcome <N> <file>
      append the file's text as the closing "Outcome" paragraph

The script is the soliscode plugin's, at ${CLAUDE_PLUGIN_ROOT}/skills/gitlab-task/scripts/issue_body.py.
Only "- [ ]" becomes "- [x]", inside code blocks too; every other byte stays. Uses glab's stored login.
"""
import json
import os
import subprocess
import sys
import urllib.parse

PROJECT_FILE = os.path.join(".claude", "soliscode-project.md")


def gitlab_project() -> str:
    """The URL-encoded GitLab project path from the project file's front matter."""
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
        if key.strip() == "gitlab-project" and value.strip():
            return urllib.parse.quote(value.strip(), safe="")
    sys.exit(f"issue_body.py: {PROJECT_FILE} names no gitlab-project")


def glab(*args: str) -> str:
    r = subprocess.run(["glab", "api", *args], capture_output=True, text=True)
    if r.returncode:
        sys.exit(r.stderr or r.stdout)
    return r.stdout


def description(n: str) -> str:
    return json.loads(glab(f"projects/{gitlab_project()}/issues/{n}"))["description"] or ""


def put(n: str, text: str) -> None:
    glab("-X", "PUT", f"projects/{gitlab_project()}/issues/{n}", "-f", f"description={text}")


def main() -> None:
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    action, n = sys.argv[1], sys.argv[2]
    text = description(n)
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
