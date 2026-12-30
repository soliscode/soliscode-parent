# Scripts

This page helps you fix a finding in a shell script or a Python file.

## What it checks

**From the next release:** the parent's repository has this check. Your library has it once you [copy the script checks](copying-the-checks.md).

`scripts/checks.sh lint` reads your scripts, your [documents](documents.md) and your [workflows](workflows.md), all in one command. For scripts it runs four tools:

| Tool | Reads | Finds |
|------|-------|-------|
| [ShellCheck](https://www.shellcheck.net) | The shell scripts under `scripts/`, git hooks included | Quoting mistakes, and commands that do something other than they seem to |
| [Ruff](https://docs.astral.sh/ruff/), `check` | Every Python file | Unused imports, undefined names and similar mistakes |
| Ruff, `format` | Every Python file | Code that is not laid out as Ruff lays it out; lines may have 120 characters |
| [mypy](https://mypy-lang.org) | Every Python file | A function without types, and types that do not fit |

It takes a few seconds, and runs in every build your verify script makes, before Maven. The first run downloads the tools. A new file is read before you stage it.

## Run it

```bash
scripts/checks.sh lint
```

When all is well, each tool says how many files it read:

```text
checks.sh: shellcheck: passed (files: 20)
checks.sh: ruff_check: passed (files: 15)
checks.sh: ruff_format: passed (files: 15)
checks.sh: mypy: passed (files: 15)
…
```

## What a failure looks like

From a trial library:

```text
checks.sh: shellcheck: FAILED (files: 2)

In scripts/tag.sh line 4:
git push origin $tag
                ^--^ SC2086 (info): Double quote to prevent globbing and word splitting.

Did you mean:
git push origin "$tag"
…
checks.sh: ruff_check: FAILED (files: 2)
F401 [*] `os` imported but unused
 --> tools/tags.py:1:8
…
checks.sh: mypy: FAILED (files: 2)
tools/tags.py:4: error: Function is missing a type annotation  [no-untyped-def]
Found 1 error in 1 file (checked 2 source files)
…
checks.sh: lint: failed: shellcheck ruff_check mypy markdownlint cspell actionlint zizmor
```

The last line names every tool that failed. One run shows all of their findings, not the first alone.

## How to fix it

- **ShellCheck** shows the corrected line where it can, and links to a page for each code, such as `SC2086`.
- **Ruff, `check`:** most findings name the fix.
- **Ruff, `format`:** let Ruff do it, for the file it names:

  ```bash
  uvx ruff@0.17.8 format --config scripts/checks/ruff.toml tools/tags.py
  ```

  The version is the one that `scripts/checks.sh` names at its top, in `RUFF=`.

- **mypy:** give each function its types: `def name(tag: str) -> str:`.

If a finding is wrong, switch it off on that line, with the reason beside it: `# shellcheck disable=SC2086 # split on purpose` above the line in a shell script, `# noqa: F401` or `# type: ignore[<code>]` at its end in Python. A reviewer reads the reason.

## See also

- [The gates](README.md)
- [Documents](documents.md) and [workflows](workflows.md), which the same command reads.
- [script-checks.md](../../design/reference/script-checks.md#4-the-linters): the version and settings of each tool.
