"""PreToolUse hook: ask the user before a shell command that uses what needs their approval.

CLAUDE.md lists what is never used without the user's approval in the current session: a skip
switch, a property that narrows or lowers a gate, a gate's profile turned off, an ErrorProne option
that demotes a check, a property passed to Maven through the JVM's options. This hook spots those in a
command that runs Maven or the project's scripts and returns "ask", so that Claude Code's permission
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
    "jacoco.skip": "-Djacoco.skip in a full verify leaves the coverage check nothing to check",
    "jacoco.check.skip": "a full verify never passes -Djacoco.check.skip",
}
GATE_PROFILES = {
    "error-prone", "checkstyle-main", "checkstyle-test", "coverage", "license-main", "license-test", "architecture",
}
JVM_OPTIONS = ("MAVEN_OPTS", "JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS")
DEMOTE = re.compile(r"-XepAllErrorsAsWarnings|-XepDisableAllChecks|-Xep:[\w.]+:(?:WARN|OFF)\b")
RUNS_BUILD = re.compile(r"(?:^|/)(?:mvn|mvnw|mvnd|mvnDebug|verify\.sh|release\.sh)$")
# Parts of a command checked on their own: lines, lists and pipes, and subshells and command
# substitutions, whose brackets would otherwise stick to the words beside them.
SEPARATORS = re.compile(r"\n|;|&&|\|\||\||\$\(|[()`]")
SHELLS = {"bash", "sh", "zsh"}
ZERO_FORKS = re.compile(r"0(?:\.0+)?C?")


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
    for part in SEPARATORS.split(command):
        ws = words(part)
        if not ws:
            continue
        for w in ws:
            name, eq, value = w.partition("=")
            if eq and name in JVM_OPTIONS and "-D" in value:
                found.append(f"{name} sets a property, which the JVM passes to Maven")
            if eq and name == "MAVEN_ARGS":
                found.append("MAVEN_ARGS adds to every Maven build")
        if not any(RUNS_BUILD.search(w) for w in ws):
            continue
        goals = set(ws)
        for name, value in properties(ws):
            if name in ALWAYS:
                found.append(ALWAYS[name])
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
    return list(dict.fromkeys(found))


def main() -> None:
    try:
        event = json.load(sys.stdin)
    except ValueError:
        sys.exit(0)  # never block on a malformed event
    command = (event.get("tool_input") or {}).get("command") or ""
    found = reasons(command)
    if not found:
        sys.exit(0)
    reason = ("This command uses what CLAUDE.md says needs the user's approval in this session: "
              + "; ".join(found) + ". Approve it only if you mean to.")
    print(json.dumps({"hookSpecificOutput": {"hookEventName": "PreToolUse",
                                             "permissionDecision": "ask",
                                             "permissionDecisionReason": reason}}))
    sys.exit(0)


if __name__ == "__main__":
    main()
