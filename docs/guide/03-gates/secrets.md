# Secrets

This page helps you when a commit, a push or a release was refused because of a password, a key or a token.

## What it checks

**From the next release:** the parent's repository has this check. Your library has it once you [copy the script checks](copying-the-checks.md).

[gitleaks](https://github.com/gitleaks/gitleaks) looks for text that has the form of a password, a key or a token. It runs at three points:

| When | What it reads |
|------|---------------|
| You commit | What you are about to commit |
| You push to `main` | Every commit you push |
| You make a release | Every commit in your copy of the repository |

A secret in git stays in its history after you delete the file, and everyone with a copy has it. So the best time to find it is before the commit.

## What a failure looks like

From a file with a GitHub token in it, staged for a commit. The secret itself is never shown:

```text
Finding:     REDACTED
Secret:      REDACTED
RuleID:      github-pat
Entropy:     4.684184
File:        release.properties
Line:        1
Fingerprint: release.properties:github-pat:1
…
checks.sh: secrets: gitleaks found a secret, or could not finish (see above). A secret that was committed is to be revoked, not only removed
```

## How to fix it

**It stopped your commit.** Nothing is in git yet. Take the secret out of the file, and stage it again. Keep the secret in your password manager or keychain, and let your script read it from an environment variable.

**It stopped your push, or a release.** The secret is in a commit:

1. If the commit was ever pushed, **revoke the secret first**, where it was made: on GitHub, for example. Someone may already have it. Nothing you do in git changes that.
2. If the commit was not pushed, take the secret out of the commit that added it, for example with `git commit --amend` when it is the last one, or `git rebase -i` when it is older. A new commit that only deletes the file is not enough.
3. If it was pushed, it stays in the history, and the check stops every release. Ask whoever owns your library to choose: rewrite the history, or, since the secret is now worthless, accept the finding (below).

## It is not a secret

Some text only looks like one. The two files that allow an exception are `.gitleaks.toml` and `.gitleaksignore`, in your library's root. **Ask whoever owns your library** before you change either.

To allow one finding, put its `Fingerprint` line's value in `.gitleaksignore`. A finding in a commit has the commit's 40-digit number and a `:` in front: leave those out, since a merge changes the number. To allow a kind of value, add an entry to `.gitleaks.toml`, as narrow as you can: the file has one already, for the name of the machine in a [performance baseline](../09-glossary.md#baseline). Stage the change with the file it is about: the check refuses a version of either file that is not staged.

A `gitleaks:allow` comment beside the text does nothing here.

## Run it yourself

```bash
scripts/checks.sh secrets-staged
```

```text
checks.sh: secrets: none in what is staged
```

`scripts/checks.sh secrets-history` reads every commit, as a release does.

## See also

- [The gates](README.md)
- [script-checks.md](../../design/reference/script-checks.md#3-secrets): how each scan works, and what it reads.
