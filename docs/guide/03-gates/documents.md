# Documents

This page helps you fix a finding in a Markdown file: a spelling mistake, or a page laid out wrongly.

## What it checks

**From the next release:** the parent's repository has this check. Your library has it once you [copy the script checks](copying-the-checks.md).

`scripts/checks.sh lint` reads the Markdown files in your library's root and under `docs/`, with two tools:

- [cspell](https://cspell.org) finds words it does not know. British and American spelling both pass. It does not read code, links or addresses.
- [markdownlint](https://github.com/DavidAnson/markdownlint) finds Markdown that some readers show wrongly, such as a heading with no blank line before it. Lines may be any length.

The same command reads your [scripts](scripts.md) and [workflows](workflows.md). It runs in every build your verify script makes, before Maven.

## What a failure looks like

From a trial library:

```text
checks.sh: markdownlint: FAILED (files: 1)
…
README.md:4 error MD022/blanks-around-headings Headings should be surrounded by blank lines [Expected: 1; Actual: 0; Above] [Context: "## Use it"]
checks.sh: cspell: FAILED (files: 1)
README.md:3:3 - Unknown word (libary) Suggestions: [library*, LIBRARY, libra, librae, libran]
CSpell: Files checked: 1, Issues found: 1 in 1 file.
```

Each line starts with the file and the line number.

## How to fix it

**A spelling mistake:** correct it.

**A word that is right:** add it to `cspell-words.txt`, in your library's root, one word on a line. Capitals make no difference. If the word is a name in code, such as a class or a command, put it in backticks in the text instead, and it is not read.

Don't add words to `scripts/checks/words-soliscode.txt`. That list is shared by every SolisCode library, and your next copy of it would lose them.

**A layout finding:** the message says what is missing. The three most common:

| The finding | The fix |
|-------------|---------|
| `MD022`, `MD031`, `MD032` | A blank line before and after a heading, a code block or a list |
| `MD040` | Name the language after the opening backticks; `text` for output |
| `MD034` | Put a link's address in `<…>`, or make it a `[named link](…)` |

If a page needs what a rule refuses, switch the rule off for that line, with the reason beside it: `<!-- markdownlint-disable-line MD038 --> <!-- the space is the point -->`.

## See also

- [The gates](README.md)
- [script-checks.md](../../design/reference/script-checks.md#4-the-linters): the version and settings of each tool.
