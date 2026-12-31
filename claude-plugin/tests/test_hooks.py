# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
"""Tests of the soliscode plugin's hooks: each hook is run as Claude Code runs it, a separate
python3 -I with the event on standard input, and its exit code and output are checked
(docs/design/reference/claude-plugin.md in soliscode-parent, "Tests").

Run from the repository root: python3 -I -B -m unittest discover -s claude-plugin/tests
"""

import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET
from collections.abc import Iterable
from typing import Any

HOOKS = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "hooks")
PLUGIN = os.path.dirname(HOOKS)
URL = "https://github.com/soliscode/soliscode-parent.git"
UPDATE = "claude plugin update soliscode@soliscode-main --scope project"
ROOT_POM = os.path.join(os.path.dirname(PLUGIN), "pom.xml")


def snapshot() -> str:
    """The parent's snapshot as the session hook names it, so that a new series changes no test here."""
    with open(os.path.join(HOOKS, "session-start.py"), encoding="utf-8") as f:
        found = re.findall(r'^SNAPSHOT = "(\d+\.\d+-SNAPSHOT)"$', f.read(), flags=re.MULTILINE)
    if len(found) != 1:
        raise AssertionError(f"session-start.py names {len(found)} snapshots, not one")
    return str(found[0])


SNAPSHOT = snapshot()


def run(hook: str, event: object, env: dict[str, str] | None = None) -> subprocess.CompletedProcess[str]:
    data = event if isinstance(event, str) else json.dumps(event)
    return subprocess.run(
        [sys.executable, "-I", os.path.join(HOOKS, hook)],
        input=data,
        text=True,
        capture_output=True,
        env={**os.environ, **(env or {})},
        check=False,
    )


def bash(command: str) -> dict[str, Any]:
    return {"tool_name": "Bash", "tool_input": {"command": command}}


class ApprovalFlags(unittest.TestCase):
    def decision(self, command: str) -> Any:
        r = run("approval-flags.py", bash(command))
        self.assertEqual(r.returncode, 0, r.stderr)
        if not r.stdout.strip():
            return None
        out = json.loads(r.stdout)["hookSpecificOutput"]
        self.assertEqual(out["hookEventName"], "PreToolUse")
        return out

    def assertAsks(self, command: str, words: str = "") -> None:
        out = self.decision(command)
        self.assertIsNotNone(out, f"should ask: {command}")
        self.assertEqual(out["permissionDecision"], "ask")
        self.assertIn(words, out["permissionDecisionReason"])

    def assertPasses(self, command: str) -> None:
        self.assertIsNone(self.decision(command), f"should not ask: {command}")

    def test_each_row_asks(self) -> None:
        for command, words in [
            ("mvn -B -Dinvoker.skip=true verify", "invoker.skip"),
            ("mvn -B -DskipTests verify", "skipTests"),
            ("mvn -B -Dmaven.test.skip.exec=true verify", "maven.test.skip.exec"),
            ("mvn -B -Djacoco.skip=true clean verify", "jacoco.skip"),
            ("mvn -B -Djacoco.check.skip=true verify", "jacoco.check.skip"),
            ("mvn -B -Djacoco.minimum.coverage=0 install", "jacoco.minimum.coverage"),
            ("mvn -Dcheckstyle.skip verify", "checkstyle.skip"),
            ("mvn -Dmaven.javadoc.skip=true package", "maven.javadoc.skip"),
            ("mvn -Denforcer.skip=true validate", "enforcer.skip"),
            ("mvn -Dmaven.test.skip=true install", "maven.test.skip"),
            ("mvn -Dmaven.test.failure.ignore=true verify", "maven.test.failure.ignore"),
            ("mvn -Djacoco.haltOnFailure=false verify", "jacoco.haltOnFailure"),
            ("mvn -DforkCount=0 test", "forkCount=0"),
            ("mvn -DargLine=-Xmx1g test", "argLine"),
            ("mvn -Denforcer.rules=x validate", "enforcer.rules"),
            ("mvn -Denforcer.skipRules=banDuplicateClasses validate", "enforcer.skipRules"),
            ("mvn -Drules=x validate", "-Drules"),
            ("mvn -Dcheckstyle.includes=**/A.java verify", "Checkstyle"),
            ("mvn -Dcheckstyle.excludes=x verify", "Checkstyle"),
            ("mvn -Dcheckstyle.suppressions.location=s.xml verify", "Checkstyle"),
            ("mvn -Dcheckstyle.suppression.expression=x verify", "Checkstyle"),
            ("mvn -Dcheckstyle.violation.ignore=X verify", "Checkstyle"),
            ("mvn -Dlicense.includedTypes=jar verify", "licence"),
            ("mvn -Dlicense.missingLicensesFileArtifact=a:b:1 verify", "licence"),
            ("mvn -DexcludePackageNames=a.b verify", "Javadoc"),
            ("mvn -Dmaven.javadoc.skippedModules=a verify", "Javadoc"),
            ("mvn -P '!error-prone' verify", "!error-prone"),
            ("mvn -P!checkstyle-main verify", "!checkstyle-main"),
            ("mvn -P -checkstyle-test verify", "-checkstyle-test"),
            ("mvn -Pfoo,!coverage verify", "!coverage"),
            ("mvn --activate-profiles=!license-main verify", "!license-main"),
            ("mvn -P'!license-test' verify", "!license-test"),
            ("mvn -P '!architecture' verify", "!architecture"),
            ("mvn -B -DskipITs verify", "skipITs"),
            ("mvn -B -P 'soliscode-merge,!soliscode-iterate' -DskipITs verify", "skipITs"),
            ("mvn -B -P soliscode-iterate -P '!soliscode-iterate' -DskipITs verify", "skipITs"),
            ("mvn -B -P '!soliscode-integration-test' verify", "!soliscode-integration-test"),
            ("mvn -Dmaven.compiler.compilerArgs=-XepAllErrorsAsWarnings compile", "XepAllErrorsAsWarnings"),
            ("mvn '-Dx=-XepDisableAllChecks' compile", "XepDisableAllChecks"),
            ("mvn -Dx=-Xep:NullAway:WARN compile", "NullAway:WARN"),
            ("mvn -Dx=-Xep:MissingOverride:OFF compile", "MissingOverride:OFF"),
            ("MAVEN_OPTS='-Dcheckstyle.skip=true' mvn verify", "MAVEN_OPTS"),
            ("export JAVA_TOOL_OPTIONS=-Dfoo=1 && scripts/verify.sh", "JAVA_TOOL_OPTIONS"),
            ("_JAVA_OPTIONS=-Dx=1 mvn verify", "_JAVA_OPTIONS"),
            ("JDK_JAVA_OPTIONS=-Dx=1 mvn verify", "JDK_JAVA_OPTIONS"),
            ("MAVEN_ARGS=-q mvn verify", "MAVEN_ARGS"),
        ]:
            with self.subTest(command=command):
                self.assertAsks(command, words)

    def test_other_spellings_ask(self) -> None:
        self.assertAsks("mvn -D skipTests verify", "skipTests")
        self.assertAsks("mvn --define skipTests=true verify", "skipTests")
        self.assertAsks("mvn --define=checkstyle.skip=true verify", "checkstyle.skip")
        self.assertAsks("./mvnw -Dcheckstyle.skip verify", "checkstyle.skip")
        self.assertAsks("cd child && mvn -B -DskipTests verify", "skipTests")
        self.assertAsks("mvn -B verify\nmvn -Dinvoker.skip verify", "invoker.skip")
        self.assertAsks("/usr/local/bin/mvn -DforkCount=0 verify", "forkCount=0")
        self.assertAsks("mvn -B clean verify \\\n  -DskipTests", "skipTests")
        self.assertAsks("mvn -B verify \\\n  -P '!coverage'", "!coverage")
        self.assertAsks("(cd child && mvn -B verify -Dcheckstyle.skip)", "checkstyle.skip")
        self.assertAsks("(cd soliscode-parent-it && mvn -B verify -DskipTests)", "skipTests")
        self.assertAsks("x=$(mvn -Dinvoker.skip verify)", "invoker.skip")
        self.assertAsks('bash -c "mvn -B verify -Dcheckstyle.skip"', "checkstyle.skip")
        self.assertAsks("/bin/sh -c 'mvn -DskipTests verify'", "skipTests")
        self.assertAsks('bash -c "cd child && mvn -B -DskipTests verify"', "skipTests")
        self.assertAsks('bash -c "cd child && mvn -B verify -Dcheckstyle.skip"', "checkstyle.skip")
        self.assertAsks("sh -c 'mvn -B verify -Dcheckstyle.skip; echo done'", "checkstyle.skip")
        self.assertAsks("zsh -lc 'mvn -Dcheckstyle.skip verify'", "checkstyle.skip")
        self.assertAsks("mvn -DforkCount='0' test", "forkCount=0")
        self.assertAsks('mvn -DforkCount="0.0C" test', "forkCount=0")
        self.assertAsks("mvn --define=forkCount=0 test", "forkCount=0")
        self.assertAsks("mvn -P '!?coverage' verify", "coverage")
        self.assertAsks("mvnd -Dcheckstyle.skip verify", "checkstyle.skip")

    def test_near_misses_pass(self) -> None:
        for command in [
            "mvn -B -DskipTests install",
            "mvn -B -DskipITs install",
            "mvn -B -P soliscode-iterate -DskipITs verify",
            "mvn -B -P soliscode-iterate verify",
            "mvn -B -P soliscode-merge verify",
            "mvn -B -Drevision=0.1.15 -DskipTests -Dmaven.test.skip.exec=true package site",
            "mvn -B -Djacoco.skip=true test",
            "mvn -B -DskipTestsFoo verify",
            "mvn -B -P error-prone verify",
            "mvn -B -P site -DskipTests install",
            "mvn -B -DforkCount=1 verify",
            "mvn -B -DforkCount=0.5C verify",
            "bash -c 'echo -DskipTests verify'",
            "(cd child && mvn -B verify)",
            "mvn -B -Dinvoker.test=passing verify",
            "mvn -B verify",
            "scripts/verify.sh",
            "echo -Dcheckstyle.skip",
            "git commit -m 'never pass -DskipTests to verify'",
            "grep -rn 'checkstyle.skip' docs",
            "",
        ]:
            with self.subTest(command=command):
                self.assertPasses(command)

    def test_bad_event_passes(self) -> None:
        r = run("approval-flags.py", "not json")
        self.assertEqual((r.returncode, r.stdout), (0, ""))

    def test_open_quote_is_matched_as_written(self) -> None:
        self.assertAsks("mvn -Dcheckstyle.skip verify 'unclosed", "checkstyle.skip")

    def test_baseline_goal_asks(self) -> None:
        for command in [
            "mvn -B soliscode-performance:baseline -Dsoliscode.performance.baseline=record",
            "mvn -B -pl bench soliscode-performance:baseline -Dsoliscode.performance.baseline=remove",
            "mvn com.soliscode:soliscode-performance-maven-plugin:baseline",
            "mvn com.soliscode:soliscode-performance-maven-plugin:0.1.11:baseline",
            "mvn soliscode-performance:baseline@x -Dsoliscode.performance.baseline=update",
            "mvn com.soliscode:soliscode-performance-maven-plugin:0.1.11:baseline@x",
            "cd lib && ./mvnw soliscode-performance:baseline",
            "bash -c 'mvn soliscode-performance:baseline'",
            "echo mvn soliscode-performance:baseline",  # a part with a word naming Maven runs it, for the hook
        ]:
            with self.subTest(command=command):
                self.assertAsks(command, "baseline goal")

    def test_deploy_asks(self) -> None:
        # Added in #45: an upload to the Maven Central Portal asks the user (the user's decision of 2026-12-19)
        for command in [
            "scripts/release/deploy.sh 1.1.0",
            "scripts/release/deploy.sh --dry-run 1.1.0",
            "cd x && ./scripts/release/deploy.sh 1.1.3",
            "bash scripts/release/deploy.sh 1.1.0",
            "bash -c 'scripts/release/deploy.sh 1.1.0'",
            "bash -x scripts/release/deploy.sh 1.1.0",
            "sh -e scripts/release/deploy.sh --dry-run 1.1.0",
            "bash -o pipefail scripts/release/deploy.sh 1.1.0",
            "time bash -x scripts/release/deploy.sh 1.1.0",
            "mvn -B -P soliscode-publish deploy",
            "mvn -B -Drevision=1.1.0 -P 'soliscode-publish,it-no-performance' clean deploy",
            "mvn -Psoliscode-publish deploy",
            "mvn --activate-profiles=?soliscode-publish deploy",
            "./mvnw -P foo,soliscode-publish deploy",
            "mvn org.sonatype.central:central-publishing-maven-plugin:publish",
            "mvn central-publishing:publish@x",
        ]:
            with self.subTest(command=command):
                self.assertAsks(command, "Maven Central Portal")

    # What may stand before a command (#46): each once hid deploy.sh, or could have.
    PREFIXES = (
        "X=1 ",
        "X=$(security find-generic-password -s x -w) ",
        'X="$(security find-generic-password -s x -w)" ',
        'X="a b" ',
        "X='a b' ",
        'X="a; b (c) | d" ',
        "X='a; b (c) && d' ",
        "X='$(a b)' ",
        'X="pre $(a "b c" | d) post" ',
        "X=$(a 'b)' c) ",
        'X="$(a "$(b c)")" ',
        'X="`a b`" ',
        "X=`a b` ",
        'X="${Y:-"a b"}" ',
        "X=$'it\\'s; a' ",
        'X="a\nb" ',
        'X="a \\" b" ',
        'X+="$(a b)" ',
        'X="$(a b)" Y="$(c d)" ',
        'X="$(a b)" \\\n  ',
        'env X="$(a b)" ',
        'env "X=$(a b)" ',
        "env X=$(a b) ",
        "env X='a; b' ",
        'env -u Y X="$(a b)" ',
        'Y="$(c d)" env X="$(a b)" ',
        '/usr/bin/env X="$(a b)" ',
        'cd x && X="$(a b)" ',
        '# don\'t\nX="$(a b)" ',
        "cat <<'E'\ndon't\nE\nX=\"$(a b)\" ",
        'sleep 1 & X="$(a b)" ',
        # Values that zsh takes and macOS's bash 3.2 does not
        'X="${Y:-it\'s} $(a b)" ',
        "X=\"$(cat <<'E'\nit's\nE\n)\" ",
        'X="$(cat <<-E | tr a b\n\tit\'s )\n\tE\n)" ',
        'X="$(case $Y in a) echo "b c";; esac)" ',
        'X="$(if c; then case $Y in\n(a) b "c d";;\ne) f;;\nesac; fi)" ',
        'X="$((1 << 2)) $(a b)" ',
        'X=$((1<<2))\nY="$(a b)" ',
        "X=a\\\nb ",
        # Other lead-ins
        'env -P /usr/bin X="$(a b)" ',
        'env -iu Z X="$(a b)" ',
        'caffeinate -i env X="$(a b)" ',
        'if X="$(a b)" ',
        'X[0]="$(a b)" ',
        'env a.b="$(a b)" ',
        'X="$(a b)" <<< "a b" ',
        "<> /dev/null ",
        'X="$(a b)"< /dev/null ',
        'X="$(a b)">/dev/null ',
        'X="$(a b)"2> /dev/null ',
        'X="$(a b)" 2>&1 ',
        'X="$(a b)"&>/dev/null ',
        'X="$(a b)"<<<"a b" ',
        'X="$(a b)"< <(c "d e") ',
        '</dev/null X="$(a b)">|"/tmp/a b" ',
        "exec -a foo ",
        'timeout "$(echo 5)" ',
        "timeout -k 1 5 ",
        "timeout 300>/tmp/log ",
        'timeout "5">/dev/null ',
        'echo \\>& X="$(a b)" ',
        "echo \\>|",
        'noglob X="$(a b)" ',
        'function f { X="$(a b)" ',
        'for v in 1; do X="$(a b)" ',
    )

    def test_any_assignment_prefix_asks(self) -> None:
        """Whatever assignments come first, quoted or not, and through env (#46)."""
        for prefix in self.PREFIXES:
            for command, reason in [
                ("scripts/release/deploy.sh 1.1.0", "Maven Central Portal"),
                ("scripts/release/deploy.sh --dry-run 1.1.0", "Maven Central Portal"),
                ("bash -x scripts/release/deploy.sh 1.1.0", "Maven Central Portal"),
                ("mvn -B -P soliscode-publish deploy", "Maven Central Portal"),
                ("mvn -B -P 'soliscode-publish, x' clean deploy", "Maven Central Portal"),
            ]:
                with self.subTest(command=prefix + command):
                    self.assertAsks(prefix + command, reason)

    def test_other_guarded_commands_ask_after_a_quoted_substitution(self) -> None:
        for prefix in ['X="$(a b)" ', 'X="$(a | b; c)" ', 'env X="$(a b)" ']:
            for command, reason in [
                ("mvn -B -DskipTests verify", "skipTests"),
                ("mvn -B -Dcheckstyle.skip verify", "checkstyle.skip"),
                ("mvn -B -Dspotbugs.skip verify", "bug pattern gate"),
                ("mvn -B -DforkCount=0 verify", "forkCount=0"),
                ("mvn -B -P '!coverage' verify", "!coverage"),
                ("mvn -Dx=-XepDisableAllChecks compile", "XepDisableAllChecks"),
                ('mvn -B -P soliscode-publish -Dx="$(a b)" deploy', "Maven Central Portal"),
                ("mvn -B -P soliscode-publish -Dx=$(a b) deploy", "Maven Central Portal"),
                ('mvn -B -DskipTests -Dx="$(a b)" verify', "skipTests"),
                ("mvn central-publishing:publish", "Maven Central Portal"),
                ("mvn soliscode-performance:baseline", "baseline goal"),
                ("mvn mutastic:ignore -Dmutastic.mutant=m1", "leaves a mutant out"),
                ("mutastic ignore m1 --reason x", "leaves a mutant out"),
                ("scripts/verify.sh -Djapicmp.skip=true", "API compatibility gate"),
                ("MAVEN_OPTS=-Dfoo=1 mvn verify", "MAVEN_OPTS"),
                ("MAVEN_ARGS=-q mvn verify", "MAVEN_ARGS"),
                ("rm src/performance/baselines/a.json", "src/performance/baselines/"),
                ("git checkout main -- mutastic.yaml", "mutastic.yaml"),
                ("echo x >> .gitleaksignore", "accept a known vulnerability"),
                ("cp /tmp/x osv-scanner.toml", "accept a known vulnerability"),
                ("bash -c 'X=\"$(a b)\" scripts/release/deploy.sh 1.1.0'", "Maven Central Portal"),
            ]:
                with self.subTest(command=prefix + command):
                    self.assertAsks(prefix + command, reason)
        for command in [
            ". scripts/release/deploy.sh 1.1.0",
            "dash scripts/release/deploy.sh 1.1.0",
            "bash < scripts/release/deploy.sh",
            'X="$(a b)" bash < scripts/release/deploy.sh',
            'X="$(a b)" sh -s 1.1.0 <scripts/release/deploy.sh',
            'cd scripts/release && X="$(a b)" bash <deploy.sh',
            'X="$(a b)" . /dev/stdin < scripts/release/deploy.sh',
            "source scripts/release/deploy.sh 1.1.0",
            "caffeinate -i scripts/release/deploy.sh 1.1.0",
            "bash -o pipefail -c 'scripts/release/deploy.sh 1.1.0'",
            "bash --norc -euo pipefail -c 'X=\"$(a b)\" scripts/release/deploy.sh 1.1.0'",
            "bash <<'E'\nX=\"$(a\nb)\" scripts/release/deploy.sh 1.1.0\nE",
            "bash <<'E'\nX=\"$(a b)\" scripts/release/deploy.sh 1.1.0\nE",
        ]:
            with self.subTest(command=command):
                self.assertAsks(command, "Maven Central Portal")
        self.assertAsks('MAVEN_OPTS="$(a b) -Dfoo=1" mvn verify', "MAVEN_OPTS")
        self.assertAsks("mvn -B -DskipTests verify>/tmp/log", "skipTests")
        self.assertAsks("mvn soliscode-performance:baseline>/tmp/log", "baseline goal")
        self.assertAsks('cat < "$(scripts/release/deploy.sh 1.1.0)"', "Maven Central Portal")
        self.assertAsks('X="$(scripts/release/deploy.sh 1.1.0)" true', "Maven Central Portal")

    def test_a_quoted_substitution_before_another_command_passes(self) -> None:
        for command in [
            'cat "$(a b)" scripts/release/deploy.sh',
            'X="$(a b)" cat scripts/release/deploy.sh',
            'X="scripts/release/deploy.sh" ls',
            'X="$(a b)"< scripts/release/deploy.sh cat',
            'X="$(a b)" cat < scripts/release/deploy.sh',
            'env X="$(a b)" less scripts/release/deploy.sh',
            'X="$(a b)" mvn -B -P soliscode-publish verify',
            'X="$(a b)" mvn -B -DskipTests install',
            'X="$(a b)" cat src/performance/baselines/a.json',
            'git commit -m "x -> y; see src/performance/baselines/a.json"',
            'X="$(" scripts/x.sh',
            "bash -o pipefail scripts/x.sh -c scripts/release/deploy.sh.md",
            "cat <<'E' > notes.md\nit's a line\nE\ncat scripts/release/deploy.sh",
            "git commit -m \"$(cat <<'E'\nDon't run X; the hook asks before deploy.sh\nE\n)\"",
            "X='" + "$(" * 5000,
            "$(" * 5000,
        ]:
            with self.subTest(command=command[:80]):
                self.assertPasses(command)

    def test_publish_profile_without_deploy_passes(self) -> None:
        for command in [
            "mvn -B -P soliscode-publish verify",
            "mvn -B -P soliscode-publish install",
            "mvn -B deploy",  # no profile: the parent has no repository to deploy to
            "mvn -B -P '!soliscode-publish' deploy",
            "cat scripts/release/deploy.sh",
            "scripts/tests/test-deploy.sh",
        ]:
            with self.subTest(command=command):
                self.assertPasses(command)

    def test_performance_profile_asks(self) -> None:
        self.assertAsks("mvn -P '!performance' soliscode-performance:run", "!performance")
        self.assertAsks("mvn -P -performance verify", "-performance")
        self.assertAsks("mvn -Pfoo,!performance verify", "!performance")

    def test_mutation_gate_asks(self) -> None:
        for command, words in [
            ("mvn -B -Dmutastic.skip=true verify", "mutastic.skip"),
            ("mvn -B -P soliscode-iterate mutastic:run -Dmutastic.skip", "mutastic.skip"),
            ("mvn -B -Dmutastic.threshold=0 verify", "mutastic.threshold"),
            ("mvn -B -Dmutastic.since=HEAD verify", "mutastic.since"),
            ("mvn -B -P '!soliscode-iterate' -Dmutastic.threshold=0 verify", "mutastic.threshold"),
            ("mvn -B -Dmutation.minimum.score=0 verify", "mutation.minimum.score"),
            ("mvn -B -P soliscode-merge -Dsoliscode.mutation.base=HEAD verify", "soliscode.mutation.base"),
            ("mvn -B -Dmutastic.testsFrom=x verify", "mutation gate"),
            ("mvn -B -Dmutastic.jdk=/tmp/j verify", "mutation gate"),
            ("mvn -B -Dmutastic.failOnNew=true verify", "mutation gate"),
            ("mvn -B -Dmutastic.suite=x verify", "mutation gate"),
            ("mvn -B -Dmutastic.operators=x verify", "mutation gate"),
            ("mvn -B -Dmutastic.excludeTests=x verify", "mutation gate"),
            ("mvn -B -P '!mutation' verify", "!mutation"),
            (
                "mvn -B -P soliscode-iterate mutastic:ignore -Dmutastic.mutant=m1 -Dmutastic.reason=x",
                "leaves a mutant out",
            ),
            ("mvn io.mutastic:mutastic-maven-plugin:1.5.3:ignore -Dmutastic.mutant=m1", "leaves a mutant out"),
            ("mvn mutastic:ignore -Dmutastic.accept -Dmutastic.mutant=m1", "leaves a mutant out"),
            ("mvn mutastic:ignore -Dmutastic.propose=false -Dmutastic.mutant=m1", "leaves a mutant out"),
            ("mutastic ignore m1 --reason x", "leaves a mutant out"),
            ("mutastic ignore --accept m1", "leaves a mutant out"),
            ("echo 'exclude-tests:' >> mutastic.yaml", "mutastic.yaml"),
            ("cat > core/mutastic.yaml <<'X'\nX", "mutastic.yaml"),
            ("sed -i '' 's/a/b/' .mutastic/ignores.yaml", "ignores.yaml"),
            ("git checkout main -- .mutastic/ignores.yaml", "ignores.yaml"),
            ("rm -r .mutastic", "ignores.yaml"),
            ("dd if=/tmp/x of=mutastic.yaml", "mutastic.yaml"),
            ("dd if=/tmp/x of=.mutastic/ignores.yaml", "ignores.yaml"),
            ("sed -i '' s/a/b/ .mutastic/*.yaml", "ignores.yaml"),
            ("rm .mutastic/ignores.*", "ignores.yaml"),
            ("rm mutastic.*", "mutastic.yaml"),
        ]:
            with self.subTest(command=command):
                self.assertAsks(command, words)

    def test_bug_patterns_and_dependencies_ask(self) -> None:
        for command, words in [
            ("mvn -B -Dspotbugs.skip=true verify", "bug pattern gate"),
            ("mvn -B -Dspotbugs.onlyAnalyze=com.x.Y verify", "bug pattern gate"),
            ("MAVEN_OPTS=-Dspotbugs.skip=true mvn -B verify", ""),
            ("mvn -B -P '!spotbugs' verify", "!spotbugs"),
            ("mvn -B -P soliscode-merge,-spotbugs verify", "-spotbugs"),
            ("mvn -B -Dmdep.analyze.skip=true verify", "dependency analysis"),
            ("mvn -B -Dmdep.analyze.excludedClasses=x verify", "dependency analysis"),
            ("mvn -B -DfailOnWarning=false verify", "dependency analysis"),
            ("mvn -B -DignoreNonCompile verify", "dependency analysis"),
            ("mvn -B -DignoreUnusedRuntime=true verify", "dependency analysis"),
            ("scripts/verify.sh -Dspotbugs.skip=true", "bug pattern gate"),
        ]:
            with self.subTest(command=command):
                self.assertAsks(command, words)

    def test_bug_patterns_and_dependencies_pass(self) -> None:
        for command in [
            "mvn -B test-compile dependency:analyze-only@soliscode-dependency-analysis",
            "mvn -B -P spotbugs verify",
            "mvn dependency:tree -Dincludes=com.github.spotbugs",
            "mvn -B -Dspotbugs=x -DmdepX=1 verify",
            "grep -rn 'spotbugs.skip' docs",
        ]:
            with self.subTest(command=command):
                self.assertPasses(command)

    def test_api_compatibility_and_releases_ask(self) -> None:
        for command, words in [
            ("mvn -B -Djapicmp.skip=true verify", "API compatibility gate"),
            ("mvn -B -D japicmp.breakBuildOnModifications=false verify", "API compatibility gate"),
            ("mvn -B -Dsoliscode.api.unreleased=true verify", "API compatibility gate"),
            ("mvn -B -Dsoliscode.api.baseline=none verify", "API compatibility gate"),
            ("mvn -B -P '!api-compatibility' verify", "!api-compatibility"),
            ("mvn -B -P soliscode-merge,-api-compatibility verify", "-api-compatibility"),
            ("mvn -B -Dcompare.fail=false package artifact:compare", "second build differs"),
            ("mvn -B -Dcyclonedx.skip=true package", "SBOM"),
            ("scripts/verify.sh -Djapicmp.skip=true", "API compatibility gate"),
        ]:
            with self.subTest(command=command):
                self.assertAsks(command, words)

    def test_api_compatibility_and_releases_pass(self) -> None:
        for command in [
            "mvn -B package artifact:compare",
            "mvn -B -P api-compatibility verify",
            "mvn -B -Djapicmp=x -Dcompare.failing=1 -Dproject.build.outputTimestamp=2026-12-29T00:00:00Z verify",
            "grep -rn 'japicmp.skip' docs",
        ]:
            with self.subTest(command=command):
                self.assertPasses(command)

    def test_mutation_while_coding_passes(self) -> None:
        for command in [
            "mvn -B -P soliscode-iterate mutastic:run -Dmutastic.since=main -Dmutastic.threshold=70",
            "mvn -B -P soliscode-iterate mutastic:verify -Dmutastic.mutant=m1 -pl core",
            "mvn -B -P soliscode-iterate mutastic:run -Dmutastic.at=Greeter.java:21",
            "mvn -B -P soliscode-iterate mutastic:ignore -Dmutastic.propose -Dmutastic.mutant=m1 -Dmutastic.reason=x",
            "mvn -B -P soliscode-merge verify",
            "mvn -B -P mutation verify",
            "mutastic ignore m1 --propose --reason x",
            "cat mutastic.yaml",
            "rm -rf target/mutastic",
            "git add .mutastic/ignores.yaml core/mutastic.yaml",
            "git diff -- .mutastic/ignores.yaml",
            "grep -rn 'mutastic:ignore' docs",
        ]:
            with self.subTest(command=command):
                self.assertPasses(command)

    def test_edit_of_a_mutation_exclusion_asks(self) -> None:
        for path in ["/repo/mutastic.yaml", "core/mutastic.yaml", "/repo/.mutastic/ignores.yaml"]:
            with self.subTest(path=path):
                out = self.edit("Write", path)
                self.assertIsNotNone(out)
                self.assertIn("mutastic.yaml", out["permissionDecisionReason"])
        for path in ["/repo/docs/mutastic.md", "/repo/.proptastic/.gitignore", "/repo/target/mutastic/mutation.json"]:
            with self.subTest(path=path):
                self.assertIsNone(self.edit("Edit", path))

    def test_flags_the_script_checks_task_names_ask(self) -> None:
        """#52 names each gate's skip flag; #48, #50 and #51 added them, and the script checks have none."""
        for command, reason in [
            ("mvn -B -Dmutastic.skip verify", "mutastic.skip"),
            ("mvn -B -Dspotbugs.skip verify", "bug pattern gate"),
            ("mvn -B -Djapicmp.skip verify", "API compatibility gate"),
            ("mvn -B -Djapicmp.skip=true verify", "API compatibility gate"),
        ]:
            with self.subTest(command=command):
                self.assertAsks(command, reason)

    def test_accepting_a_vulnerability_or_a_secret_asks(self) -> None:
        for command in [
            "echo '[[IgnoredVulns]]' >> osv-scanner.toml",
            "cat > .gitleaksignore <<'X'\nX",
            "sed -i '' 's/a/b/' .gitleaks.toml",
            "git checkout main -- osv-scanner.toml",
            "git -C child rm .gitleaksignore",
            "cp /tmp/x child/.gitleaks.toml",
            "rm .gitleaks*",
            "rm .gitleaks.*",
            "dd if=/tmp/x of=osv-scanner.toml",
            "ls .gitleaksignore | xargs rm",
            "bash -c 'echo x > .gitleaksignore'",
        ]:
            with self.subTest(command=command):
                self.assertAsks(command, "accept a known vulnerability or a secret")
        for path in ["/repo/osv-scanner.toml", ".gitleaks.toml", "/repo/child/.gitleaksignore"]:
            with self.subTest(path=path):
                out = self.edit("Edit", path)
                self.assertIsNotNone(out)
                self.assertIn("accept a known vulnerability", out["permissionDecisionReason"])

    def test_reading_what_is_accepted_passes(self) -> None:
        for command in [
            "cat osv-scanner.toml .gitleaks.toml",
            "git add osv-scanner.toml .gitleaks.toml .gitleaksignore",
            "git diff -- .gitleaksignore",
            "gitleaks git --config .gitleaks.toml . 2>/dev/null",
            "scripts/checks.sh secrets-history",
            "scripts/checks.sh lint",
        ]:
            with self.subTest(command=command):
                self.assertPasses(command)
        for path in ["/repo/scripts/checks/ruff.toml", "/repo/cspell-words.txt", "/repo/docs/osv-scanner.toml.md"]:
            with self.subTest(path=path):
                self.assertIsNone(self.edit("Edit", path))

    def test_other_performance_goals_pass(self) -> None:
        for command in [
            "mvn -B soliscode-performance:run",
            "mvn -B -pl bench -am soliscode-performance:compare -Dsoliscode.performance.configurations=a,b",
            "mvn -B soliscode-performance:host-key",
            "mvn -B soliscode-performance:release-check",
            "mvn -B soliscode-performance:baselines",
            "mvn -B -P performance verify",
            "echo soliscode-performance:baseline",
            "grep -rn 'soliscode-performance:baseline' docs",
        ]:
            with self.subTest(command=command):
                self.assertPasses(command)

    def test_shell_writes_to_a_baseline_ask(self) -> None:
        for command in [
            "git rm bench/src/performance/baselines/host.json",
            "git -C bench checkout -- src/performance/baselines/host.json",
            "git restore src/performance/baselines",
            "rm -f src/performance/baselines/host.json",
            "mv src/performance/baselines/a.json /tmp/a.json",
            "cp /tmp/a.json bench/src/performance/baselines/a.json",
            "sed -i '' 's/100/131/' src/performance/baselines/a.json",
            "sed -Ei 's/1/2/' src/performance/baselines/a.json",
            "sed --in-place 's/1/2/' src/performance/baselines/a.json",
            "perl -pi -e 's/1/2/' src/performance/baselines/a.json",
            "echo {} > src/performance/baselines/a.json",
            "echo {} >>src/performance/baselines/a.json",
            "jq . x.json > src/Performance/Baselines/a.json",
            "find src/performance/baselines -name '*.json' -delete",
            "find src/performance/baselines -name '*.json' | xargs rm",
            "ls src/performance/baselines/*.json | sh -c 'xargs rm'",
            "xargs -a list rm src/performance/baselines/a.json",
            "X=1 rm src/performance/baselines/a.json",
            "/bin/rm src/performance/baselines/a.json",
            "cp src/performance/baselines/a.json /tmp/a.json",  # any word naming the directory, a source too
            "sudo rm src/performance/baselines/a.json",
            "env -i PATH=/bin rm src/performance/baselines/a.json",
            "timeout 10 rm src/performance/baselines/a.json",
            "nice -n 10 rm src/performance/baselines/a.json",
            "rm $(ls src/performance/baselines/*.json)",
            "rm -f $(find src/performance/baselines -name '*.json')",
            'cp x.json "$(git rev-parse --show-toplevel)/src/performance/baselines/a.json"',
            "echo x>src/performance/baselines/a.json",
            "jq . a.json>src/performance/baselines/a.json",
            "echo x &> src/performance/baselines/a.json",
            "echo x >| src/performance/baselines/a.json",
            "sudo -u root rm src/performance/baselines/a.json",
            "env -u FOO rm src/performance/baselines/a.json",
            "timeout -s KILL 10 rm src/performance/baselines/a.json",
            "find . -path '*src/performance/baselines*' -delete",
            "sudo --user root rm src/performance/baselines/a.json",
            "env --unset FOO rm src/performance/baselines/a.json",
            "timeout --signal KILL 10 rm src/performance/baselines/a.json",
            "{ rm src/performance/baselines/a.json; }",
            "! rm src/performance/baselines/a.json",
            "2>/tmp/log rm src/performance/baselines/a.json",
            "> /tmp/log git restore src/performance/baselines/a.json",
            "</dev/null rm src/performance/baselines/a.json",
        ]:
            with self.subTest(command=command):
                self.assertAsks(command, "src/performance/baselines/")

    def test_shell_reads_of_a_baseline_pass(self) -> None:
        for command in [
            "cat src/performance/baselines/a.json",
            "git diff -- src/performance/baselines/",
            "git -C bench log --oneline -- src/performance/baselines",
            "git add bench/src/performance/baselines/a.json",
            "find src/performance/baselines -name '*.json'",
            "ls src/performance/baselines 2>/dev/null",
            "grep -rn score src/performance/baselines 2>&1 | head",
            "jq . src/performance/baselines/a.json > /tmp/a.json",
            "sed -n 1,5p src/performance/baselines/a.json",
            "perl -MList::Util=sum -ne 'print' src/performance/baselines/a.json",
            "perl -Ilib -ne 'print' src/performance/baselines/a.json",
            "rm -f src/performance/thresholds.json",
            (
                "git commit -m \"$(cat <<'EOF'\nT-0030: ask before an edit of src/performance/baselines/ (D-8).\n\n"
                'Co-Authored-By: x\nEOF\n)"'
            ),
        ]:
            with self.subTest(command=command):
                self.assertPasses(command)

    def edit(self, tool: str, path: str, key: str = "file_path") -> Any:
        r = run("approval-flags.py", {"tool_name": tool, "tool_input": {key: path}})
        self.assertEqual(r.returncode, 0, r.stderr)
        return json.loads(r.stdout)["hookSpecificOutput"] if r.stdout.strip() else None

    def test_edit_of_a_baseline_asks(self) -> None:
        for tool, path, key in [
            ("Edit", "/repo/bench/src/performance/baselines/host.json", "file_path"),
            ("Write", "src/performance/baselines/host.json", "file_path"),
            ("MultiEdit", "/repo/src/performance/baselines/new.json", "file_path"),
            ("NotebookEdit", "/repo/src/performance/baselines/n.ipynb", "notebook_path"),
            ("Edit", "/repo/Src/Performance/Baselines/host.json", "file_path"),
        ]:
            with self.subTest(tool=tool, path=path):
                out = self.edit(tool, path, key)
                self.assertIsNotNone(out)
                self.assertEqual(out["permissionDecision"], "ask")
                self.assertIn("src/performance/baselines/", out["permissionDecisionReason"])

    def test_edit_beside_a_baseline_passes(self) -> None:
        for path in [
            "/repo/src/performance/thresholds.json",
            "/repo/src/test/java/com/example/baselines/Bench.java",
            "/repo/src/performance/baselines.md",
            "/repo/pom.xml",
        ]:
            with self.subTest(path=path):
                self.assertIsNone(self.edit("Edit", path))

    def test_bad_edit_event_passes(self) -> None:
        for event in [
            {"tool_name": "Edit"},
            {"tool_name": "Edit", "tool_input": "x"},
            [1],
            {"tool_name": ["Edit"], "tool_input": {}},
        ]:
            with self.subTest(event=event):
                r = run("approval-flags.py", event)
                self.assertEqual((r.returncode, r.stdout), (0, ""))


class GuardMavenSettings(unittest.TestCase):
    def code(self, command: str) -> int:
        return run("guard-maven-settings.py", bash(command)).returncode

    def test_refuses(self) -> None:
        for command in [
            "cat ~/.m2/settings.xml",
            "grep -r token ~/.m2",
            "cd ~/.m2",
            "rm -rf ~/.m2",
            "ls $HOME/.m2/",
            "mvn help:effective-settings",
            "cat settings.xml ~/.m2",
            "ls ~/.m2/repository/../settings.xml",
            "find ~/.m2 -name '*.xml'",
        ]:
            with self.subTest(command=command):
                self.assertEqual(self.code(command), 2)

    def test_allows(self) -> None:
        for command in [
            "ls ~/.m2/repository/com/soliscode",
            "mvn -Dmaven.repo.local=~/.m2/repository verify",
            "mvn -B verify",
            "cat pom.xml",
        ]:
            with self.subTest(command=command):
                self.assertEqual(self.code(command), 0)

    def test_bad_event_passes(self) -> None:
        self.assertEqual(run("guard-maven-settings.py", "").returncode, 0)


class ProtectGenerated(unittest.TestCase):
    def code(self, path: str) -> int:
        return run("protect-generated.py", {"tool_name": "Edit", "tool_input": {"file_path": path}}).returncode

    def test_refuses(self) -> None:
        for path in [
            "/r/target/classes/A.java",
            "/r/m/target/x",
            "/r/target/generated-sources/A.java",
            "/r/src/generated-test-sources/B.java",
            "/r/.flattened-pom.xml",
        ]:
            with self.subTest(path=path):
                self.assertEqual(self.code(path), 2)

    def test_allows(self) -> None:
        for path in ["/r/pom.xml", "/r/src/main/java/target.java", "/r/targets/x", "/r/flattened-pom.xml"]:
            with self.subTest(path=path):
                self.assertEqual(self.code(path), 0)

    def test_bad_event_passes(self) -> None:
        self.assertEqual(run("protect-generated.py", "{").returncode, 0)


PARENT_POM = """<?xml version="1.0"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>com.soliscode</groupId>
    <artifactId>soliscode-parent</artifactId>
    <version>{version}</version>
    <relativePath/>
  </parent>
  <artifactId>a-child</artifactId>
</project>
"""
OWN_POM = """<project xmlns="http://maven.apache.org/POM/4.0.0">
  <groupId>com.soliscode</groupId>
  <artifactId>soliscode-parent</artifactId>
  <version>${revision}</version>
</project>
"""


REPO = os.path.dirname(PLUGIN)
PLUGIN_DIR_HOOK = os.path.join(REPO, ".claude", "hooks", "plugin-dir.py")


@unittest.skipUnless(os.path.isfile(PLUGIN_DIR_HOOK), "soliscode-parent's own hook, only in its working copy")
class PluginDir(unittest.TestCase):
    def test_names_both_loads_and_the_release_to_disable(self) -> None:
        for event in ('{"hook_event_name": "SessionStart", "source": "startup"}', "not json", ""):
            with self.subTest(event=event):
                r = subprocess.run(
                    [sys.executable, "-I", PLUGIN_DIR_HOOK], input=event, text=True, check=False, capture_output=True
                )
                self.assertEqual(r.returncode, 0, r.stderr)
                for words in (
                    "claude --plugin-dir claude-plugin",
                    "--scope local",
                    "claude plugin install soliscode@soliscode-main --scope local",
                    "without a worktree",
                    "claude plugin disable soliscode@soliscode-X.Y.Z --scope local",
                ):
                    self.assertIn(words, r.stdout)


class SessionStart(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.root = self.tmp.name

    def tearDown(self) -> None:
        self.tmp.cleanup()

    def plugin(self, version: str | None = None, where: str | None = None) -> str:
        """A copy of the plugin's manifest and rules, at <where>, with the version given."""
        where = where or os.path.join(self.root, "plugin")
        os.makedirs(os.path.join(where, ".claude-plugin"), exist_ok=True)
        manifest = {"name": "soliscode"}
        if version:
            manifest["version"] = version
        with open(os.path.join(where, ".claude-plugin", "plugin.json"), "w") as f:
            json.dump(manifest, f)
        with open(os.path.join(PLUGIN, "rules.md")) as src, open(os.path.join(where, "rules.md"), "w") as dst:
            dst.write(src.read())
        return where

    def child(
        self,
        parent: str | None,
        name: str | None = None,
        ref: str | None = None,
        enabled: str | None = None,
        agents: str | None = None,
        project_file: bool = True,
    ) -> str:
        project = os.path.join(self.root, "child")
        os.makedirs(os.path.join(project, ".claude"), exist_ok=True)
        if parent is not None:
            with open(os.path.join(project, "pom.xml"), "w") as f:
                f.write(PARENT_POM.format(version=parent))
        snapshot = parent is not None and parent.endswith("-SNAPSHOT")
        name = name or ("soliscode-main" if snapshot else f"soliscode-{parent}")
        ref = ref or ("main" if snapshot else f"v{parent}")
        settings = {
            "extraKnownMarketplaces": {name: {"source": {"source": "git", "url": URL, "ref": ref}}},
            "enabledPlugins": {enabled or f"soliscode@{name}": True},
        }
        with open(os.path.join(project, ".claude", "settings.json"), "w") as f:
            json.dump(settings, f)
        if agents:
            with open(os.path.join(project, "AGENTS.md"), "w") as f:
                f.write(agents)
        if project_file:
            with open(os.path.join(project, ".claude", "soliscode-project.md"), "w") as f:
                f.write("---\ngithub-repo: soliscode/a-child\n---\n# a-child\n")
        return project

    def start(self, project: str, plugin: str) -> Any:
        r = run(
            "session-start.py",
            {"hook_event_name": "SessionStart", "source": "startup"},
            env={"CLAUDE_PROJECT_DIR": project, "CLAUDE_PLUGIN_ROOT": plugin},
        )
        self.assertEqual(r.returncode, 0, r.stderr)
        return json.loads(r.stdout)

    def assertMatches(self, out: dict[str, Any]) -> str:
        context: str = out["hookSpecificOutput"]["additionalContext"]
        self.assertFalse(context.startswith("STOP"), context[:400])
        self.assertNotIn("systemMessage", out)
        self.assertIn("The shared rules of the SolisCode projects", context)
        return context

    def assertMismatch(self, out: dict[str, Any], *words: str) -> None:
        context = out["hookSpecificOutput"]["additionalContext"]
        self.assertTrue(context.startswith("STOP"), context[:200])
        self.assertIn("The shared rules of the SolisCode projects", context)
        for w in words:
            self.assertIn(w, out["systemMessage"])

    def test_child_on_the_plugins_release(self) -> None:
        context = self.assertMatches(self.start(self.child("0.1.8"), self.plugin("0.1.8")))
        self.assertIn("github-repo soliscode/a-child", context)
        self.assertIn(".claude/soliscode-project.md", context)

    def test_context_stays_whole(self) -> None:
        """Claude Code keeps only a preview of a hook's context past about 10,000 characters."""
        out = self.start(self.child("0.1.8"), self.plugin("0.1.9"))
        self.assertLess(len(out["hookSpecificOutput"]["additionalContext"]), 9000)

    def test_child_on_another_release(self) -> None:
        self.assertMismatch(
            self.start(self.child("0.1.8"), self.plugin("0.1.9")),
            "soliscode-parent:0.1.8",
            "loaded in this session is 0.1.9",
            "claude plugin install soliscode@soliscode-0.1.8 --scope project",
        )

    def test_snapshot_child_with_a_released_plugin(self) -> None:
        self.assertMismatch(self.start(self.child(SNAPSHOT), self.plugin("0.1.8")), SNAPSHOT, "soliscode-main", "#main")

    def test_snapshot_child_with_the_plugin_from_main(self) -> None:
        self.assertMatches(self.start(self.child(SNAPSHOT), self.plugin()))

    def test_released_child_with_the_plugin_from_main(self) -> None:
        self.assertMismatch(self.start(self.child("0.1.8"), self.plugin()), SNAPSHOT)

    @unittest.skipUnless(os.path.isfile(ROOT_POM), "only in soliscode-parent's working copy")
    def test_the_snapshot_is_the_root_poms(self) -> None:
        """The series is written in the root POM (maven-central.md, section 5); the hook cannot read it in a child."""
        ns = "{http://maven.apache.org/POM/4.0.0}"
        found = ET.parse(ROOT_POM).getroot().findall(f"{ns}properties/{ns}revision")
        self.assertEqual([(r.text or "").strip() for r in found], [SNAPSHOT])

    def test_child_on_releases_of_two_series(self) -> None:
        for parent, other in (("1.2.0", "1.1.0"), ("1.1.0", "1.2.0")):
            with self.subTest(parent=parent):
                self.assertMatches(self.start(self.child(parent), self.plugin(parent)))
                self.assertMismatch(
                    self.start(self.child(parent), self.plugin(other)),
                    f"loaded in this session is {other}",
                    f"soliscode@soliscode-{parent} --scope project",
                )
                self.assertMismatch(self.start(self.child(parent), self.plugin()), f"in this session is {SNAPSHOT}")

    def test_child_on_an_older_snapshot(self) -> None:
        for version in (None, "1.1.0"):
            with self.subTest(plugin=version):
                out = self.start(self.child("0.9-SNAPSHOT"), self.plugin(version))
                self.assertMismatch(out, "nothing updates any more", f"set the <parent> version to {SNAPSHOT}", "#main")
                self.assertNoSnapshotPin(out)

    def test_child_on_a_newer_snapshot(self) -> None:
        for version in (None, "1.1.0"):  # a copy of main from before the series moved, and a release
            with self.subTest(plugin=version):
                out = self.start(self.child("99.10-SNAPSHOT"), self.plugin(version))
                self.assertMismatch(
                    out, "newer than the plugin", "claude plugin marketplace update soliscode-main", UPDATE
                )
                self.assertNotIn("set the <parent> version", out["systemMessage"])
                self.assertNoSnapshotPin(out)

    def test_child_on_an_older_snapshot_with_a_working_copy_plugin(self) -> None:
        """The parent changes whether or not --plugin-dir was used: a restart alone would leave the old snapshot."""
        out = self.start(self.child("0.9-SNAPSHOT"), os.path.join(self.own(), "claude-plugin"))
        self.assertMismatch(out, f"To fix it: set the <parent> version to {SNAPSHOT}; if Claude Code was started with")

    def assertNoSnapshotPin(self, out: dict[str, Any]) -> None:
        """No marketplace or tag is named after a snapshot: neither exists."""
        self.assertNotRegex(out["systemMessage"], r"(soliscode-|[#\s]v)\d+\.\d+-SNAPSHOT")

    def test_settings_name_another_release(self) -> None:
        project = self.child("0.1.8", name="soliscode-0.1.7", ref="v0.1.7")
        self.assertMismatch(self.start(project, self.plugin("0.1.8")), "soliscode-0.1.7")

    def test_settings_pin_another_ref(self) -> None:
        project = self.child("0.1.8", ref="v0.1.7")
        self.assertMismatch(self.start(project, self.plugin("0.1.8")), "ref v0.1.7")

    def test_settings_enable_another_plugin(self) -> None:
        project = self.child("0.1.8", enabled="soliscode@soliscode-0.1.7")
        self.assertMismatch(self.start(project, self.plugin("0.1.8")), "enables soliscode@soliscode-0.1.7")

    def test_agents_name_another_release(self) -> None:
        project = self.child(
            "0.1.8", agents="See ~/.claude/plugins/marketplaces/soliscode-0.1.7/claude-plugin/rules.md\n"
        )
        self.assertMismatch(self.start(project, self.plugin("0.1.8")), "AGENTS.md")

    def test_agents_name_this_release(self) -> None:
        project = self.child(
            "0.1.8", agents="See ~/.claude/plugins/marketplaces/soliscode-0.1.8/claude-plugin/rules.md\n"
        )
        self.assertMatches(self.start(project, self.plugin("0.1.8")))

    def test_no_pom(self) -> None:
        self.assertMatches(self.start(self.child(None), self.plugin("0.1.8")))

    def test_no_project_file(self) -> None:
        out = self.start(self.child("0.1.8", project_file=False), self.plugin("0.1.8"))
        self.assertIn("no .claude/soliscode-project.md", out["hookSpecificOutput"]["additionalContext"])

    def test_soliscode_parent_from_its_working_copy(self) -> None:
        project = os.path.join(self.root, "parent")
        os.makedirs(project)
        with open(os.path.join(project, "pom.xml"), "w") as f:
            f.write(OWN_POM)
        plugin = self.plugin("0.1.8", where=os.path.join(project, "claude-plugin"))
        self.assertMatches(self.start(project, plugin))

    def test_soliscode_parent_with_the_plugin_from_elsewhere(self) -> None:
        project = os.path.join(self.root, "parent")
        os.makedirs(project)
        with open(os.path.join(project, "pom.xml"), "w") as f:
            f.write(OWN_POM)
        self.assertMismatch(
            self.start(project, self.plugin()),
            "claude --plugin-dir claude-plugin",
            "claude plugin install soliscode@soliscode-main --scope local",
        )

    def own(self, name: str = "parent") -> str:
        """A soliscode-parent working copy with its plugin at claude-plugin/."""
        project = os.path.join(self.root, name)
        os.makedirs(os.path.join(project, ".git", "worktrees"), exist_ok=True)
        with open(os.path.join(project, "pom.xml"), "w") as f:
            f.write(OWN_POM)
        self.plugin(where=os.path.join(project, "claude-plugin"))
        return project

    def worktree(self, clone: str, relative: bool = False) -> str:
        """A linked worktree of <clone> under its .claude/worktrees/, as git and Claude Code make one."""
        tree = os.path.join(clone, ".claude", "worktrees", "t1")
        os.makedirs(tree)
        gitdir = os.path.join(clone, ".git", "worktrees", "t1")
        os.makedirs(gitdir)
        with open(os.path.join(tree, "pom.xml"), "w") as f:
            f.write(OWN_POM)
        with open(os.path.join(tree, ".git"), "w") as f:
            f.write("gitdir: " + (os.path.relpath(gitdir, tree) if relative else gitdir) + "\n")
        return tree

    def start_event(self, project: str, plugin: str, **event: object) -> Any:
        r = run(
            "session-start.py",
            {"hook_event_name": "SessionStart", "source": "startup", **event},
            env={"CLAUDE_PROJECT_DIR": project, "CLAUDE_PLUGIN_ROOT": plugin},
        )
        self.assertEqual(r.returncode, 0, r.stderr)
        return json.loads(r.stdout)

    def test_soliscode_parent_with_a_release_names_it_and_the_disable(self) -> None:
        project = self.own()
        cache = os.path.join(self.root, "home", ".claude", "plugins", "cache", "soliscode-0.1.8", "soliscode", "0.1.8")
        out = self.start(project, self.plugin("0.1.8", where=cache))
        self.assertMismatch(
            out,
            "soliscode 0.1.8",
            cache,
            "claude plugin disable soliscode@soliscode-0.1.8 --scope local",
            "claude --plugin-dir claude-plugin",
            "--scope local",
        )

    def test_soliscode_parent_with_a_git_copy_of_main_gets_no_disable(self) -> None:
        project = self.own()
        cache = os.path.join(
            self.root, "home", ".claude", "plugins", "cache", "soliscode-main", "soliscode", "5077c967cdbe"
        )
        out = self.start(project, self.plugin(where=cache))
        self.assertMismatch(out, "soliscode-main now points elsewhere", "claude plugin marketplace add")
        self.assertNotIn("claude plugin disable", out["systemMessage"])

    def test_soliscode_parent_with_another_clones_plugin(self) -> None:
        project, other = self.own(), self.own("other")
        out = self.start(project, os.path.join(other, "claude-plugin"))
        self.assertMismatch(out, "another working copy of soliscode-parent", other)
        self.assertNotIn("claude plugin disable", out["systemMessage"])

    def test_worktree_with_the_project_dir_at_the_clone(self) -> None:
        # the desktop app's documented shape: CLAUDE_PROJECT_DIR stays the clone, the event's cwd is the worktree
        clone = self.own()
        for relative in (False, True):
            with self.subTest(relative=relative):
                tree = self.worktree(clone, relative)
                out = self.start_event(clone, os.path.join(clone, "claude-plugin"), cwd=os.path.join(tree, "src"))
                self.assertMismatch(out, "git worktree", "without a worktree")
                shutil.rmtree(tree)
                shutil.rmtree(os.path.join(clone, ".git", "worktrees", "t1"))

    def test_worktree_with_the_project_dir_at_the_worktree(self) -> None:
        # claude -w in a terminal: CLAUDE_PROJECT_DIR is the worktree, the plugin the clone's local install
        clone = self.own()
        tree = self.worktree(clone)
        self.assertMismatch(self.start_event(tree, os.path.join(clone, "claude-plugin"), cwd=tree), "git worktree")

    def test_worktree_with_its_own_plugin_dir_matches(self) -> None:
        clone = self.own()
        tree = self.worktree(clone)
        self.plugin(where=os.path.join(tree, "claude-plugin"))
        self.assertMatches(self.start_event(tree, os.path.join(tree, "claude-plugin"), cwd=tree))

    def test_worktree_is_checked_at_startup_only(self) -> None:
        clone = self.own()
        tree = self.worktree(clone)
        for source in ("resume", "clear", "compact"):
            with self.subTest(source=source):
                self.assertMatches(
                    self.start_event(clone, os.path.join(clone, "claude-plugin"), source=source, cwd=tree)
                )

    def test_unreadable_git_file_or_odd_cwd_keeps_the_rules(self) -> None:
        clone = self.own()
        tree = self.worktree(clone)
        with open(os.path.join(tree, ".git"), "wb") as f:
            f.write(b"gitdir: \xff\xfe\n")
        for cwd in (tree, "a\u0000b", 7, ["x"]):
            with self.subTest(cwd=cwd):
                self.assertMatches(self.start_event(clone, os.path.join(clone, "claude-plugin"), cwd=cwd))

    def test_soliscode_parent_on_the_clone_matches_with_a_cwd(self) -> None:
        clone = self.own()
        self.assertMatches(self.start_event(clone, os.path.join(clone, "claude-plugin"), cwd=clone))

    def test_child_with_a_working_copy_plugin_is_a_mismatch(self) -> None:
        clone = self.own()
        for parent in (SNAPSHOT, "0.1.8"):
            with self.subTest(parent=parent):
                out = self.start(self.child(parent), os.path.join(clone, "claude-plugin"))
                self.assertMismatch(
                    out, "working copy of soliscode-parent", clone, "started with --plugin-dir, restart it without"
                )

    def test_child_with_a_release_from_the_cache_or_a_marketplace_clone_matches(self) -> None:
        plugins = os.path.join(self.root, "home", ".claude", "plugins")
        marketplace = os.path.join(plugins, "marketplaces", "soliscode-0.1.8")
        cached = os.path.join(plugins, "cache", "soliscode-0.1.8", "soliscode")
        for where in (marketplace, cached):  # a pom.xml beside each root, so only the install rule keeps it out
            os.makedirs(where)
            with open(os.path.join(where, "pom.xml"), "w") as f:
                f.write(OWN_POM)  # a git marketplace's clone holds this repository's pom.xml beside claude-plugin/
        # ~/.claude/plugins as a link to a store of another name: only the path as given says plugins/
        store = os.path.join(self.root, "cc-store", "marketplaces", "soliscode-0.1.8")
        os.makedirs(store)
        with open(os.path.join(store, "pom.xml"), "w") as f:
            f.write(OWN_POM)
        linked = os.path.join(self.root, "linkhome", ".claude")
        os.makedirs(linked)
        os.symlink(os.path.join(self.root, "cc-store"), os.path.join(linked, "plugins"))
        for root in (
            os.path.join(cached, "0.1.8"),
            os.path.join(marketplace, "claude-plugin"),
            os.path.join(linked, "plugins", "marketplaces", "soliscode-0.1.8", "claude-plugin"),
        ):
            with self.subTest(root=root):
                self.assertMatches(self.start(self.child("0.1.8"), self.plugin("0.1.8", where=root)))

    def test_malformed_settings_are_a_mismatch_and_keep_the_rules(self) -> None:
        project = self.child("0.1.8")
        for settings in [
            '{"enabledPlugins": ["soliscode@soliscode-0.1.8"]}',
            '{"extraKnownMarketplaces": {"soliscode-0.1.8": {"source": "v0.1.8"}}}',
            '["not", "an", "object"]',
            "{not json",
        ]:
            with self.subTest(settings=settings):
                with open(os.path.join(project, ".claude", "settings.json"), "w") as f:
                    f.write(settings)
                self.assertMismatch(self.start(project, self.plugin("0.1.8")), ".claude/settings.json")

    def test_settings_take_the_plugin_from_elsewhere(self) -> None:
        project = self.child("0.1.8")
        path = os.path.join(project, ".claude", "settings.json")
        with open(path) as f:
            settings = json.load(f)
        settings["extraKnownMarketplaces"]["soliscode-0.1.8"]["source"]["url"] = "https://example.com/fork.git"
        with open(path, "w") as f:
            json.dump(settings, f)
        self.assertMismatch(self.start(project, self.plugin("0.1.8")), "example.com/fork.git")

    def test_unreadable_pom_is_not_checked(self) -> None:
        project = self.child("0.1.8")
        with open(os.path.join(project, "pom.xml"), "w") as f:
            f.write("<project")
        self.assertMatches(self.start(project, self.plugin("0.1.9")))


REPOSITORY = os.path.dirname(PLUGIN)
sys.path.insert(0, os.path.join(REPOSITORY, "scripts", "lib"))
import check_plugin_validation


def result(
    errors: Iterable[object] = (), warnings: Iterable[object] = (), contents: Iterable[object] = ()
) -> dict[str, Any]:
    return {
        "success": not errors and not warnings,
        "manifest": {"file": "m", "errors": list(errors), "warnings": list(warnings)},
        "contents": list(contents),
    }


NO_VERSION = {"path": "version", "message": "No version specified. Consider adding a version"}
MAIN = {"name": "soliscode-main", "plugins": [{"name": "soliscode", "source": "./claude-plugin"}]}


class Validation(unittest.TestCase):
    """What scripts/test-plugin.sh makes of `claude plugin validate --strict --json`."""

    def test_main_passes_with_only_the_missing_version(self) -> None:
        self.assertEqual(
            check_plugin_validation.problems(MAIN, {"name": "soliscode"}, [result(warnings=[NO_VERSION])] * 2), []
        )

    def test_a_release_may_not_warn(self) -> None:
        release = dict(MAIN, name="soliscode-0.1.8")
        found = check_plugin_validation.problems(
            release, {"name": "soliscode", "version": "0.1.8"}, [result(warnings=[NO_VERSION]), result()]
        )
        self.assertEqual(len(found), 1)

    def test_a_broken_hooks_json_fails(self) -> None:
        """The validator reports a component's errors under "contents", not under "manifest"."""
        broken = {
            "file": "claude-plugin/hooks/hooks.json",
            "type": "hooks",
            "warnings": [],
            "errors": [{"path": "hooks", "message": "hooks.PreToolUse: must be an array of matchers"}],
        }
        found = check_plugin_validation.problems(MAIN, {"name": "soliscode"}, [result(), result(contents=[broken])])
        self.assertTrue(any("hooks.json" in f for f in found), found)

    def test_a_component_warning_fails(self) -> None:
        agent = {"file": "agents/code-reviewer.md", "errors": [], "warnings": [{"path": "name", "message": "x"}]}
        self.assertTrue(
            check_plugin_validation.problems(MAIN, {"name": "soliscode"}, [result(), result(contents=[agent])])
        )

    def test_the_name_follows_the_version(self) -> None:
        self.assertTrue(
            check_plugin_validation.problems(MAIN, {"name": "soliscode", "version": "0.1.8"}, [result(), result()])
        )
        self.assertTrue(
            check_plugin_validation.problems(
                dict(MAIN, name="soliscode-0.1.8"), {"name": "soliscode"}, [result(), result()]
            )
        )

    def test_no_result_fails(self) -> None:
        self.assertTrue(check_plugin_validation.problems(MAIN, {"name": "soliscode"}, [None, result()]))


class Components(unittest.TestCase):
    """Each skill and agent opens with front matter that names it and says when it is used:
    the validator does not catch a skill whose front matter cannot be read."""

    def front_matter(self, path: str) -> dict[str, str]:
        with open(path, encoding="utf-8") as f:
            lines = f.read().splitlines()
        self.assertEqual(lines[0], "---", path)
        end = lines.index("---", 1)
        values, key = {}, None
        for line in lines[1:end]:
            if line[:1] in (" ", "\t") and key:
                values[key] += " " + line.strip()
                continue
            key, sep, value = line.partition(":")
            self.assertTrue(sep and key.strip() and " " not in key.strip(), f"{path}: {line!r}")
            key = key.strip()
            values[key] = value.strip()
        return values

    def test_skills_and_agents(self) -> None:
        found = []
        for kind in ("skills", "agents"):
            for root, _, files in os.walk(os.path.join(PLUGIN, kind)):
                for name in files:
                    if name == "SKILL.md" or (kind == "agents" and name.endswith(".md")):
                        found.append(os.path.join(root, name))
        self.assertEqual(len(found), 7, found)
        for path in found:
            with self.subTest(path=path):
                values = self.front_matter(path)
                expected = (
                    os.path.basename(os.path.dirname(path))
                    if path.endswith("SKILL.md")
                    else os.path.basename(path)[:-3]
                )
                self.assertEqual(values.get("name"), expected)
                self.assertTrue(values.get("description"))

    def test_hooks_json_names_each_hook(self) -> None:
        with open(os.path.join(HOOKS, "hooks.json"), encoding="utf-8") as f:
            hooks = json.load(f)["hooks"]
        commands = [h["command"] for entries in hooks.values() for e in entries for h in e["hooks"]]
        for name in ("session-start.py", "protect-generated.py", "guard-maven-settings.py", "approval-flags.py"):
            self.assertTrue(any(name in c for c in commands), name)
            self.assertTrue(os.path.exists(os.path.join(HOOKS, name)), name)
        edits = [h["command"] for e in hooks["PreToolUse"] if "Edit" in e["matcher"] for h in e["hooks"]]
        self.assertTrue(any("approval-flags.py" in c for c in edits), "the approval hook on edits (#30)")


if __name__ == "__main__":
    unittest.main()
