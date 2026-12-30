# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
"""Judges OSV-Scanner's result for scripts/checks.sh (docs/design/reference/script-checks.md, section 2).

Usage: osv_report.py config <osv-scanner.toml>
       osv_report.py result <result.json> <the scanner's exit status> <bom.json>

config refuses an exception file that holds anything but [[IgnoredVulns]] entries with an id and a reason, and prints
what it accepts. result fails on a High, a Critical or an unrated finding, and prints the others
and how many libraries the SBOM has.
"""

import json
import sys
import tomllib
from typing import Any, NoReturn

HIGH = 7.0
LOWER = {"LOW", "MODERATE"}
KEYS = {"id", "reason", "effectiveUntil"}


def die(message: str) -> NoReturn:
    sys.exit(f"checks.sh: vulnerabilities: {message}")


def config(path: str) -> None:
    try:
        with open(path, "rb") as f:
            settings = tomllib.load(f)
    except (OSError, ValueError) as e:
        die(f"{path} could not be read: {e}")
    entries = settings.pop("IgnoredVulns", [])
    if settings:
        die(f"{path} has {', '.join(sorted(settings))}: only [[IgnoredVulns]] is allowed, one finding at a time")
    if not isinstance(entries, list):
        die(f"{path}: IgnoredVulns is not a list of entries")
    for entry in entries:
        if not isinstance(entry, dict) or not set(entry) <= KEYS:
            die(f"{path}: an entry may hold {', '.join(sorted(KEYS))} alone: {entry}")
        for key in ("id", "reason"):
            if not isinstance(entry.get(key), str) or not entry[key].strip():
                die(f"{path}: an entry has no {key}: {entry}")
        until = f", until {entry['effectiveUntil']}" if "effectiveUntil" in entry else ""
        print(f"checks.sh: vulnerabilities: accepted: {entry['id']}{until}: {entry['reason']}")


def score(group: dict[str, Any]) -> float | None:
    try:
        return float(group.get("max_severity") or "")
    except ValueError:
        return None


def listed(bom: str) -> int:
    """How many libraries the SBOM names, so that a list cut short shows."""
    try:
        with open(bom, encoding="utf-8") as f:
            return len(json.load(f).get("components") or [])
    except (OSError, ValueError, AttributeError) as e:
        die(f"{bom} could not be read: {e}")


def result(path: str, status: int, bom: str) -> None:
    if status not in (0, 1):
        why = "it read no packages" if status == 128 else "it could not finish; is the network there?"
        die(f"OSV-Scanner exited {status}: {why}")
    found = 0
    failing = 0
    try:
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
        for source in data["results"] or []:
            for package in source["packages"]:
                name = f"{package['package']['name']} {package['package']['version']}"
                ratings = {
                    v["id"]: (v.get("database_specific") or {}).get("severity")
                    for v in package.get("vulnerabilities") or []
                }
                for group in package.get("groups") or []:
                    found += 1
                    rated = score(group)
                    names = {ratings.get(i) for i in group["ids"]}
                    if rated is not None:
                        fails, shown = rated >= HIGH, f"score {rated:g}"
                    else:
                        fails = not names <= LOWER
                        shown = f"no score, rated {', '.join(sorted(str(n) for n in names))}"
                    failing += fails
                    word = "FAILS" if fails else "below High"
                    link = f"https://osv.dev/{group['ids'][0]}"
                    print(f"checks.sh: vulnerabilities: {word}: {name}: {', '.join(group['ids'])} ({shown}) {link}")
    except (OSError, ValueError, KeyError, TypeError, IndexError, AttributeError) as e:
        die(f"OSV-Scanner's result could not be read ({type(e).__name__}: {e})")
    if (status == 1) != (found > 0):
        die(f"OSV-Scanner exited {status}, but its result has {found} findings: its format may have changed")
    if failing:
        # exit 3, which verify.sh tells from a scan that did not happen
        print(f"checks.sh: vulnerabilities: {failing} at High or Critical, or unrated", file=sys.stderr)
        sys.exit(3)
    print(f"checks.sh: vulnerabilities: none at High or above ({found} below), in {listed(bom)} libraries")


def main() -> None:
    match sys.argv[1:]:
        case ["config", path]:
            config(path)
        case ["result", path, status, bom]:
            result(path, int(status), bom)
        case _:
            sys.exit(__doc__)


if __name__ == "__main__":
    main()
