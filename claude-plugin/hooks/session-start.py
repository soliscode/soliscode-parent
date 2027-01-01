# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
"""SessionStart hook: check the plugin's pin, then add the shared rules and the project file's values to the context.

Runs for every source (startup, resume, clear, compact), so the rules are there again after a
compaction. docs/design/reference/claude-plugin.md in soliscode-parent, "Versions, the pin and the
check", says what is compared:
- in a child (its <parent> is com.soliscode:soliscode-parent): the parent version against the
  plugin's version (plugin.json's "version", or SNAPSHOT without one), and the marketplace its
  .claude/settings.json and AGENTS.md name against soliscode-<version> at ref v<version> (soliscode-main
  at ref main for a snapshot);
- in soliscode-parent itself: that the plugin was loaded from the working copy's claude-plugin/, and,
  at startup, that a session in a git worktree did not get the plugin of the clone it was made from;
- in a child: also that the plugin is not a soliscode-parent working copy's (by --plugin-dir, or by a
  clone's desktop setup that took the marketplace name soliscode-main).
A mismatch is put first in the context, with an instruction to tell the user and do nothing else
until it is fixed, and shown to the user as a message. The hook never fails a session start.
"""

import json
import os
import re
import sys
import xml.etree.ElementTree as ET
from typing import Any

# main's version, the revision of soliscode-parent's root POM, which a child's copy of the plugin does not have; a test
# holds the two together (docs/design/reference/maven-central.md in soliscode-parent, section 5).
SNAPSHOT = "1.3-SNAPSHOT"
URL = "https://github.com/soliscode/soliscode-parent.git"
POM_NS = "{http://maven.apache.org/POM/4.0.0}"


def read(path: str) -> str | None:
    try:
        with open(path, encoding="utf-8") as f:
            return f.read()
    except (OSError, ValueError):  # a missing file, or one that is not UTF-8 (or a path with a NUL)
        return None


def text(element: ET.Element | None, name: str) -> str | None:
    if element is None:
        return None
    child = element.find(POM_NS + name)
    if child is None:
        child = element.find(name)
    return child.text.strip() if child is not None and child.text else None


def coordinates(
    project_dir: str,
) -> tuple[str | None, str | None, str | None, str | None, str | None] | None:
    """(own groupId, own artifactId, parent groupId, parent artifactId, parent version) of pom.xml."""
    source = read(os.path.join(project_dir, "pom.xml"))
    if source is None:
        return None
    try:
        root = ET.fromstring(source)
    except ET.ParseError:
        return None
    parent = root.find(POM_NS + "parent")
    if parent is None:
        parent = root.find("parent")
    return (
        text(root, "groupId") or text(parent, "groupId"),
        text(root, "artifactId"),
        text(parent, "groupId"),
        text(parent, "artifactId"),
        text(parent, "version"),
    )


def front_matter(source: str) -> dict[str, str]:
    """The key: value lines between the project file's opening --- lines."""
    lines = source.splitlines()
    values = {}
    if lines and lines[0].strip() == "---":
        for line in lines[1:]:
            if line.strip() == "---":
                break
            key, sep, value = line.partition(":")
            if sep and key.strip() and value.strip():
                values[key.strip()] = value.strip()
    return values


def plugin_version(plugin_root: str) -> str:
    try:
        manifest = json.loads(read(os.path.join(plugin_root, ".claude-plugin", "plugin.json")) or "{}")
    except ValueError:
        manifest = {}
    return manifest.get("version") or SNAPSHOT


def series(version: str) -> tuple[int, int] | None:
    """The series of a snapshot, X.Y-SNAPSHOT; None for any other version."""
    found = re.fullmatch(r"([0-9]+)\.([0-9]+)-SNAPSHOT", version)
    return (int(found[1]), int(found[2])) if found else None


def marketplace_for(version: str) -> tuple[str, str]:
    """The marketplace name and git ref that a project on this parent version pins."""
    if series(version):
        return "soliscode-main", "main"
    return f"soliscode-{version}", f"v{version}"


def commands(version: str) -> str:
    name, ref = marketplace_for(version)
    return (
        f"`claude plugin marketplace add {URL}#{ref}`, then "
        f"`claude plugin install soliscode@{name} --scope project`, and restart Claude Code"
    )


def working_copy(plugin_root: str) -> str | None:
    """The soliscode-parent working copy whose claude-plugin/ is the plugin's root, if it is one.

    A root under plugins/cache/ or plugins/marketplaces/ is an install, never a working copy: a git
    marketplace's clone (~/.claude/plugins/marketplaces/soliscode-X.Y.Z/) has this repository's pom.xml
    beside claude-plugin/ too.
    """
    root = os.path.realpath(plugin_root)
    if marketplace_of(plugin_root) or marketplace_of(root):  # as given, and resolved: ~/.claude/plugins may be a link
        return None
    clone = os.path.dirname(root)
    coords = coordinates(clone)
    if coords and coords[0] == "com.soliscode" and coords[1] == "soliscode-parent":
        return clone
    return None


def marketplace_of(plugin_root: str) -> str | None:
    """The marketplace named in a root under plugins/cache/<marketplace>/ or plugins/marketplaces/<marketplace>/."""
    parts = os.path.normpath(plugin_root).split(os.sep)
    for i in range(len(parts) - 2):
        if parts[i] == "plugins" and parts[i + 1] in ("cache", "marketplaces"):
            return parts[i + 2]
    return None


def linked_worktree(workspace: str, clone: str) -> bool:
    """Whether the git checkout holding <workspace> is a linked worktree of <clone>.

    The nearest .git at or above the workspace is a file whose gitdir: (absolute, or relative to the
    file's directory, as git's worktree.useRelativePaths writes it) lies under <clone>/.git/worktrees/.
    """
    d = os.path.realpath(workspace)
    while True:
        dot_git = os.path.join(d, ".git")
        if os.path.isdir(dot_git):
            return False
        if os.path.isfile(dot_git):
            m = re.search(r"^\s*gitdir:\s*(.+?)\s*$", read(dot_git) or "", re.MULTILINE)
            if not m:
                return False
            gitdir = os.path.realpath(os.path.join(d, m.group(1)))  # join keeps an absolute path as it is
            worktrees = os.path.realpath(os.path.join(clone, ".git", "worktrees"))
            return gitdir.startswith(worktrees + os.sep)
        parent = os.path.dirname(d)
        if parent == d:
            return False
        d = parent


SETUP = (
    "in a terminal, restart Claude Code from the repository's root with: claude --plugin-dir "
    "claude-plugin; in the desktop app, from the clone's root on main, run `claude plugin marketplace "
    'add "$PWD" --scope local` and `claude plugin install soliscode@soliscode-main --scope local`, '
    "then restart the session"
)


def check_own(project_dir: str, plugin_root: str, version: str, event: dict[str, object]) -> tuple[list[str], str]:
    """soliscode-parent itself: the plugin must be the working copy's (docs: "The desktop app")."""
    clone = working_copy(plugin_root)
    workspace = event.get("cwd") or project_dir
    try:
        in_worktree = (
            clone is not None
            and event.get("source") in (None, "startup")
            and isinstance(workspace, str)
            and linked_worktree(workspace, clone)
        )
    except (OSError, ValueError):  # an odd cwd or .git file is not a worktree; never lose the rules over it
        in_worktree = False
    if in_worktree and clone:
        return (
            [
                (
                    f"this session is in a git worktree, {workspace}, but the plugin was loaded from the clone "
                    f"it was made from, {os.path.join(clone, 'claude-plugin')}, whose edits are not this "
                    f"worktree's"
                )
            ],
            (
                "in the desktop app, open the clone itself, without a worktree; in a terminal, run "
                "claude --plugin-dir claude-plugin in the worktree"
            ),
        )
    expected = os.path.realpath(os.path.join(project_dir, "claude-plugin"))
    if os.path.realpath(plugin_root) == expected:
        return [], ""
    if clone:
        return (
            [
                (
                    f"in soliscode-parent the plugin must be loaded from this working copy, {expected}, but this "
                    f"session loaded it from another working copy of soliscode-parent, {clone} (by --plugin-dir, or "
                    f"because its desktop setup took the marketplace name soliscode-main, which one user has once)"
                )
            ],
            SETUP,
        )
    problem = (
        f"in soliscode-parent the plugin must be loaded from the working copy, {expected}, but this "
        f"session loaded soliscode {version} from {plugin_root}"
    )
    market = marketplace_of(plugin_root) or (None if version == SNAPSHOT else f"soliscode-{version}")
    if market and market != "soliscode-main":
        return [problem], (
            f"disable the release for this repository with `claude plugin disable "
            f"soliscode@{market} --scope local`, then: " + SETUP
        )
    return [problem], (
        "if Claude Code was started with --plugin-dir naming another directory, restart it "
        "without; otherwise the marketplace name soliscode-main now points elsewhere (a child's "
        "git copy of main, or another clone); " + SETUP
    )


def mapping(value: object) -> dict[str, Any]:
    """The value if it is a JSON object, else an empty one: a malformed setting is a mismatch, not a crash."""
    return value if isinstance(value, dict) else {}


def snapshot_age(parent_version: str) -> int:
    """-1 for a snapshot from before SNAPSHOT, 1 for one after it, 0 for SNAPSHOT itself or a release."""
    parent, own = series(parent_version), series(SNAPSHOT)
    if parent is None or own is None or parent == own:
        return 0
    return -1 if parent < own else 1


def check_child(project_dir: str, parent_version: str, version: str) -> list[str]:
    problems = []
    name, ref = marketplace_for(parent_version)
    age = snapshot_age(parent_version)
    if age < 0:
        problems.append(
            f"the project's parent is com.soliscode:soliscode-parent:{parent_version}, an older snapshot, which "
            f"nothing updates any more; the parent's snapshot is now {SNAPSHOT}"
        )
    elif age > 0:
        problems.append(
            f"the project's parent is com.soliscode:soliscode-parent:{parent_version}, a snapshot newer than the "
            f"plugin loaded in this session, {version}"
        )
    elif version != parent_version:
        problems.append(
            f"the project's parent is com.soliscode:soliscode-parent:{parent_version}, but the "
            f"soliscode plugin loaded in this session is {version}"
        )
    settings_text = read(os.path.join(project_dir, ".claude", "settings.json"))
    try:
        settings = json.loads(settings_text) if settings_text else {}
    except ValueError:
        settings = None
    if not isinstance(settings, dict):
        return problems + [".claude/settings.json is not a JSON object, so the plugin's pin cannot be read"]
    markets = mapping(settings.get("extraKnownMarketplaces"))
    ours = {k: v for k, v in markets.items() if k.startswith("soliscode-")}
    enabled = [k for k, v in mapping(settings.get("enabledPlugins")).items() if k.startswith("soliscode@") and v]
    if set(ours) != {name}:
        problems.append(
            f".claude/settings.json names the marketplace {', '.join(sorted(ours)) or '(none)'}; "
            f"it should name {name} alone"
        )
    else:
        source = mapping(mapping(ours[name]).get("source"))
        if source.get("ref") != ref:
            problems.append(f".claude/settings.json pins {name} at ref {source.get('ref')}; it should be {ref}")
        if source.get("source") != "git" or source.get("url") != URL:
            problems.append(
                f".claude/settings.json takes {name} from {source.get('source')} {source.get('url')}; "
                f"it should be the git source {URL}"
            )
    if enabled != [f"soliscode@{name}"]:
        problems.append(
            f".claude/settings.json enables {', '.join(enabled) or 'no soliscode plugin'}; "
            f"it should enable soliscode@{name}"
        )
    agents = read(os.path.join(project_dir, "AGENTS.md")) or ""
    named = set(re.findall(r"plugins/marketplaces/(soliscode-[A-Za-z0-9._-]+?)/", agents))
    if named - {name}:
        problems.append(f"AGENTS.md names the plugin's copy at {', '.join(sorted(named))}; it should be {name}")
    return problems


def main() -> None:
    try:
        event = json.load(sys.stdin)
    except ValueError:
        event = None
    if not isinstance(event, dict):
        event = {}  # the event is used only for its cwd and source; never fail a session start on it
    project_dir = os.environ.get("CLAUDE_PROJECT_DIR") or os.getcwd()
    plugin_root = os.environ.get("CLAUDE_PLUGIN_ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    version = plugin_version(plugin_root)

    problems: list[str] = []
    fix = ""
    coords = coordinates(project_dir)
    if coords and coords[0] == "com.soliscode" and coords[1] == "soliscode-parent":
        problems, fix = check_own(project_dir, plugin_root, version, event)
    elif coords and coords[2] == "com.soliscode" and coords[3] == "soliscode-parent" and coords[4]:
        try:
            problems = check_child(project_dir, coords[4], version)
            clone = working_copy(plugin_root)
            if clone:  # by --plugin-dir, or by a clone's desktop setup on the snapshot
                problems.append(
                    f"the plugin was loaded from a working copy of soliscode-parent, "
                    f"{os.path.join(clone, 'claude-plugin')} (by --plugin-dir, or by a clone's desktop "
                    f"setup that took the marketplace name soliscode-main), not from the release "
                    f"the project pins"
                )
        except Exception as e:  # noqa: BLE001  report the check's own failure as a mismatch, and still add the rules
            problems = [f"the plugin's pin could not be checked ({type(e).__name__}: {e})"]
        if problems:
            name, ref = marketplace_for(coords[4])
            fix = (
                f"in .claude/settings.json, name the marketplace {name} at ref {ref} and enable "
                f"soliscode@{name}, with the <parent> version, in one commit; point AGENTS.md at "
                f"~/.claude/plugins/marketplaces/{name}/claude-plugin/; then run {commands(coords[4])}"
            )
            if snapshot_age(coords[4]) > 0:
                fix += (
                    "; if soliscode-main is there already, update it: `claude plugin marketplace update "
                    "soliscode-main`, then `claude plugin update soliscode@soliscode-main --scope project`, and "
                    "restart Claude Code"
                )
            if working_copy(plugin_root):
                fix = "if Claude Code was started with --plugin-dir, restart it without; otherwise " + fix
            if snapshot_age(coords[4]) < 0:  # first, whichever way the plugin was loaded
                fix = f"set the <parent> version to {SNAPSHOT}; " + fix

    parts = []
    if problems:
        parts.append(
            "STOP: the soliscode plugin does not match this project. Tell the user this, and do "
            "nothing else until it is fixed:\n- " + "\n- ".join(problems) + "\nTo fix it: " + fix
        )
    rules = read(os.path.join(plugin_root, "rules.md"))
    if rules:
        parts.append(f"The soliscode plugin {version} is loaded from {plugin_root}. Its shared rules:\n\n{rules}")
    project_file = read(os.path.join(project_dir, ".claude", "soliscode-project.md"))
    if project_file:
        # The file itself is read where a skill needs it: Claude Code keeps only a short preview of a
        # hook's context past about 10,000 characters, and the rules must arrive whole.
        values = front_matter(project_file)
        named = ", ".join(f"{k} {v}" for k, v in values.items()) or "no front matter"
        parts.append(
            "This project's file for the soliscode plugin is .claude/soliscode-project.md "
            f"({named}). Read it before a shared skill or review uses its sections (Labels, "
            "Other projects, Decisions that are the user's, Design, Implement, Review focus)."
        )
    else:
        parts.append(
            "This project has no .claude/soliscode-project.md: the soliscode plugin's shared skills "
            "need it, and stop without it."
        )
    output: dict[str, object] = {
        "hookSpecificOutput": {"hookEventName": "SessionStart", "additionalContext": "\n\n".join(parts)}
    }
    if problems:
        output["systemMessage"] = (
            "The soliscode plugin does not match this project: " + "; ".join(problems) + ". To fix it: " + fix
        )
    print(json.dumps(output))
    sys.exit(0)


if __name__ == "__main__":
    try:
        main()
    except Exception as e:  # noqa: BLE001  never fail a session start; say what went wrong instead
        print(json.dumps({"systemMessage": f"The soliscode plugin's session hook failed: {e}"}))
        sys.exit(0)
