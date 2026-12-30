# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
"""Check every relative link in the user guide.

Run from the repository root:

  python3 -I .claude/skills/guide/scripts/check_links.py docs/guide

For each Markdown file under the directory, every link and image of the form [text](target) or ![alt](target),
and every reference definition ([name]: target), whose target is not a URL (any scheme:, such as https:), must
name a file or directory that exists. Where it has a #anchor, the anchor must match a heading in that Markdown
file, by GitLab's rule:

- the heading text in lower case, with inline code and link syntax reduced to their text;
- every character but letters, digits, _, - and spaces removed;
- spaces become -, and a run of - becomes one;
- a heading repeated on the page gets -1, -2 and so on.

Links in fenced code blocks (``` or ~~~, of any length, indented at most three spaces) and in inline code are
not links; footnotes ([^1]: text) are not definitions. Prints each broken
link as path:line and exits 1 if there is any.
"""

import os
import re
import sys
from collections.abc import Iterator

LINK = re.compile(r'!?\[[^\]]*\]\(\s*(?:<([^>]+)>|([^)\s]+))(?:\s+(?:"[^"]*"|\'[^\']*\'))?\s*\)')
DEFINITION = re.compile(r"^\s{0,3}\[(?!\^)[^\]]+\]:\s*(?:<([^>]+)>|(\S+))")
HEADING = re.compile(r"^(#{1,6})\s+(.*?)\s*#*\s*$")
FENCE = re.compile(r"^\s{0,3}(`{3,}|~{3,})(.*)$")
SCHEME = re.compile(r"^[a-zA-Z][a-zA-Z0-9+.-]*:")


def lines_outside_fences(path: str) -> Iterator[tuple[int, str]]:
    fence = None
    with open(path, encoding="utf-8") as f:
        for number, line in enumerate(f, 1):
            m = FENCE.match(line)
            if m:
                marker, rest = m.group(1), m.group(2)
                if fence is None:
                    fence = marker
                    continue
                if marker[0] == fence[0] and len(marker) >= len(fence) and not rest.strip():
                    fence = None
                    continue
            if fence is None:
                yield number, line


def slug(text: str) -> str:
    text = re.sub(r"`([^`]*)`", r"\1", text)
    text = re.sub(r"!?\[([^\]]*)\]\([^)]*\)", r"\1", text)
    text = re.sub(r"[^\w\- ]", "", text.lower(), flags=re.UNICODE)
    return re.sub(r"-+", "-", text.replace(" ", "-"))


def anchors(path: str) -> set[str]:
    found: set[str] = set()
    seen: dict[str, int] = {}
    for _, line in lines_outside_fences(path):
        m = HEADING.match(line)
        if not m:
            continue
        s = slug(m.group(2))
        n = seen.get(s, 0)
        seen[s] = n + 1
        found.add(s if n == 0 else f"{s}-{n}")
    return found


def targets(line: str) -> Iterator[str]:
    for angle, bare in LINK.findall(line):
        yield angle or bare
    m = DEFINITION.match(line)
    if m:
        yield m.group(1) or m.group(2)


def main(root: str) -> int:
    broken = 0
    pages = 0
    cache: dict[str, set[str]] = {}
    for directory, _, files in os.walk(root):
        for name in sorted(files):
            if not name.endswith(".md"):
                continue
            pages += 1
            path = os.path.join(directory, name)
            for number, line in lines_outside_fences(path):
                for target in targets(re.sub(r"`[^`]*`", "", line)):
                    if SCHEME.match(target):
                        continue
                    file_part, _, anchor = target.partition("#")
                    dest = os.path.normpath(os.path.join(directory, file_part)) if file_part else path
                    problem = None
                    if not os.path.exists(dest):
                        problem = "no such file"
                    elif anchor and dest.endswith(".md"):
                        if dest not in cache:
                            cache[dest] = anchors(dest)
                        if anchor not in cache[dest]:
                            problem = f"no heading for #{anchor}"
                    if problem:
                        broken += 1
                        print(f"{path}:{number}: {target}: {problem}")
    # A directory that is missing, or holds no page, would pass with nothing checked (#40, Codex's code review).
    if pages == 0:
        print(f"{root}: no Markdown page to check")
        return 1
    if broken:
        print(f"{broken} broken link(s)")
        return 1
    print("all links resolve")
    return 0


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("usage: check_links.py <directory>")
    sys.exit(main(sys.argv[1]))
