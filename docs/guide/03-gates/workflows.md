# Workflows

This page helps you fix a finding in a GitHub Actions workflow, a file under `.github/workflows/`.

## What it checks

**From the next release:** the parent's repository has this check. Your library has it once you [copy the script checks](copying-the-checks.md).

GitHub finds a mistake in a workflow only when it runs it. `scripts/checks.sh lint` reads the files before that, with two tools:

- [actionlint](https://github.com/rhysd/actionlint) finds mistakes: an unknown setting, a wrong expression, a problem in a step's shell commands.
- [zizmor](https://docs.zizmor.sh) finds what someone could attack: more permissions than the work needs, or an action whose code can change under you.

The same command reads your [scripts](scripts.md) and [documents](documents.md). It runs in every build your verify script makes, before Maven. The workflow that [publishes your Javadoc](../04-everyday-work.md#publishing-your-javadoc), copied from the parent, passes as it is.

## What a failure looks like

From a trial library's workflow:

```text
checks.sh: actionlint: FAILED (files: 1)
.github/workflows/site.yml:8:9: shellcheck reported issue in this script: SC2086:info:1:6: Double quote to prevent globbing and word splitting [shellcheck]
…
checks.sh: zizmor: FAILED (files: 1)
…
error[unpinned-uses]: unpinned repository reference
 --> .github/workflows/site.yml:7:15
  |
7 |       - uses: actions/checkout@v5
  |               ^^^^^^^^^^^^^^^^^^^ is not pinned to a hash (required by blanket policy)
…
```

## How to fix it

| The finding | The fix |
|-------------|---------|
| `shellcheck reported issue` | Correct the step's commands, as in [Scripts](scripts.md) |
| `unpinned-uses` | Name the action by its commit, with the version in a comment: `uses: actions/checkout@<40-digit commit> # v5.0.0`. A tag such as `v5` can be moved to other code. `git ls-remote https://github.com/actions/checkout v5.0.0` prints the commit |
| `excessive-permissions` | Add `permissions: {}` at the top of the file, and give each job only what it needs |
| `artipacked` | Add `persist-credentials: false` under the checkout step's `with:` |

Each zizmor finding links to a page that explains it. If one is wrong, end the line it points at with `# zizmor: ignore[<name>]` and the reason.

## See also

- [The gates](README.md)
- [script-checks.md](../../design/reference/script-checks.md#4-the-linters): the version and settings of each tool.
