# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
"""PreToolUse hook: ask the user before a shell command that uses what needs their approval.

CLAUDE.md lists what is never used without the user's approval in the current session: a skip
switch, a property that narrows or lowers a gate, a gate's profile turned off, an ErrorProne option
that demotes a check, a property passed to Maven through the JVM's options, and since #30 the performance
gate's baselines (its `baseline` goal, an edit under src/performance/baselines/, a shell command that writes
there), since #48 the mutation gate's (what skips, narrows or lowers it, and its exclusion files), and
since #50 the bug pattern gate's properties and profile and the dependency analysis's properties, and since #51
the API compatibility gate's, and what leaves out a release's comparison or a deploy's SBOM, and since #52 the files that accept a known
vulnerability or a secret. This hook spots those in a command that runs Maven or the project's scripts, in an edit, or in a command that
writes to a baseline, an exclusion file or one of those, and returns "ask", so that Claude Code's permission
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
    # Added in #48 (the user's decision): the mutation gate
    "mutation.minimum.score": "-Dmutation.minimum.score on the command line lowers the mutation gate",
    "soliscode.mutation.base": "-Dsoliscode.mutation.base changes which lines the mutation gate measures",
    "mutastic.skip": "-Dmutastic.skip skips the mutation gate",
    "mutastic.testsFrom": "a property that narrows or changes the mutation gate",
    "mutastic.jdk": "a property that narrows or changes the mutation gate",
    "mutastic.failOnNew": "a property that narrows or changes the mutation gate",
    "mutastic.suite": "a property that narrows or changes the mutation gate",
    "mutastic.operators": "a property that narrows or changes the mutation gate",
    "mutastic.excludeTests": "a property that narrows or changes the mutation gate",
    # Added in #50 (the user's decision): the dependency analysis, whose other properties are in PREFIXES
    "failOnWarning": "-DfailOnWarning is never used: it would demote the dependency analysis",
    "ignoreNonCompile": "a property that narrows the dependency analysis",
    "ignoreUnusedRuntime": "a property that narrows the dependency analysis",
    # Added in #51 (the user's decision): the API compatibility gate, whose other properties are in PREFIXES, the
    # comparison of a release's two builds, and the SBOM of a deploy
    "soliscode.api.baseline": "-Dsoliscode.api.baseline changes the release the API compatibility gate compares with",
    "soliscode.api.unreleased": "-Dsoliscode.api.unreleased skips the API compatibility gate",
    "compare.fail": "-Dcompare.fail lets a release whose second build differs pass",
    "cyclonedx.skip": "-Dcyclonedx.skip leaves the SBOM out of a deploy",
}
# Properties that need approval by how their name starts, whatever the goal (#50, #51).
PREFIXES = {
    "spotbugs.": "a spotbugs. property skips or narrows the bug pattern gate",
    "mdep.analyze.": "an mdep.analyze. property skips or narrows the dependency analysis",
    "japicmp.": "a japicmp. property skips or narrows the API compatibility gate",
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
# Properties that need approval but with the iteration category, where they are how Mutastic is run while coding (#48).
NOT_ITERATING = {
    "mutastic.threshold": "-Dmutastic.threshold lowers the mutation gate",
    "mutastic.since": "-Dmutastic.since narrows the mutation gate to changed lines",
}
GATE_PROFILES = {
    "error-prone",
    "checkstyle-main",
    "checkstyle-test",
    "coverage",
    "license-main",
    "license-test",
    "architecture",
    "performance",
    "mutation",
    "spotbugs",
    "api-compatibility",
    # Added in #43 (the user's decision): not a gate's, but the integration tests', which -DskipITs also skips
    "soliscode-integration-test",
}
JVM_OPTIONS = ("MAVEN_OPTS", "JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS")
DEMOTE = re.compile(r"-XepAllErrorsAsWarnings|-XepDisableAllChecks|-Xep:[\w.]+:(?:WARN|OFF)\b")
RUNS_BUILD = re.compile(r"(?:^|/)(?:mvn|mvnw|mvnd|mvnDebug|verify\.sh|release\.sh)$")
# Parts of a command checked on their own: lines, lists and pipes, and subshells and command
# substitutions, whose brackets would otherwise stick to the words beside them.
SEPARATORS = re.compile(r"\n|;|&&|\|\||(?<!>)\||\$\(|[()`]")
SHELLS = {"bash", "sh", "zsh", "dash"}
ZERO_FORKS = re.compile(r"0(?:\.0+)?C?")
# The performance gate's baseline goal, by its prefix or full coordinates, with or without a version and an
# execution id (design.md in soliscode-parent, section 12.7).
BASELINE_GOAL = re.compile(
    r"(?:soliscode-performance|com\.soliscode:soliscode-performance-maven-plugin(?::[^:@\s]+)?):baseline(?:@\S*)?"
)
BASELINE_GOAL_REASON = "the baseline goal records, updates, accepts or removes a performance baseline"
# Added in #45 (the user's decision of 2026-12-19): an upload to the Maven Central Portal, by deploy.sh or by a Maven
# build that turns on the profile soliscode-publish and runs deploy (or the publish goal itself). It stops at the
# Portal's validation, but it is outward-facing, and a release on Central can never be changed or deleted.
DEPLOY_SCRIPT = re.compile(r"(?:^|[/<])deploy\.sh$")
PUBLISH_GOAL = re.compile(
    r"(?:central-publishing|org\.sonatype\.central:central-publishing-maven-plugin(?::[^:]+)?):publish(?:@.*)?"
)
DEPLOY_REASON = "it uploads a release to the Maven Central Portal (deploy.sh, or -P soliscode-publish with deploy)"
# A baseline's directory, in any case: macOS's default file system ignores case.
BASELINES = re.compile(r"(?:^|[/*])src/performance/baselines(?:/|$|\*)", re.IGNORECASE)
BASELINE_FILE = re.compile(r"(?:^|/)src/performance/baselines/", re.IGNORECASE)
# Added in #48: the files that leave a test or a mutant out of the mutation gate, and Mutastic's own way to write one. A
# proposal (propose) counts for nothing until a person accepts it, so it passes.
EXCLUSIONS = re.compile(
    r"(?:^|[/=*])(?:mutastic\.(?:ya?ml|\*)|\.mutastic(?:/ignores\.(?:ya?ml|\*)|/?|/\*\S*))$", re.IGNORECASE
)
IGNORE_GOAL = re.compile(r"(?:mutastic|io\.mutastic:mutastic-maven-plugin(?::[^:@\s]+)?):ignore(?:@\S*)?")
IGNORE_REASON = "it leaves a mutant out of the mutation gate, or accepts a proposal to"
EXCLUSION_REASON = (
    "this changes mutastic.yaml or .mutastic/ignores.yaml, which leave tests or mutants out of the mutation gate"
)
# Added in #52 (the user's decision): the files that accept a known vulnerability or a secret. The script checks have no
# flag that skips one.
ACCEPTED = re.compile(r"(?:^|[/=*])(?:osv-scanner\.(?:toml|\*)|\.gitleaks(?:\.toml|ignore|\.\*|\*))$", re.IGNORECASE)
ACCEPTED_REASON = (
    "this changes osv-scanner.toml, .gitleaks.toml or .gitleaksignore, which accept a known vulnerability or a secret"
)
EDITS = {"Edit", "Write", "MultiEdit", "NotebookEdit"}
# The shell's writers of a path they name, and git's, find's and a pipeline's (section 12.7).
WRITERS = {
    "rm",
    "rmdir",
    "mv",
    "cp",
    "ln",
    "tee",
    "touch",
    "truncate",
    "dd",
    "install",
    "rsync",
    "unlink",
    "xargs",
    "parallel",
}
WRAPPERS = {"sudo", "command", "builtin", "exec", "nohup", "time", "nice", "caffeinate", "noglob", "nocorrect"}
# Words that a command may follow at once (#46)
KEYWORDS = {"{", "!", "if", "then", "elif", "else", "while", "until", "do"}
IN_PLACE = {"sed", "perl"}
GIT_WRITERS = {"rm", "mv", "checkout", "restore", "reset", "stash", "clean", "apply"}
FIND_WRITERS = {"-delete", "-exec", "-execdir", "-ok", "-okdir"}
PIPED = {"xargs", "parallel"} | SHELLS
# An unquoted redirection, but not the substitutions <(...) and >(...) (#46)
OPERATOR = re.compile(r"(<<<|<<-|<<|<>|<&|<(?!\()|&>>?|>>?[|&]|>>|>(?!\())[ \t]*")
REDIRECT = re.compile(r">>?\|?&?(.*)$")  # anywhere in a word: x>file, 2>file, &>file, >|file
# Wrappers' options that take an argument, so that it is not read as the program.
WRAPPER_ARGS = {
    "sudo": {"-u", "-g", "-C", "-D", "-h", "-p", "-r", "-t", "-U", "--user", "--group", "--chdir"},
    "env": {"-u", "-C", "-S", "-P", "-a", "--unset", "--chdir", "--split-string", "--argv0"},
    "caffeinate": {"-t", "-w"},
    "exec": {"-a"},
    "timeout": {"-s", "-k", "--signal", "--kill-after"},
    "nice": {"-n", "--adjustment"},
}
# A command's segments, split only where one command ends: a writer's substitutions stay its own words.
COMMANDS = re.compile(r"\n|;|&&|\|\||(?<!>)\|")
BASELINE_SHELL_REASON = "this command writes under src/performance/baselines/, which changes a performance baseline"
# The kinds of file a shell command may not write to without approval, with the reason for each.
PROTECTED = ((BASELINES, BASELINE_SHELL_REASON), (EXCLUSIONS, EXCLUSION_REASON), (ACCEPTED, ACCEPTED_REASON))


def words(part: str) -> list[str]:
    try:
        return shlex.split(part, posix=True)
    except ValueError:  # an open quote: match the words as written, without the quote marks
        return [w.strip("'\"") for w in part.split()]


class Commands:
    """A shell text's simple commands, each as its words, with the shell's quoting kept (#46).

    A separator inside quotes ends nothing, and a substitution, quoted or not, is one piece of the word it stands in,
    while what it runs is a command of its own: X="$(a; b)" c is a, b and c with its prefix. SEPARATORS knows no
    quotes, and leaves '" c' there, whose program cannot be told.

    A redirection is no word, wherever it is attached: what it writes to is read from the first split's words, and
    what it reads stands last, as <file, since a shell may run it. For the same reason a here-document is read as a
    text of its own. A text that ends inside a quote ends there.
    """

    def __init__(self, text: str) -> None:
        self.text = text
        self.at = 0
        self.found: list[list[str]] = []
        self.documents: list[tuple[str, bool]] = []  # here-documents begun on this line: the delimiter, and <<-
        self.endless: set[tuple[str, bool]] = set()  # those already found to have no end, not searched for again
        self.commands("")

    def commands(self, end: str) -> None:
        """Reads commands up to the unquoted end (a substitution's or a subshell's bracket), or the text's end."""
        ws: list[str] = []
        word: str | None = None
        inputs: list[str] = []
        cases = 0  # the case statements open here, whose patterns end in a bracket that closes nothing
        while self.at < len(self.text):
            c = self.text[self.at]
            after = self.text[self.at + 1 : self.at + 2]
            if c in " \t":
                self.at += 1
                ws += [] if word is None else [word]
                word = None
            elif c == "#" and word is None:
                newline = self.text.find("\n", self.at)
                self.at = newline if newline >= 0 else len(self.text)
            elif c in "\n;()" or c == "|" or (c == "&" and after != ">"):
                self.at += 1
                ws += [] if word is None else [word]
                first = next((w for w in ws if w not in KEYWORDS), "")
                cases = max(0, cases + (first == "case") - (first == "esac"))
                self.found.append(ws + inputs)
                ws, word, inputs = [], None, []
                if c == end and not cases:
                    return
                if c == "(":
                    self.commands(")")
                elif c == "\n":
                    self.skip_documents()
            elif operator := OPERATOR.match(self.text, self.at):
                if word is not None and not word.isdigit():  # digits are the redirection's own
                    ws.append(word)
                word = None
                self.at = operator.end()
                target = self.target()
                if operator.group(1) in ("<<", "<<-"):
                    self.documents.append((target, operator.group(1) == "<<-"))
                elif operator.group(1) in ("<", "<>", "<<<"):
                    inputs.append("<" + target)
            else:
                word = (word or "") + self.piece()
        self.found.append(ws + ([] if word is None else [word]) + inputs)

    def target(self) -> str:
        """A redirection's target, read past: what it substitutes is still a command."""
        found = ""
        while self.at < len(self.text) and (
            self.text[self.at] not in " \t\n;()|&<>" or self.text.startswith(("<(", ">("), self.at)
        ):
            found += self.piece()
        return found

    def skip_documents(self) -> None:
        """Reads the here-documents begun on the line before; one that never ends is no here-document (1 << 2)."""
        for delimiter, tabs in self.documents:
            if (delimiter, tabs) in self.endless:
                continue
            indent = r"\t*" if tabs else ""
            close = re.compile(rf"^{indent}{re.escape(delimiter)}(?:\n|\Z)", re.MULTILINE).search(self.text, self.at)
            if close:
                self.found += Commands(self.text[self.at : close.start()]).found
                self.at = close.end()
            else:
                self.endless.add((delimiter, tabs))
        self.documents = []

    def piece(self, quoted: bool = False) -> str:
        """The next piece of a word: a quoted string, an expansion, an escaped character or a plain one."""
        text, start = self.text, self.at
        c, two = text[start], text[start : start + 2]
        self.at += 1
        if c == "\\":
            self.at += 1
            return text[start + 1 : start + 2]
        if two == "$(" or (two in ("<(", ">(") and not quoted):
            self.at += 1
            self.commands(")")
            return "$()"
        if two == "${":
            self.at += 1
            return "${" + self.until("}", quoted) + "}"
        if c == "`":
            inner = re.compile(r"((?:[^`\\]|\\.)*)`?", re.DOTALL).match(text, self.at)
            if inner:
                self.at = inner.end()
                self.found += Commands(re.sub(r"\\([`\\$])", r"\1", inner.group(1))).found
            return "$()"
        if c == '"':
            return self.until('"', True)
        if quoted:
            return c
        if two == "$'":
            string = re.compile(r"((?:[^'\\]|\\.)*)'?", re.DOTALL).match(text, start + 2)
            if string:
                self.at = string.end()
                return string.group(1)
        if two == '$"':
            self.at += 1
            return self.until('"', True)
        if c == "'":
            close = text.find("'", self.at)
            close = close if close >= 0 else len(text)
            self.at = close + 1
            return text[start + 1 : close]
        return c

    def until(self, end: str, quoted: bool) -> str:
        """The pieces up to the closing quote or brace, which is read too."""
        found = ""
        while self.at < len(self.text) and self.text[self.at] != end:
            found += self.piece(quoted)
        self.at += 1
        return found


def commands(command: str) -> list[list[str]]:
    """The commands of the whole text, and of each of its lines, since an apostrophe in a here-document or a message
    would otherwise hide the lines after it."""
    found: list[list[str]] = []
    for text in dict.fromkeys([command, *command.split("\n")]):
        try:
            found += Commands(text).found
        except RecursionError:  # nested past any real command: SEPARATORS' parts are still checked
            continue
    return [ws for ws in found if ws]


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
            value = w[len("--define=") :]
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


def iterating(ws: list[str]) -> bool:
    """Whether a command turns the iteration category on, and not off again."""
    named = set(profiles(ws))
    return "soliscode-iterate" in named and not {"!soliscode-iterate", "-soliscode-iterate"} & named


def names(word: str, paths: re.Pattern[str]) -> bool:
    return bool(paths.search(word))


def program(ws: list[str]) -> tuple[str, list[str]]:
    """The part's program, by its base name, past NAME=value words and wrappers (sudo, env, timeout <n>, and
    their options), and the words after it."""
    wrapper = ""
    duration = False  # whether timeout's own argument is still to come
    i = 0
    while i < len(ws):
        name = os.path.basename(ws[i])
        if re.match(r"[A-Za-z_][A-Za-z0-9_]*(?:\[[^]]*\])?\+?=", ws[i]) or ws[i] in KEYWORDS:
            i += 1
        elif ws[i] == "function":  # and the function's name
            i += 2
        elif wrapper == "env" and re.match(r"[^-=][^=]*=", ws[i]):  # env takes any name
            i += 1
        elif re.fullmatch(r"\d*>>?\|?&?.*|&>>?.*|\d*<.*", ws[i]):  # a leading redirection, checked apart
            i += 2 if re.fullmatch(r"\d*>>?\|?&?|&>>?|\d*(?:<|<<<|<>)", ws[i]) else 1
        elif wrapper and (
            ws[i] in WRAPPER_ARGS.get(wrapper, ()) or (wrapper == "env" and re.fullmatch(r"-[0iv]+[uCSPa]", ws[i]))
        ):
            i += 2
        elif duration and re.fullmatch(r"\$[^/]*", ws[i]):  # an expansion; a number is passed over below
            duration = False
            i += 1
        elif wrapper and re.fullmatch(r"-.*|\d+(?:\.\d+)?[smhd]?", ws[i]):
            i += 1
        elif name in WRAPPERS or name in ("env", "timeout"):
            wrapper = name
            duration = name == "timeout"
            i += 1
        else:
            return name, ws[i + 1 :]
    return "", []


def handed_to_shell(args: list[str]) -> list[str]:
    """The text a shell runs with -c, past its other options (-lc, -o pipefail -c, --norc -c), or nothing."""
    text = False
    i = 0
    while i < len(args) and args[i][:1] in ("-", "+"):
        short = not args[i].startswith("--")
        text = text or (short and args[i][0] == "-" and "c" in args[i])
        i += 2 if (short and args[i][-1] in "oO") or args[i] in ("--rcfile", "--init-file") else 1
    return args[i : i + 1] if text else []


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


def redirects_to(ws: list[str], paths: re.Pattern[str]) -> bool:
    for i, w in enumerate(ws):
        m = REDIRECT.search(w)
        if not m:
            continue
        target = m.group(1) or (ws[i + 1] if i + 1 < len(ws) else "")
        if names(target, paths):
            return True
    return False


def writes(ws: list[str], paths: re.Pattern[str]) -> bool:
    """Whether a part of a command writes to a path of the given kind that it names."""
    return redirects_to(ws, paths) or changes(ws, paths)


def changes(ws: list[str], paths: re.Pattern[str]) -> bool:
    """Whether a part's program is a writer, and one of its words names such a path."""
    if not any(names(w, paths) for w in ws):
        return False
    name, args = program(ws)
    if name in WRITERS:
        return True
    if name in IN_PLACE:
        return any(
            re.fullmatch(r"-[A-Za-z]*i\S*", a) and not a.startswith(("-M", "-I")) or a.startswith("--in-place")
            for a in args
        )
    if name == "git":
        return git_subcommand(args) in GIT_WRITERS
    if name == "find":
        return any(a in FIND_WRITERS for a in args)
    return False


def pipes(command: str, paths: re.Pattern[str]) -> bool:
    """Whether a pipeline hands what a part naming such a path lists to xargs, parallel or a shell."""
    for line in re.split(r"\n|;|&&|\|\|", command):
        named = False
        for part in re.split(r"(?<!>)\|", line):
            ws = words(part)
            if named and program(ws)[0] in PIPED:
                return True
            named = named or any(names(w, paths) for w in ws)
    return False


def edit_reasons(tool_input: dict[str, object]) -> list[str]:
    path = tool_input.get("file_path") or tool_input.get("notebook_path") or ""
    if isinstance(path, str) and BASELINE_FILE.search(path):
        return ["an edit under src/performance/baselines/ changes a performance baseline"]
    if isinstance(path, str) and EXCLUSIONS.search(path):
        return [EXCLUSION_REASON]
    if isinstance(path, str) and ACCEPTED.search(path):
        return [ACCEPTED_REASON]
    return []


def reasons(command: str) -> list[str]:
    found = []
    joined = command.replace("\\\n", "")  # as the shell joins a continued line
    command = command.replace("\\\n", " ")  # a continued line is one command
    # A command handed to a shell (bash -c "cd x && mvn ..."): check what it runs, read whole, before
    # the split below cuts its quoted argument apart.
    split = commands(joined)
    handed = []
    for whole in [words(command), *split]:
        for i, w in enumerate(whole[:-2]):
            if os.path.basename(w) in SHELLS:
                handed += handed_to_shell(whole[i + 1 :])
    for text in dict.fromkeys(handed):
        if len(text) < len(command):  # always so; it keeps the recursion finite
            found += reasons(text)
    for paths, reason in PROTECTED:
        if pipes(command, paths) or any(writes(words(c), paths) for c in COMMANDS.split(command)):
            found.append(reason)
        # Not a redirection, which is seen above whatever comes first, and which a ">" in a quoted message would look like
        if any(changes(ws, paths) for ws in split):
            found.append(reason)
    # Both splits (#46): the one that knows no quotes also reads the commands a quoted text holds
    parts = [words(part) for part in SEPARATORS.split(command)]
    for ws in parts:
        for paths, reason in PROTECTED:
            if writes(ws, paths):
                found.append(reason)
    for ws in parts + split:
        for w in ws:
            name, eq, value = w.partition("=")
            if eq and name in JVM_OPTIONS and "-D" in value:
                found.append(f"{name} sets a property, which the JVM passes to Maven")
            if eq and name == "MAVEN_ARGS":
                found.append("MAVEN_ARGS adds to every Maven build")
        name, args = program(ws)
        if name == "deploy.sh" or (name in SHELLS | {".", "source"} and any(DEPLOY_SCRIPT.search(a) for a in args)):
            # Any word after the shell, not the first alone: bash -x, sh -e and bash -o pipefail come before it
            found.append(DEPLOY_REASON)
        if name == "mutastic" and args[:1] == ["ignore"] and ("--propose" not in args or "--accept" in args):
            found.append(IGNORE_REASON)
        if not any(RUNS_BUILD.search(w) for w in ws):
            continue
        goals = set(ws)
        if any(PUBLISH_GOAL.fullmatch(w) for w in ws) or (
            "deploy" in goals and any(p.lstrip("+?") == "soliscode-publish" for p in profiles(ws))
        ):
            found.append(DEPLOY_REASON)
        for name, value in properties(ws):
            if name in ALWAYS:
                found.append(ALWAYS[name])
            elif any(name.startswith(prefix) for prefix in PREFIXES):
                found.extend(reason for prefix, reason in PREFIXES.items() if name.startswith(prefix))
            elif name in NOT_ITERATING and not iterating(ws):
                found.append(NOT_ITERATING[name])
            elif name == "skipITs" and iterating(ws):
                pass  # the iteration category runs no integration tests (#43)
            elif name in IN_VERIFY and "verify" in goals:
                found.append(IN_VERIFY[name])
            elif name == "forkCount" and ZERO_FORKS.fullmatch(value):
                found.append("-DforkCount=0 runs the tests without the JaCoCo agent")
        for p in profiles(ws):
            if p[:1] in ("!", "-") and p[1:].lstrip("?") in GATE_PROFILES:
                found.append(f"-P {p} turns off a gate's profile")
        for w in ws:
            demoted = DEMOTE.search(w)
            if demoted:
                found.append(f"{demoted.group(0)} turns an ErrorProne check off or demotes it")
            if BASELINE_GOAL.fullmatch(w):
                found.append(BASELINE_GOAL_REASON)
            if IGNORE_GOAL.fullmatch(w):
                given = {n for n, value in properties(ws) if value != "false"}
                if "mutastic.propose" not in given or "mutastic.accept" in given:
                    found.append(IGNORE_REASON)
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
    reason = (
        "This call uses what CLAUDE.md says needs the user's approval in this session: "
        + "; ".join(found)
        + ". Approve it only if you mean to."
    )
    print(
        json.dumps(
            {
                "hookSpecificOutput": {
                    "hookEventName": "PreToolUse",
                    "permissionDecision": "ask",
                    "permissionDecisionReason": reason,
                }
            }
        )
    )
    sys.exit(0)


if __name__ == "__main__":
    main()
