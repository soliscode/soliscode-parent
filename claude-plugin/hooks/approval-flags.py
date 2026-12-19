# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
"""PreToolUse hook: ask the user before a shell command that uses what needs their approval.

CLAUDE.md lists what is never used without the user's approval in the current session: a skip
switch, a property that narrows or lowers a gate, a gate's profile turned off, an ErrorProne option
that demotes a check, a property passed to Maven through the JVM's options, and since #30 the performance
gate's baselines (its `baseline` goal, an edit under src/performance/baselines/, a shell command that writes
there). This hook spots those in a command that runs Maven or the project's scripts, in an edit, or in a
command that writes to a baseline, and returns "ask", so that Claude Code's permission
prompt puts the command, and the rule, to the user; their answer is the approval, for that command
only. It refuses nothing itself (the user's decision on soliscode/soliscode-parent#13), and the list
in CLAUDE.md still holds where the hook cannot see (a command built from a variable, say).
docs/design/reference/claude-plugin.md in soliscode-parent, "The approval hook", has the table.
"""
import json
import os
import re
import shlex
import sys

# Properties that need approval whatever the goal, with the rule each breaks.
ALWAYS = {
    "invoker.skip": "-Dinvoker.skip skips the child projects: never in a verify",
    "jacoco.minimum.coverage": "-Djacoco.minimum.coverage on the command line lowers the coverage gate",
    "checkstyle.skip": "-Dcheckstyle.skip is never used, even where the parent fixes it",
    "maven.javadoc.skip": "-Dmaven.javadoc.skip is never used, even where the parent fixes it",
    "enforcer.skip": "-Denforcer.skip is never used, even where the parent fixes it",
    "maven.test.skip": "-Dmaven.test.skip is never used",
    "maven.test.failure.ignore": "-Dmaven.test.failure.ignore is never used in a gate",
    "jacoco.haltOnFailure": "-Djacoco.haltOnFailure is never used",
    "argLine": "a command-line -DargLine replaces the JaCoCo agent",
    "enforcer.rules": "-Denforcer.rules is never used",
    "enforcer.skipRules": "-Denforcer.skipRules is never used",
    "rules": "-Drules is never used",
    "checkstyle.includes": "a property that narrows the Checkstyle gate",
    "checkstyle.excludes": "a property that narrows the Checkstyle gate",
    "checkstyle.suppressions.location": "a property that narrows the Checkstyle gate",
    "checkstyle.suppression.expression": "a property that narrows the Checkstyle gate",
    "checkstyle.violation.ignore": "a property that narrows the Checkstyle gate",
    "license.includedTypes": "a property that narrows the licence gate",
    "license.missingLicensesFileArtifact": "a property that narrows the licence gate",
    "excludePackageNames": "a property that narrows the Javadoc gate",
    "maven.javadoc.skippedModules": "a property that narrows the Javadoc gate",
}
# Properties that need approval only in a verify: fine in a child's install gate.
IN_VERIFY = {
    "skipTests": "-DskipTests in a full verify leaves the coverage check nothing to check",
    # Added in #35 (the user's decision): Surefire's skipExec, which publish-javadoc.sh passes, skips the tests as
    # -DskipTests does, and even where a POM sets skipTests itself.
    "maven.test.skip.exec": "-Dmaven.test.skip.exec in a full verify leaves the coverage check nothing to check",
    "jacoco.skip": "-Djacoco.skip in a full verify leaves the coverage check nothing to check",
    "jacoco.check.skip": "a full verify never passes -Djacoco.check.skip",
    # Added in #43 (the user's decision): the integration tests, which a merge's or a release's verify runs
    "skipITs": "-DskipITs in a merge's or a release's verify leaves the integration tests out",
}
GATE_PROFILES = {
    "error-prone", "checkstyle-main", "checkstyle-test", "coverage", "license-main", "license-test", "architecture",
    "performance",
    # Added in #43 (the user's decision): not a gate's, but the integration tests', which -DskipITs also skips
    "soliscode-integration-test",
}
JVM_OPTIONS = ("MAVEN_OPTS", "JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS")
DEMOTE = re.compile(r"-XepAllErrorsAsWarnings|-XepDisableAllChecks|-Xep:[\w.]+:(?:WARN|OFF)\b")
RUNS_BUILD = re.compile(r"(?:^|/)(?:mvn|mvnw|mvnd|mvnDebug|verify\.sh|release\.sh)$")
# Parts of a command checked on their own: lines, lists and pipes, and subshells and command
# substitutions, whose brackets would otherwise stick to the words beside them.
SEPARATORS = re.compile(r"\n|;|&&|\|\||(?<!>)\||\$\(|[()`]")
SHELLS = {"bash", "sh", "zsh"}
ZERO_FORKS = re.compile(r"0(?:\.0+)?C?")
# The performance gate's baseline goal, by its prefix or full coordinates, with or without a version and an
# execution id (design.md in soliscode-parent, section 12.7).
BASELINE_GOAL = re.compile(
    r"(?:soliscode-performance|com\.soliscode:soliscode-performance-maven-plugin(?::[^:@\s]+)?):baseline(?:@\S*)?")
BASELINE_GOAL_REASON = "the baseline goal records, updates, accepts or removes a performance baseline"
# Added in #45 (the user's decision of 2026-12-19): an upload to the Maven Central Portal, by deploy.sh or by a Maven
# build that turns on the profile soliscode-publish and runs deploy (or the publish goal itself). It stops at the
# Portal's validation, but it is outward-facing, and a release on Central can never be changed or deleted.
DEPLOY_SCRIPT = re.compile(r"(?:^|/)deploy\.sh$")
PUBLISH_GOAL = re.compile(r"(?:central-publishing|org\.sonatype\.central:central-publishing-maven-plugin(?::[^:]+)?):publish(?:@.*)?")
DEPLOY_REASON = "it uploads a release to the Maven Central Portal (deploy.sh, or -P soliscode-publish with deploy)"
# A baseline's directory, in any case: macOS's default file system ignores case.
BASELINES = re.compile(r"(?:^|[/*])src/performance/baselines(?:/|$|\*)", re.IGNORECASE)
BASELINE_FILE = re.compile(r"(?:^|/)src/performance/baselines/", re.IGNORECASE)
EDITS = {"Edit", "Write", "MultiEdit", "NotebookEdit"}
# The shell's writers of a path they name, and git's, find's and a pipeline's (section 12.7).
WRITERS = {"rm", "rmdir", "mv", "cp", "ln", "tee", "touch", "truncate", "dd", "install", "rsync", "unlink", "xargs",
           "parallel"}
WRAPPERS = {"sudo", "command", "builtin", "exec", "nohup", "time", "nice"}
IN_PLACE = {"sed", "perl"}
GIT_WRITERS = {"rm", "mv", "checkout", "restore", "reset", "stash", "clean", "apply"}
FIND_WRITERS = {"-delete", "-exec", "-execdir", "-ok", "-okdir"}
PIPED = {"xargs", "parallel"} | SHELLS
REDIRECT = re.compile(r">>?\|?&?(.*)$")  # anywhere in a word: x>file, 2>file, &>file, >|file
# Wrappers' options that take an argument, so that it is not read as the program.
WRAPPER_ARGS = {"sudo": {"-u", "-g", "-C", "-D", "-h", "-p", "-r", "-t", "-U", "--user", "--group", "--chdir"},
                "env": {"-u", "-C", "-S", "--unset", "--chdir", "--split-string"},
                "timeout": {"-s", "-k", "--signal", "--kill-after"}, "nice": {"-n", "--adjustment"}}
# A command's segments, split only where one command ends: a writer's substitutions stay its own words.
COMMANDS = re.compile(r"\n|;|&&|\|\||(?<!>)\|")
BASELINE_SHELL_REASON = "this command writes under src/performance/baselines/, which changes a performance baseline"


def words(part: str) -> list[str]:
    try:
        return shlex.split(part, posix=True)
    except ValueError:  # an open quote: match the words as written, without the quote marks
        return [w.strip("'\"") for w in part.split()]


def properties(ws: list[str]) -> list[tuple[str, str]]:
    """The (name, value) of each property a command sets with -D, -D <name> or --define <name>."""
    names = []
    for i, w in enumerate(ws):
        value = None
        if w.startswith("-D") and len(w) > 2:
            value = w[2:]
        elif w in ("-D", "--define") and i + 1 < len(ws):
            value = ws[i + 1]
        elif w.startswith("--define="):
            value = w[len("--define="):]
        if value is not None:
            name, _, val = value.partition("=")
            names.append((name, val))
    return names


def profiles(ws: list[str]) -> list[str]:
    """The profiles a command names with -P or --activate-profiles, each as written (with ! or -)."""
    found = []
    for i, w in enumerate(ws):
        value = None
        if w in ("-P", "--activate-profiles") and i + 1 < len(ws):
            value = ws[i + 1]
        elif w.startswith("--activate-profiles="):
            value = w.split("=", 1)[1]
        elif w.startswith("-P") and len(w) > 2:
            value = w[2:]
        if value is not None:
            found += [p.strip() for p in value.split(",") if p.strip()]
    return found


def names_baselines(word: str) -> bool:
    return bool(BASELINES.search(word))


def program(ws: list[str]) -> tuple[str, list[str]]:
    """The part's program, by its base name, past NAME=value words and wrappers (sudo, env, timeout <n>, and
    their options), and the words after it."""
    wrapper = ""
    i = 0
    while i < len(ws):
        name = os.path.basename(ws[i])
        if re.fullmatch(r"[A-Za-z_][A-Za-z0-9_]*=.*", ws[i]) or ws[i] in ("{", "!"):
            i += 1
        elif re.fullmatch(r"\d*>>?\|?&?.*|&>>?.*|\d*<.*", ws[i]):  # a leading redirection, checked apart
            i += 2 if re.fullmatch(r"\d*>>?\|?&?|&>>?|\d*<", ws[i]) else 1
        elif wrapper and ws[i] in WRAPPER_ARGS.get(wrapper, ()):
            i += 2
        elif wrapper and re.fullmatch(r"-.*|\d+(?:\.\d+)?[smhd]?", ws[i]):
            i += 1
        elif name in WRAPPERS or name in ("env", "timeout"):
            wrapper = name
            i += 1
        else:
            return name, ws[i + 1:]
    return "", []


def git_subcommand(args: list[str]) -> str:
    i = 0
    while i < len(args):
        if args[i] in ("-C", "-c"):
            i += 2
        elif args[i].startswith("-"):
            i += 1
        else:
            return args[i]
    return ""


def redirects_to_baselines(ws: list[str]) -> bool:
    for i, w in enumerate(ws):
        m = REDIRECT.search(w)
        if not m:
            continue
        target = m.group(1) or (ws[i + 1] if i + 1 < len(ws) else "")
        if names_baselines(target):
            return True
    return False


def writes_baselines(ws: list[str]) -> bool:
    """Whether a part of a command writes to a path under src/performance/baselines that it names."""
    if redirects_to_baselines(ws):
        return True
    if not any(names_baselines(w) for w in ws):
        return False
    name, args = program(ws)
    if name in WRITERS:
        return True
    if name in IN_PLACE:
        return any(re.fullmatch(r"-[A-Za-z]*i\S*", a) and not a.startswith(("-M", "-I")) or a.startswith("--in-place")
                   for a in args)
    if name == "git":
        return git_subcommand(args) in GIT_WRITERS
    if name == "find":
        return any(a in FIND_WRITERS for a in args)
    return False


def pipes_baselines(command: str) -> bool:
    """Whether a pipeline hands what a part naming the baselines lists to xargs, parallel or a shell."""
    for line in re.split(r"\n|;|&&|\|\|", command):
        named = False
        for part in re.split(r"(?<!>)\|", line):
            ws = words(part)
            if named and program(ws)[0] in PIPED:
                return True
            named = named or any(names_baselines(w) for w in ws)
    return False


def edit_reasons(tool_input: dict) -> list[str]:
    path = tool_input.get("file_path") or tool_input.get("notebook_path") or ""
    if isinstance(path, str) and BASELINE_FILE.search(path):
        return ["an edit under src/performance/baselines/ changes a performance baseline"]
    return []


def reasons(command: str) -> list[str]:
    found = []
    command = command.replace("\\\n", " ")  # a continued line is one command
    # A command handed to a shell (bash -c "cd x && mvn ..."): check what it runs, read whole, before
    # the split below cuts its quoted argument apart.
    whole = words(command)
    for i, w in enumerate(whole[:-2]):
        flag = whole[i + 1]
        if os.path.basename(w) in SHELLS and re.fullmatch(r"-[A-Za-z]*c[A-Za-z]*", flag):  # -c, -lc, -ec
            found += reasons(whole[i + 2])
    if pipes_baselines(command) or any(writes_baselines(words(c)) for c in COMMANDS.split(command)):
        found.append(BASELINE_SHELL_REASON)
    for part in SEPARATORS.split(command):
        ws = words(part)
        if not ws:
            continue
        if writes_baselines(ws):
            found.append(BASELINE_SHELL_REASON)
        for w in ws:
            name, eq, value = w.partition("=")
            if eq and name in JVM_OPTIONS and "-D" in value:
                found.append(f"{name} sets a property, which the JVM passes to Maven")
            if eq and name == "MAVEN_ARGS":
                found.append("MAVEN_ARGS adds to every Maven build")
        name, args = program(ws)
        if name == "deploy.sh" or (name in SHELLS and any(DEPLOY_SCRIPT.search(a) for a in args)):
            # Any word after the shell, not the first alone: bash -x, sh -e and bash -o pipefail come before it
            found.append(DEPLOY_REASON)
        if not any(RUNS_BUILD.search(w) for w in ws):
            continue
        goals = set(ws)
        if any(PUBLISH_GOAL.fullmatch(w) for w in ws) or ("deploy" in goals and any(
                p.lstrip("+?") == "soliscode-publish" for p in profiles(ws))):
            found.append(DEPLOY_REASON)
        for name, value in properties(ws):
            if name in ALWAYS:
                found.append(ALWAYS[name])
            elif name == "skipITs" and "soliscode-iterate" in profiles(ws) and not {
                    "!soliscode-iterate", "-soliscode-iterate"} & set(profiles(ws)):
                pass  # the iteration category runs no integration tests (#43)
            elif name in IN_VERIFY and "verify" in goals:
                found.append(IN_VERIFY[name])
            elif name == "forkCount" and ZERO_FORKS.fullmatch(value):
                found.append("-DforkCount=0 runs the tests without the JaCoCo agent")
        for p in profiles(ws):
            if p[:1] in ("!", "-") and p[1:].lstrip("?") in GATE_PROFILES:
                found.append(f"-P {p} turns off a gate's profile")
        for w in ws:
            if DEMOTE.search(w):
                found.append(f"{DEMOTE.search(w).group(0)} turns an ErrorProne check off or demotes it")
            if BASELINE_GOAL.fullmatch(w):
                found.append(BASELINE_GOAL_REASON)
    return list(dict.fromkeys(found))


def main() -> None:
    try:
        event = json.load(sys.stdin)
    except ValueError:
        sys.exit(0)  # never block on a malformed event
    tool_input = event.get("tool_input") if isinstance(event, dict) else None
    if not isinstance(tool_input, dict):
        sys.exit(0)  # never block on an event it cannot read
    tool_name = event.get("tool_name")
    if isinstance(tool_name, str) and tool_name in EDITS:
        found = edit_reasons(tool_input)
    else:
        command = tool_input.get("command") or ""
        found = reasons(command) if isinstance(command, str) else []
    if not found:
        sys.exit(0)
    reason = ("This call uses what CLAUDE.md says needs the user's approval in this session: "
              + "; ".join(found) + ". Approve it only if you mean to.")
    print(json.dumps({"hookSpecificOutput": {"hookEventName": "PreToolUse",
                                             "permissionDecision": "ask",
                                             "permissionDecisionReason": reason}}))
    sys.exit(0)


if __name__ == "__main__":
    main()
