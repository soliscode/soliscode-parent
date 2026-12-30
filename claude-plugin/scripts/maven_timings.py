# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

"""The timing report of a Maven build: each gate's time, by its execution ids, and each module's.

Added in soliscode-parent #43 (docs/design/reference/categories.md, section 5), for the projects that build on
soliscode-parent: a merge's or a release's verify is timed, and the report posted to the task's issue. The build's
log must carry a timestamp on each line, which two properties give it (a child puts them in its .mvn/maven.config,
one per line):

    -Dorg.slf4j.simpleLogger.showDateTime=true
    -Dorg.slf4j.simpleLogger.dateTimeFormat=yyyy-MM-dd-HH:mm:ss.SSSXXX

Usage:
    python3 -I maven_timings.py report <log> [--category <name>] [--out <file>]
    python3 -I maven_timings.py run [--out <file>] -- mvn <argument>...

report reads the log of a build that wrote those timestamps, prints the report and writes it to <file>, or to a
temporary file it names. run, for a build with no script of its own, runs Maven with the two properties added, passes
its output through, keeps a copy, and reports as report does, the category read from its -P, green or failed; it
exits with Maven's status. A log with no such timestamps gets no table: report says so and exits 2.
"""

import datetime
import os
import re
import subprocess
import sys
import tempfile
from collections.abc import Callable, Iterable, Sequence

# One goal: its module, plugin, goal, execution id and seconds.
Goal = tuple[str, str, str, str, float]

PROPERTIES = [
    "-Dorg.slf4j.simpleLogger.showDateTime=true",
    "-Dorg.slf4j.simpleLogger.dateTimeFormat=yyyy-MM-dd-HH:mm:ss.SSSXXX",
]

# A line as the two properties write it: the date, the time and the offset, then the level.
LINE = re.compile(
    r"^(\d{4}-\d{2}-\d{2})-(\d{2}:\d{2}:\d{2}\.\d{3})(Z|[+-]\d{2}:\d{2}) \[(?:INFO|WARNING|ERROR|DEBUG)\] (.*)$"
)
GOAL = re.compile(r"^--- (?:[\w.-]+:)?([\w.-]+):[\w.-]+:([\w-]+) \(([^)]+)\) @ ([\w.-]+) ---$")
MODULE = re.compile(r"^-+< ([\w.-]+):([\w.-]+) >-+$")
END = re.compile(r"^(?:Reactor Summary.*|BUILD (?:SUCCESS|FAILURE))$")
OUTCOME = re.compile(r"^BUILD (SUCCESS|FAILURE)$")
TOTAL = re.compile(r"^Total time:\s+(.+)$")
PARALLEL = re.compile(r"^Using the MultiThreadedBuilder implementation with a thread count of (\d+)$")

# Each gate by the execution ids "The gates a child gets" names (soliscode-parent's CLAUDE.md), in the order of the
# report; an execution named by none is "Other".
GATES: list[tuple[str, Callable[[str, str], bool]]] = [
    ("Gate guard", lambda e, p: e.startswith("soliscode-guard")),
    ("Enforcer", lambda e, p: e in ("soliscode-enforcer", "soliscode-enforcer-iterate")),
    ("Checkstyle", lambda e, p: e == "soliscode-checkstyle"),
    ("Licences", lambda e, p: e in ("soliscode-license", "soliscode-license-shipped")),
    ("Compile, with ErrorProne and NullAway where on", lambda e, p: e in ("default-compile", "default-testCompile")),
    ("Unit tests", lambda e, p: e == "default-test"),
    ("Architecture", lambda e, p: e == "soliscode-architecture"),
    ("Integration tests", lambda e, p: e == "soliscode-integration-test"),
    (
        "Coverage",
        lambda e, p: (
            e
            in (
                "soliscode-prepare-agent",
                "soliscode-coverage-minimum",
                "soliscode-coverage-report",
                "soliscode-coverage-check",
            )
            or e.startswith("soliscode-architecture-coverage")
        ),
    ),
    ("Javadoc", lambda e, p: e == "soliscode-javadoc"),
    ("Dependencies", lambda e, p: e == "soliscode-dependency-analysis"),
    ("Bug patterns", lambda e, p: e in ("soliscode-spotbugs", "soliscode-architecture-spotbugs")),
    (
        "API compatibility",
        lambda e, p: (
            e
            in (
                "soliscode-api-compatibility",
                "soliscode-architecture-api-compatibility",
                "soliscode-api-version",
                "soliscode-api-unreleased",
                "soliscode-api-baseline",
            )
        ),
    ),
    ("Mutation", lambda e, p: e in ("soliscode-mutation", "soliscode-mutation-minimum")),
    ("Child projects (invoker)", lambda e, p: p == "invoker"),
]

CATEGORIES = {"soliscode-iterate": "iteration", "soliscode-merge": "pre-merge"}


class NoTimestamps(Exception):
    """The log has no goal with the timestamps the report needs."""


class ParallelBuild(Exception):
    """The log is of a parallel build (mvn -T), whose goals interleave: one goal's lines do not end another's."""


def parse_time(date: str, time: str, offset: str) -> datetime.datetime:
    """The instant a line's timestamp names, with its offset."""
    offset = "+00:00" if offset == "Z" else offset
    return datetime.datetime.fromisoformat(f"{date}T{time}{offset}")


def outcome(lines: Iterable[str]) -> str | None:
    """The build's outcome as its log says it: SUCCESS, FAILURE, or None for a log cut short."""
    found = None
    for raw in lines:
        match = LINE.match(raw.rstrip("\n"))
        ended = OUTCOME.match(match.group(4).strip()) if match else None
        if ended:
            found = ended.group(1)
    return found


def timings(
    lines: Iterable[str],
) -> tuple[list[Goal], datetime.datetime, datetime.datetime, str | None]:
    """Each goal's (module, plugin, goal, execution id, seconds), the first and last timestamps, and Maven's total.

    A goal runs from its header to the next of: another goal's header, a module's start (Maven's
    -----< groupId:artifactId >----- line, not a plugin's own "Building jar: ..." line), the reactor summary, or the
    build's outcome, which ends a single-module build's last goal.
    """
    goals: list[Goal] = []
    first: datetime.datetime | None = None
    last: datetime.datetime | None = None
    total = None
    current: tuple[str, str, str, str, datetime.datetime] | None = None  # (module, plugin, goal, execution, start)
    for raw in lines:
        match = LINE.match(raw.rstrip("\n"))
        if not match:
            continue
        when = parse_time(match.group(1), match.group(2), match.group(3))
        text = match.group(4).strip()
        threads = PARALLEL.match(text)
        if threads and int(threads.group(1)) > 1:
            raise ParallelBuild(threads.group(1))
        first = first or when
        last = when
        goal = GOAL.match(text)
        boundary = goal or MODULE.match(text) or END.match(text)
        if boundary and current:
            goals.append(current[:4] + ((when - current[4]).total_seconds(),))
            current = None
        if goal:
            current = (goal.group(4), goal.group(1), goal.group(2), goal.group(3), when)
        found = TOTAL.match(text)
        if found:
            total = found.group(1)
    if current and last:
        goals.append(current[:4] + ((last - current[4]).total_seconds(),))
    if first is None or last is None or not goals:
        raise NoTimestamps()
    return goals, first, last, total


def gate(execution: str, plugin: str) -> str:
    """The gate an execution belongs to."""
    for name, matches in GATES:
        if matches(execution, plugin):
            return name
    return "Other"


def seconds(value: float) -> str:
    """A duration as the report writes it."""
    if value >= 60:
        return f"{int(value // 60)} min {value % 60:.1f} s"
    return f"{value:.1f} s"


def report(
    lines: Sequence[str], category: str | None = None, source: str | None = None, status: int | None = None
) -> str:
    """The report, in Markdown; status is Maven's exit status, where run knows it."""
    goals, first, last, total = timings(lines)
    result = outcome(lines)
    if status is not None and status != 0:
        result = f"FAILURE (Maven's exit status {status})"
    elif result is None:
        result = "not in the log (cut short)" if status is None else "SUCCESS"
    spent = sum(goal[4] for goal in goals) or 1.0
    by_gate: dict[str, float] = {}
    by_module: dict[str, float] = {}
    for module, plugin, _name, execution, duration in goals:
        name = gate(execution, plugin)
        by_gate[name] = by_gate.get(name, 0.0) + duration
        by_module[module] = by_module.get(module, 0.0) + duration
    order = [name for name, _ in GATES] + ["Other"]
    out = ["## Build timing", ""]
    out.append(f"- Outcome: {result}")
    out.append(f"- Category: {category or 'not given'}")
    if source:
        out.append(f"- Log: `{source}`")
    out.append(f"- From {first.isoformat(timespec='seconds')} to {last.isoformat(timespec='seconds')}")
    out.append(
        f"- Total: {total or seconds((last - first).total_seconds())}"
        + (" (Maven's Total time)" if total else " (the last timestamp less the first)")
    )
    out += ["", "| Gate | Time | Share |", "|---|---:|---:|"]
    for name in order:
        if name in by_gate:
            out.append(f"| {name} | {seconds(by_gate[name])} | {100 * by_gate[name] / spent:.0f}% |")
    out += ["", "| Module | Time |", "|---|---:|"]
    for module, duration in sorted(by_module.items(), key=lambda item: -item[1]):
        out.append(f"| {module} | {seconds(duration)} |")
    return "\n".join(out) + "\n"


def default_out() -> str:
    """A temporary file of this run's own for the report, named by the date (mkstemp: never another run's)."""
    stamp = datetime.datetime.now().strftime("%Y%m%d-%H%M%S")
    descriptor, path = tempfile.mkstemp(prefix=f"soliscode-timings-{stamp}-", suffix=".md")
    os.close(descriptor)
    return path


def write(text: str, out: str) -> None:
    """Prints the report and writes it to out, which it names."""
    print(text, end="")
    with open(out, "w", encoding="utf-8") as stream:
        stream.write(text)
    print(f"maven_timings.py: the report is in {out}")


def category_of(arguments: Sequence[str]) -> str:
    """The category a Maven command line asks for, from its -P."""
    profiles: list[str] = []
    for index, argument in enumerate(arguments):
        if argument in ("-P", "--activate-profiles") and index + 1 < len(arguments):
            profiles += arguments[index + 1].split(",")
        elif argument.startswith("-P") and len(argument) > 2:
            profiles += argument[2:].split(",")
    for profile in profiles:
        if profile.strip() in CATEGORIES:
            return CATEGORIES[profile.strip()]
    return "pre-release (the full suite)"


def option(arguments: list[str], name: str) -> str | None:
    """Removes --name <value> from arguments, and returns the value."""
    if name in arguments:
        index = arguments.index(name)
        if index + 1 >= len(arguments):
            sys.exit(f"maven_timings.py: {name} needs a value")
        value = arguments[index + 1]
        del arguments[index : index + 2]
        return value
    return None


def main(argv: Sequence[str]) -> int:
    if not argv or argv[0] not in ("report", "run"):
        sys.exit(
            "usage: maven_timings.py report <log> [--category <name>] [--out <file>]\n"
            "       maven_timings.py run [--out <file>] -- mvn <argument>..."
        )
    command, arguments = argv[0], list(argv[1:])
    if command == "report":
        category = option(arguments, "--category")
        out = option(arguments, "--out") or default_out()
        if len(arguments) != 1:
            sys.exit("maven_timings.py: report takes one log")
        with open(arguments[0], encoding="utf-8", errors="replace") as stream:
            lines = stream.readlines()
        try:
            write(report(lines, category, arguments[0]), out)
        except ParallelBuild as threads:
            print(
                f"maven_timings.py: {arguments[0]} is a parallel build ({threads} threads), whose goals interleave; "
                "time a build without -T",
                file=sys.stderr,
            )
            return 2
        except NoTimestamps:
            print(
                f"maven_timings.py: {arguments[0]} has no goal with a timestamp of the form the report reads; build "
                "with the two properties (" + " ".join(PROPERTIES) + ")",
                file=sys.stderr,
            )
            return 2
        return 0
    out = option(arguments, "--out") or default_out()
    if "--" not in arguments or arguments.index("--") + 1 >= len(arguments):
        sys.exit("maven_timings.py: run takes -- mvn <argument>...")
    maven = arguments[arguments.index("--") + 1 :]
    log_path = (out.removesuffix(".md")) + ".log"
    process = subprocess.Popen(
        [maven[0]] + PROPERTIES + maven[1:],
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        errors="replace",
    )
    lines = []
    with open(log_path, "w", encoding="utf-8") as log:
        for line in process.stdout or ():
            sys.stdout.write(line)
            log.write(line)
            lines.append(line)
    status = process.wait()
    print(f"maven_timings.py: Maven's log is in {log_path}")
    try:
        write(report(lines, category_of(maven[1:]), log_path, status), out)
    except ParallelBuild as threads:
        print(
            f"maven_timings.py: a parallel build ({threads} threads), whose goals interleave; no report",
            file=sys.stderr,
        )
    except NoTimestamps:
        print("maven_timings.py: the build wrote no goal with a timestamp; no report", file=sys.stderr)
    return status


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
