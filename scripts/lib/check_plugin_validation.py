# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
"""Judge `claude plugin validate --strict --json` results for the soliscode plugin
(docs/design/reference/claude-plugin.md, "Tests"). Used by scripts/test-plugin.sh, and tested by
claude-plugin/tests/test_hooks.py.

  python3 -I check_plugin_validation.py <marketplace.json> <plugin.json> <marketplace result> <plugin result>

Fails on any error or warning, in the manifest or in a component the validator read (skills, agents,
hooks.json: its "contents"), but one: where the plugin has no version (on main, on purpose), the
validator's warning that it has none. It also checks that the marketplace lists the plugin once, at
./claude-plugin, without a version, and is named for the plugin's version (soliscode-main without one).
"""

import json
import sys
from typing import Any


def problems(marketplace: dict[str, Any], plugin: dict[str, Any], results: list[Any]) -> list[str]:
    version = plugin.get("version")
    found = []
    for result in results:
        if not isinstance(result, dict) or "manifest" not in result:
            found.append("claude plugin validate gave no result")
            continue
        for part in [result.get("manifest") or {}, *(result.get("contents") or [])]:
            where = part.get("file") or "?"
            for e in part.get("errors") or []:
                found.append(f"{where}: {e.get('path')}: {e.get('message')}")
            for w in part.get("warnings") or []:
                if (
                    version is None
                    and (w.get("path") or "").endswith("version")
                    and "No version specified" in (w.get("message") or "")
                ):
                    continue
                found.append(f"{where}: {w.get('path')}: {w.get('message')} (warning)")
    expected = "soliscode-main" if version is None else f"soliscode-{version}"
    if marketplace.get("name") != expected:
        found.append(
            f"the marketplace is named {marketplace.get('name')!r}; with the plugin at "
            f"{version or 'no version (main)'} it must be {expected!r}"
        )
    entries = [p for p in marketplace.get("plugins") or [] if p.get("name") == "soliscode"]
    if len(entries) != 1 or entries[0].get("source") != "./claude-plugin":
        found.append("the marketplace must list the plugin soliscode once, at ./claude-plugin")
    elif "version" in entries[0]:
        found.append("the marketplace gives the plugin a version; plugin.json is the one place it is written")
    return found


def load(path: str) -> Any:
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return None


def main() -> None:
    if len(sys.argv) != 5:
        sys.exit(__doc__)
    marketplace, plugin = load(sys.argv[1]) or {}, load(sys.argv[2]) or {}
    found = problems(marketplace, plugin, [load(sys.argv[3]), load(sys.argv[4])])
    if found:
        sys.exit("the plugin does not validate:\n- " + "\n- ".join(found))
    name = marketplace.get("name")
    print(
        f"test-plugin.sh: the marketplace {name} and the plugin soliscode {plugin.get('version') or '(main)'} validate"
    )


if __name__ == "__main__":
    main()
