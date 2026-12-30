# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

"""Tests of scripts/maven_timings.py, the timing report (soliscode-parent #43; docs/design/reference/categories.md,
section 5): on logs of real builds of a single module and of two modules, on lines written to show each boundary, a
build across midnight and the end of daylight saving time, a log with no timestamps, and run with a stand-in mvn."""

import os
import pathlib
import stat
import subprocess
import sys
import tempfile
import unittest
from collections.abc import Iterable

HERE = pathlib.Path(__file__).resolve().parent
TOOL = HERE.parent / "scripts" / "maven_timings.py"
FIXTURES = HERE / "fixtures" / "maven-timings"
sys.path.insert(0, str(TOOL.parent))

import maven_timings


def line(stamp: str, text: str, level: str = "INFO") -> str:
    """A log line as the two properties write it."""
    return f"{stamp} [{level}] {text}\n"


def goal(stamp: str, plugin: str, name: str, execution: str, module: str) -> str:
    return line(stamp, f"--- {plugin}:1.0:{name} ({execution}) @ {module} ---")


def durations(lines: Iterable[str]) -> dict[str, float]:
    """Each goal's seconds, by its execution id."""
    goals, _first, _last, _total = maven_timings.timings(lines)
    return {execution: round(seconds, 3) for _module, _plugin, _name, execution, seconds in goals}


class RealLogs(unittest.TestCase):
    def test_single_module_log_times_its_last_goal_to_the_outcome(self) -> None:
        lines = (FIXTURES / "single-module.txt").read_text(encoding="utf-8").splitlines(keepends=True)
        goals, _first, _last, total = maven_timings.timings(lines)
        self.assertEqual(total, "4.204 s")
        self.assertEqual({goal[0] for goal in goals}, {"soliscode-architecture"})
        last = goals[-1]
        self.assertEqual((last[2], last[3]), ("verify", "soliscode-integration-test"))
        self.assertGreaterEqual(last[4], 0)
        self.assertLess(last[4], 1.0, "the last goal was timed past the build's outcome")
        text = maven_timings.report(lines, "pre-merge", "single-module.txt")
        for gate in ("Checkstyle", "Unit tests", "Coverage", "Licences", "Gate guard"):
            self.assertIn(f"| {gate} |", text)
        self.assertIn("- Category: pre-merge", text)
        self.assertIn("- Outcome: SUCCESS", text)
        self.assertIn("- Total: 4.204 s (Maven's Total time)", text)

    def test_multi_module_log_times_each_module(self) -> None:
        lines = (FIXTURES / "multi-module.txt").read_text(encoding="utf-8").splitlines(keepends=True)
        goals, _first, _last, total = maven_timings.timings(lines)
        self.assertEqual(total, "4.111 s")
        self.assertEqual({goal[0] for goal in goals}, {"soliscode-build-tools", "soliscode-architecture"})
        self.assertTrue(all(goal[4] >= 0 for goal in goals))
        self.assertLess(goals[-1][4], 1.0, "the last goal was timed past the reactor summary")
        text = maven_timings.report(lines)
        self.assertIn("- Category: not given", text)
        self.assertIn("| soliscode-architecture |", text)
        self.assertIn("| soliscode-build-tools |", text)


class Boundaries(unittest.TestCase):
    def test_a_goal_ends_at_the_next_goal_not_at_a_plugins_building_line(self) -> None:
        lines = [
            line("2026-11-26-10:00:00.000-05:00", "------------------< com.soliscode.it:a >------------------"),
            line("2026-11-26-10:00:00.000-05:00", "Building a 1"),
            goal("2026-11-26-10:00:01.000-05:00", "jar", "jar", "default-jar", "a"),
            line("2026-11-26-10:00:01.500-05:00", "Building jar: /work/a/target/a-1.jar"),
            goal("2026-11-26-10:00:03.000-05:00", "javadoc", "javadoc-no-fork", "soliscode-javadoc", "a"),
            line("2026-11-26-10:00:05.000-05:00", "------------------< com.soliscode.it:b >------------------"),
            goal("2026-11-26-10:00:06.000-05:00", "surefire", "test", "default-test", "b"),
            line("2026-11-26-10:00:09.000-05:00", "BUILD SUCCESS"),
            line("2026-11-26-10:00:09.000-05:00", "Total time:  9.000 s"),
        ]
        self.assertEqual(durations(lines), {"default-jar": 2.0, "soliscode-javadoc": 2.0, "default-test": 3.0})

    def test_a_build_across_midnight(self) -> None:
        lines = [
            goal("2026-11-26-23:59:59.800-05:00", "checkstyle", "check", "soliscode-checkstyle", "a"),
            line("2026-11-27-00:00:00.300-05:00", "BUILD SUCCESS"),
        ]
        self.assertEqual(durations(lines), {"soliscode-checkstyle": 0.5})

    def test_a_build_across_the_end_of_daylight_saving_time(self) -> None:
        lines = [
            goal("2026-11-01-01:59:59.000-04:00", "checkstyle", "check", "soliscode-checkstyle", "a"),
            line("2026-11-01-01:00:01.000-05:00", "BUILD FAILURE", "ERROR"),
        ]
        self.assertEqual(durations(lines), {"soliscode-checkstyle": 2.0})

    def test_a_log_cut_short_times_its_last_goal_to_its_last_line(self) -> None:
        lines = [
            goal("2026-11-26-10:00:00.000-05:00", "surefire", "test", "default-test", "a"),
            line("2026-11-26-10:00:04.000-05:00", "Tests run: 3"),
        ]
        self.assertEqual(durations(lines), {"default-test": 4.0})
        self.assertIn("(the last timestamp less the first)", maven_timings.report(lines))
        self.assertIn("- Outcome: not in the log (cut short)", maven_timings.report(lines))

    def test_a_failed_build_says_so(self) -> None:
        lines = [
            goal("2026-11-26-15:00:00.000Z", "surefire", "test", "default-test", "a"),
            line("2026-11-26-15:00:01.000Z", "BUILD FAILURE", "ERROR"),
        ]
        self.assertIn("- Outcome: FAILURE", maven_timings.report(lines))
        self.assertEqual(durations(lines), {"default-test": 1.0})

    def test_a_log_with_no_timestamps_gets_no_report(self) -> None:
        with self.assertRaises(maven_timings.NoTimestamps):
            maven_timings.timings(["[INFO] --- surefire:3.6.1:test (default-test) @ a ---\n", "[INFO] BUILD SUCCESS\n"])
        with tempfile.TemporaryDirectory() as directory:
            log = pathlib.Path(directory, "plain.log")
            log.write_text("[INFO] --- surefire:3.6.1:test (default-test) @ a ---\n[INFO] BUILD SUCCESS\n")
            result = subprocess.run(
                [
                    sys.executable,
                    "-I",
                    str(TOOL),
                    "report",
                    str(log),
                    "--out",
                    str(pathlib.Path(directory, "report.md")),
                ],
                check=False,
                capture_output=True,
                text=True,
            )
            self.assertEqual(result.returncode, 2)
            self.assertIn("has no goal with a timestamp", result.stderr)
            self.assertFalse(pathlib.Path(directory, "report.md").exists())

    def test_a_parallel_build_gets_no_report(self) -> None:
        lines = [
            line(
                "2026-11-26-10:00:00.000-05:00",
                "Using the MultiThreadedBuilder implementation with a thread count of 4",
            ),
            goal("2026-11-26-10:00:01.000-05:00", "surefire", "test", "default-test", "a"),
            line("2026-11-26-10:00:02.000-05:00", "BUILD SUCCESS"),
        ]
        with self.assertRaises(maven_timings.ParallelBuild):
            maven_timings.timings(lines)
        one = [
            line(
                "2026-11-26-10:00:00.000-05:00",
                "Using the MultiThreadedBuilder implementation with a thread count of 1",
            )
        ] + lines[1:]
        self.assertEqual(durations(one), {"default-test": 1.0})

    def test_each_run_gets_a_report_file_of_its_own(self) -> None:
        first, second = maven_timings.default_out(), maven_timings.default_out()
        try:
            self.assertNotEqual(first, second)
        finally:
            for path in (first, second):
                os.remove(path)

    def test_each_gate_by_its_execution_ids(self) -> None:
        cases = {
            "soliscode-guard-iterate": "Gate guard",
            "soliscode-enforcer-iterate": "Enforcer",
            "soliscode-checkstyle": "Checkstyle",
            "default-compile": "Compile, with ErrorProne and NullAway where on",
            "default-test": "Unit tests",
            "soliscode-integration-test": "Integration tests",
            "soliscode-coverage-check": "Coverage",
            "soliscode-javadoc": "Javadoc",
            "soliscode-license": "Licences",
            "soliscode-license-shipped": "Licences",
            "soliscode-dependency-analysis": "Dependencies",
            "soliscode-spotbugs": "Bug patterns",
            "soliscode-guard-spotbugs": "Gate guard",
            "soliscode-guard-dependency-analysis": "Gate guard",
            "soliscode-api-compatibility": "API compatibility",
            "soliscode-api-version": "API compatibility",
            "soliscode-api-baseline": "API compatibility",
            "soliscode-guard-api-compatibility": "Gate guard",
            "soliscode-mutation": "Mutation",
            "soliscode-mutation-minimum": "Mutation",
            "soliscode-guard-mutation-full": "Gate guard",
            "soliscode-architecture": "Architecture",
            "default-jar": "Other",
        }
        for execution, name in cases.items():
            self.assertEqual(maven_timings.gate(execution, "x"), name, execution)
        self.assertEqual(maven_timings.gate("integration-test", "invoker"), "Child projects (invoker)")

    def test_the_category_from_the_command_line(self) -> None:
        self.assertEqual(maven_timings.category_of(["-B", "-P", "soliscode-merge", "verify"]), "pre-merge")
        self.assertEqual(maven_timings.category_of(["-Psoliscode-iterate,other", "verify"]), "iteration")
        self.assertEqual(maven_timings.category_of(["verify"]), "pre-release (the full suite)")


class Run(unittest.TestCase):
    def stand_in(self, directory: str, status: int) -> pathlib.Path:
        """An mvn that prints a short timestamped log, with the arguments it was given, and exits with status."""
        mvn = pathlib.Path(directory, "mvn")
        mvn.write_text(
            "#!/bin/sh\n"
            'echo "2026-11-26-10:00:00.000-05:00 [INFO] args: $*"\n'
            "echo '2026-11-26-10:00:00.000-05:00 [INFO] --- surefire:3.6.1:test (default-test) @ a ---'\n"
            "echo '2026-11-26-10:00:02.000-05:00 [INFO] BUILD SUCCESS'\n"
            f"exit {status}\n"
        )
        mvn.chmod(mvn.stat().st_mode | stat.S_IEXEC)
        return mvn

    def test_run_adds_the_properties_reports_and_keeps_mavens_status(self) -> None:
        for status in (0, 1):
            with tempfile.TemporaryDirectory() as directory:
                mvn = self.stand_in(directory, status)
                out = pathlib.Path(directory, "report.md")
                result = subprocess.run(
                    [
                        sys.executable,
                        "-I",
                        str(TOOL),
                        "run",
                        "--out",
                        str(out),
                        "--",
                        str(mvn),
                        "-P",
                        "soliscode-merge",
                        "verify",
                    ],
                    check=False,
                    capture_output=True,
                    text=True,
                    env=dict(os.environ),
                )
                self.assertEqual(result.returncode, status)
                self.assertIn("-Dorg.slf4j.simpleLogger.showDateTime=true", result.stdout)
                self.assertIn("-Dorg.slf4j.simpleLogger.dateTimeFormat=yyyy-MM-dd-HH:mm:ss.SSSXXX", result.stdout)
                report = out.read_text(encoding="utf-8")
                self.assertIn("- Category: pre-merge", report)
                self.assertIn(
                    "- Outcome: SUCCESS" if status == 0 else "- Outcome: FAILURE (Maven's exit status 1)", report
                )
                self.assertIn("| Unit tests | 2.0 s | 100% |", report)
                self.assertTrue(pathlib.Path(directory, "report.log").exists())


if __name__ == "__main__":
    unittest.main()
