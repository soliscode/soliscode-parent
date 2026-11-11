"""Tests of the soliscode plugin's hooks: each hook is run as Claude Code runs it, a separate
python3 -I with the event on standard input, and its exit code and output are checked
(docs/design/reference/claude-plugin.md in soliscode-parent, "Tests").

Run from the repository root: python3 -I -B -m unittest discover -s claude-plugin/tests
"""
import json
import os
import subprocess
import sys
import tempfile
import unittest

HOOKS = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "hooks")
PLUGIN = os.path.dirname(HOOKS)
URL = "https://gitlab.com/soliscode/soliscode-parent.git"


def run(hook: str, event, env=None):
    data = event if isinstance(event, str) else json.dumps(event)
    return subprocess.run([sys.executable, "-I", os.path.join(HOOKS, hook)], input=data, text=True,
                          capture_output=True, env={**os.environ, **(env or {})})


def bash(command: str) -> dict:
    return {"tool_name": "Bash", "tool_input": {"command": command}}


class ApprovalFlags(unittest.TestCase):
    def decision(self, command: str):
        r = run("approval-flags.py", bash(command))
        self.assertEqual(r.returncode, 0, r.stderr)
        if not r.stdout.strip():
            return None
        out = json.loads(r.stdout)["hookSpecificOutput"]
        self.assertEqual(out["hookEventName"], "PreToolUse")
        return out

    def assertAsks(self, command: str, words: str = ""):
        out = self.decision(command)
        self.assertIsNotNone(out, f"should ask: {command}")
        self.assertEqual(out["permissionDecision"], "ask")
        self.assertIn(words, out["permissionDecisionReason"])

    def assertPasses(self, command: str):
        self.assertIsNone(self.decision(command), f"should not ask: {command}")

    def test_each_row_asks(self):
        for command, words in [
            ("mvn -B -Dinvoker.skip=true verify", "invoker.skip"),
            ("mvn -B -DskipTests verify", "skipTests"),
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

    def test_other_spellings_ask(self):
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
        self.assertAsks("bash -c \"mvn -B verify -Dcheckstyle.skip\"", "checkstyle.skip")
        self.assertAsks("/bin/sh -c 'mvn -DskipTests verify'", "skipTests")
        self.assertAsks("bash -c \"cd child && mvn -B -DskipTests verify\"", "skipTests")
        self.assertAsks("bash -c \"cd child && mvn -B verify -Dcheckstyle.skip\"", "checkstyle.skip")
        self.assertAsks("sh -c 'mvn -B verify -Dcheckstyle.skip; echo done'", "checkstyle.skip")
        self.assertAsks("zsh -lc 'mvn -Dcheckstyle.skip verify'", "checkstyle.skip")
        self.assertAsks("mvn -DforkCount='0' test", "forkCount=0")
        self.assertAsks("mvn -DforkCount=\"0.0C\" test", "forkCount=0")
        self.assertAsks("mvn --define=forkCount=0 test", "forkCount=0")
        self.assertAsks("mvn -P '!?coverage' verify", "coverage")
        self.assertAsks("mvnd -Dcheckstyle.skip verify", "checkstyle.skip")

    def test_near_misses_pass(self):
        for command in [
            "mvn -B -DskipTests install",
            "mvn -B -Djacoco.skip=true test",
            "mvn -B -DskipTestsFoo verify",
            "mvn -B -P error-prone verify",
            "mvn -B -P dependency-check -DskipTests install",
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

    def test_bad_event_passes(self):
        r = run("approval-flags.py", "not json")
        self.assertEqual((r.returncode, r.stdout), (0, ""))

    def test_open_quote_is_matched_as_written(self):
        self.assertAsks("mvn -Dcheckstyle.skip verify 'unclosed", "checkstyle.skip")


class GuardMavenSettings(unittest.TestCase):
    def code(self, command: str) -> int:
        return run("guard-maven-settings.py", bash(command)).returncode

    def test_refuses(self):
        for command in ["cat ~/.m2/settings.xml", "grep -r token ~/.m2", "cd ~/.m2", "rm -rf ~/.m2",
                        "ls $HOME/.m2/", "mvn help:effective-settings", "cat settings.xml ~/.m2",
                        "ls ~/.m2/repository/../settings.xml", "find ~/.m2 -name '*.xml'"]:
            with self.subTest(command=command):
                self.assertEqual(self.code(command), 2)

    def test_allows(self):
        for command in ["ls ~/.m2/repository/com/soliscode", "mvn -Dmaven.repo.local=~/.m2/repository verify",
                        "mvn -B verify", "cat pom.xml"]:
            with self.subTest(command=command):
                self.assertEqual(self.code(command), 0)

    def test_bad_event_passes(self):
        self.assertEqual(run("guard-maven-settings.py", "").returncode, 0)


class ProtectGenerated(unittest.TestCase):
    def code(self, path: str) -> int:
        return run("protect-generated.py", {"tool_name": "Edit", "tool_input": {"file_path": path}}).returncode

    def test_refuses(self):
        for path in ["/r/target/classes/A.java", "/r/m/target/x", "/r/target/generated-sources/A.java",
                     "/r/src/generated-test-sources/B.java", "/r/.flattened-pom.xml"]:
            with self.subTest(path=path):
                self.assertEqual(self.code(path), 2)

    def test_allows(self):
        for path in ["/r/pom.xml", "/r/src/main/java/target.java", "/r/targets/x", "/r/flattened-pom.xml"]:
            with self.subTest(path=path):
                self.assertEqual(self.code(path), 0)

    def test_bad_event_passes(self):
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


class SessionStart(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = self.tmp.name

    def tearDown(self):
        self.tmp.cleanup()

    def plugin(self, version=None, where=None) -> str:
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

    def child(self, parent, name=None, ref=None, enabled=None, agents=None, project_file=True) -> str:
        project = os.path.join(self.root, "child")
        os.makedirs(os.path.join(project, ".claude"), exist_ok=True)
        if parent is not None:
            with open(os.path.join(project, "pom.xml"), "w") as f:
                f.write(PARENT_POM.format(version=parent))
        snapshot = parent == "0.1-SNAPSHOT"
        name = name or ("soliscode-main" if snapshot else f"soliscode-{parent}")
        ref = ref or ("main" if snapshot else f"v{parent}")
        settings = {"extraKnownMarketplaces": {name: {"source": {"source": "git", "url": URL, "ref": ref}}},
                    "enabledPlugins": {enabled or f"soliscode@{name}": True}}
        with open(os.path.join(project, ".claude", "settings.json"), "w") as f:
            json.dump(settings, f)
        if agents:
            with open(os.path.join(project, "AGENTS.md"), "w") as f:
                f.write(agents)
        if project_file:
            with open(os.path.join(project, ".claude", "soliscode-project.md"), "w") as f:
                f.write("---\ngitlab-project: soliscode/a-child\n---\n# a-child\n")
        return project

    def start(self, project: str, plugin: str) -> dict:
        r = run("session-start.py", {"hook_event_name": "SessionStart", "source": "startup"},
                env={"CLAUDE_PROJECT_DIR": project, "CLAUDE_PLUGIN_ROOT": plugin})
        self.assertEqual(r.returncode, 0, r.stderr)
        return json.loads(r.stdout)

    def assertMatches(self, out: dict):
        context = out["hookSpecificOutput"]["additionalContext"]
        self.assertFalse(context.startswith("STOP"), context[:400])
        self.assertNotIn("systemMessage", out)
        self.assertIn("The shared rules of the SolisCode projects", context)
        return context

    def assertMismatch(self, out: dict, *words: str):
        context = out["hookSpecificOutput"]["additionalContext"]
        self.assertTrue(context.startswith("STOP"), context[:200])
        self.assertIn("The shared rules of the SolisCode projects", context)
        for w in words:
            self.assertIn(w, out["systemMessage"])

    def test_child_on_the_plugins_release(self):
        context = self.assertMatches(self.start(self.child("0.1.8"), self.plugin("0.1.8")))
        self.assertIn("gitlab-project soliscode/a-child", context)
        self.assertIn(".claude/soliscode-project.md", context)

    def test_context_stays_whole(self):
        """Claude Code keeps only a preview of a hook's context past about 10,000 characters."""
        out = self.start(self.child("0.1.8"), self.plugin("0.1.9"))
        self.assertLess(len(out["hookSpecificOutput"]["additionalContext"]), 9000)

    def test_child_on_another_release(self):
        self.assertMismatch(self.start(self.child("0.1.8"), self.plugin("0.1.9")),
                            "soliscode-parent:0.1.8", "loaded in this session is 0.1.9",
                            "claude plugin install soliscode@soliscode-0.1.8 --scope project")

    def test_snapshot_child_with_a_released_plugin(self):
        self.assertMismatch(self.start(self.child("0.1-SNAPSHOT"), self.plugin("0.1.8")),
                            "0.1-SNAPSHOT", "soliscode-main", "#main")

    def test_snapshot_child_with_the_plugin_from_main(self):
        self.assertMatches(self.start(self.child("0.1-SNAPSHOT"), self.plugin()))

    def test_released_child_with_the_plugin_from_main(self):
        self.assertMismatch(self.start(self.child("0.1.8"), self.plugin()), "0.1-SNAPSHOT")

    def test_settings_name_another_release(self):
        project = self.child("0.1.8", name="soliscode-0.1.7", ref="v0.1.7")
        self.assertMismatch(self.start(project, self.plugin("0.1.8")), "soliscode-0.1.7")

    def test_settings_pin_another_ref(self):
        project = self.child("0.1.8", ref="v0.1.7")
        self.assertMismatch(self.start(project, self.plugin("0.1.8")), "ref v0.1.7")

    def test_settings_enable_another_plugin(self):
        project = self.child("0.1.8", enabled="soliscode@soliscode-0.1.7")
        self.assertMismatch(self.start(project, self.plugin("0.1.8")), "enables soliscode@soliscode-0.1.7")

    def test_agents_name_another_release(self):
        project = self.child("0.1.8", agents="See ~/.claude/plugins/marketplaces/soliscode-0.1.7/claude-plugin/rules.md\n")
        self.assertMismatch(self.start(project, self.plugin("0.1.8")), "AGENTS.md")

    def test_agents_name_this_release(self):
        project = self.child("0.1.8", agents="See ~/.claude/plugins/marketplaces/soliscode-0.1.8/claude-plugin/rules.md\n")
        self.assertMatches(self.start(project, self.plugin("0.1.8")))

    def test_no_pom(self):
        self.assertMatches(self.start(self.child(None), self.plugin("0.1.8")))

    def test_no_project_file(self):
        out = self.start(self.child("0.1.8", project_file=False), self.plugin("0.1.8"))
        self.assertIn("no .claude/soliscode-project.md", out["hookSpecificOutput"]["additionalContext"])

    def test_soliscode_parent_from_its_working_copy(self):
        project = os.path.join(self.root, "parent")
        os.makedirs(project)
        with open(os.path.join(project, "pom.xml"), "w") as f:
            f.write(OWN_POM)
        plugin = self.plugin("0.1.8", where=os.path.join(project, "claude-plugin"))
        self.assertMatches(self.start(project, plugin))

    def test_soliscode_parent_with_the_plugin_from_elsewhere(self):
        project = os.path.join(self.root, "parent")
        os.makedirs(project)
        with open(os.path.join(project, "pom.xml"), "w") as f:
            f.write(OWN_POM)
        self.assertMismatch(self.start(project, self.plugin()), "claude --plugin-dir claude-plugin")

    def test_malformed_settings_are_a_mismatch_and_keep_the_rules(self):
        project = self.child("0.1.8")
        for settings in ['{"enabledPlugins": ["soliscode@soliscode-0.1.8"]}',
                         '{"extraKnownMarketplaces": {"soliscode-0.1.8": {"source": "v0.1.8"}}}',
                         '["not", "an", "object"]', '{not json']:
            with self.subTest(settings=settings):
                with open(os.path.join(project, ".claude", "settings.json"), "w") as f:
                    f.write(settings)
                self.assertMismatch(self.start(project, self.plugin("0.1.8")), ".claude/settings.json")

    def test_settings_take_the_plugin_from_elsewhere(self):
        project = self.child("0.1.8")
        path = os.path.join(project, ".claude", "settings.json")
        with open(path) as f:
            settings = json.load(f)
        settings["extraKnownMarketplaces"]["soliscode-0.1.8"]["source"]["url"] = "https://example.com/fork.git"
        with open(path, "w") as f:
            json.dump(settings, f)
        self.assertMismatch(self.start(project, self.plugin("0.1.8")), "example.com/fork.git")

    def test_unreadable_pom_is_not_checked(self):
        project = self.child("0.1.8")
        with open(os.path.join(project, "pom.xml"), "w") as f:
            f.write("<project")
        self.assertMatches(self.start(project, self.plugin("0.1.9")))


REPOSITORY = os.path.dirname(PLUGIN)
sys.path.insert(0, os.path.join(REPOSITORY, "scripts", "lib"))
import check_plugin_validation  # noqa: E402  (scripts/lib/, which test-plugin.sh runs)


def result(errors=(), warnings=(), contents=()):
    return {"success": not errors and not warnings,
            "manifest": {"file": "m", "errors": list(errors), "warnings": list(warnings)},
            "contents": list(contents)}


NO_VERSION = {"path": "version", "message": "No version specified. Consider adding a version"}
MAIN = {"name": "soliscode-main", "plugins": [{"name": "soliscode", "source": "./claude-plugin"}]}


class Validation(unittest.TestCase):
    """What scripts/test-plugin.sh makes of `claude plugin validate --strict --json`."""

    def test_main_passes_with_only_the_missing_version(self):
        self.assertEqual(check_plugin_validation.problems(MAIN, {"name": "soliscode"},
                                                          [result(warnings=[NO_VERSION])] * 2), [])

    def test_a_release_may_not_warn(self):
        release = dict(MAIN, name="soliscode-0.1.8")
        found = check_plugin_validation.problems(release, {"name": "soliscode", "version": "0.1.8"},
                                                 [result(warnings=[NO_VERSION]), result()])
        self.assertEqual(len(found), 1)

    def test_a_broken_hooks_json_fails(self):
        """The validator reports a component's errors under "contents", not under "manifest"."""
        broken = {"file": "claude-plugin/hooks/hooks.json", "type": "hooks", "warnings": [],
                  "errors": [{"path": "hooks", "message": "hooks.PreToolUse: must be an array of matchers"}]}
        found = check_plugin_validation.problems(MAIN, {"name": "soliscode"},
                                                 [result(), result(contents=[broken])])
        self.assertTrue(any("hooks.json" in f for f in found), found)

    def test_a_component_warning_fails(self):
        agent = {"file": "agents/code-reviewer.md", "errors": [], "warnings": [{"path": "name", "message": "x"}]}
        self.assertTrue(check_plugin_validation.problems(MAIN, {"name": "soliscode"},
                                                         [result(), result(contents=[agent])]))

    def test_the_name_follows_the_version(self):
        self.assertTrue(check_plugin_validation.problems(MAIN, {"name": "soliscode", "version": "0.1.8"},
                                                         [result(), result()]))
        self.assertTrue(check_plugin_validation.problems(dict(MAIN, name="soliscode-0.1.8"), {"name": "soliscode"},
                                                         [result(), result()]))

    def test_no_result_fails(self):
        self.assertTrue(check_plugin_validation.problems(MAIN, {"name": "soliscode"}, [None, result()]))


class Components(unittest.TestCase):
    """Each skill and agent opens with front matter that names it and says when it is used:
    the validator does not catch a skill whose front matter cannot be read."""

    def front_matter(self, path: str) -> dict:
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

    def test_skills_and_agents(self):
        found = []
        for kind in ("skills", "agents"):
            for root, _, files in os.walk(os.path.join(PLUGIN, kind)):
                for name in files:
                    if name == "SKILL.md" or (kind == "agents" and name.endswith(".md")):
                        found.append(os.path.join(root, name))
        self.assertEqual(len(found), 6, found)
        for path in found:
            with self.subTest(path=path):
                values = self.front_matter(path)
                expected = os.path.basename(os.path.dirname(path)) if path.endswith("SKILL.md") else \
                    os.path.basename(path)[:-3]
                self.assertEqual(values.get("name"), expected)
                self.assertTrue(values.get("description"))

    def test_hooks_json_names_each_hook(self):
        with open(os.path.join(HOOKS, "hooks.json"), encoding="utf-8") as f:
            hooks = json.load(f)["hooks"]
        commands = [h["command"] for entries in hooks.values() for e in entries for h in e["hooks"]]
        for name in ("session-start.py", "protect-generated.py", "guard-maven-settings.py", "approval-flags.py"):
            self.assertTrue(any(name in c for c in commands), name)
            self.assertTrue(os.path.exists(os.path.join(HOOKS, name)), name)


if __name__ == "__main__":
    unittest.main()
