# Copying the checks

This page helps you add five checks to your library: [known vulnerabilities](vulnerabilities.md), [secrets](secrets.md), [scripts](scripts.md), [documents](documents.md) and [workflows](workflows.md).

**From the next release:** the parent's repository has these checks. Maven does not run them, so your library cannot inherit them. You copy one script, and call it from scripts of your own.

## 1. Install the tools

```bash
brew install uv node osv-scanner gitleaks
```

You also need git 2.41 and Python 3.11, or later (`git --version`, `python3 --version`). The script downloads its other tools itself, at fixed versions, the first time it runs.

## 2. Copy the files

Get the parent's repository at the release your `<parent>` names, beside your library's directory, and copy from it. Put your release in place of `X.Y.Z`:

```bash
git clone --depth 1 --branch vX.Y.Z https://github.com/soliscode/soliscode-parent.git ../soliscode-parent-X.Y.Z
mkdir -p scripts/tests
cp ../soliscode-parent-X.Y.Z/scripts/checks.sh scripts/
cp -R ../soliscode-parent-X.Y.Z/scripts/checks scripts/
cp ../soliscode-parent-X.Y.Z/scripts/tests/test-checks.sh scripts/tests/
```

Don't change these: they are the same in every library. When you move to a later release of the parent, run the block again with that release.

The first time only, start three files that are your library's own, in its root:

```bash
cp ../soliscode-parent-X.Y.Z/.gitleaks.toml ../soliscode-parent-X.Y.Z/osv-scanner.toml .
echo '# Words of this library, one on a line' > cspell-words.txt
```

`.gitleaks.toml` and `osv-scanner.toml` say what the checks accept, so a change to either needs [approval](../07-ground-rules.md). Add words to `cspell-words.txt` as you need them.

Then run the linters, and fix what they find:

```bash
scripts/checks.sh lint
```

`scripts/tests/test-checks.sh` shows that each check still finds what it should. Run it once now, and again each time you copy the files.

## 3. Call it from a verify script

If your library has a script that builds it before a merge, add the four steps to it. If not, make one, `scripts/verify.sh`, and run it instead of the merge build:

```bash
#!/usr/bin/env bash
# The build a branch must pass before a merge.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
scripts/checks.sh lint
scripts/checks.sh ready
mvn -B -P soliscode-merge -Dcyclonedx.skipNotDeployed=false -Dcyclonedx.skipAttach=true \
    -DincludeTestScope=true -DoutputReactorProjects=false \
    clean verify org.cyclonedx:cyclonedx-maven-plugin:makeAggregateBom
scripts/checks.sh vulnerabilities target/bom.json
```

`lint` comes first because it takes seconds. `ready` asks whether the vulnerability check can run, before you wait for a build. Keep all four `-D` settings. Without `-DincludeTestScope=true`, for example, the libraries of your tests are not checked.

## 4. Call it from git hooks

Two hooks look for secrets. If your library has hooks already, add these lines to them, first in `pre-commit`, and leave git's settings as they are. If not, make both. `scripts/git-hooks/pre-commit`:

```bash
#!/usr/bin/env bash
set -euo pipefail
scripts/checks.sh secrets-staged
```

`scripts/git-hooks/pre-push`:

```bash
#!/usr/bin/env bash
# Git passes the remote's name, and one line on standard input for each branch pushed.
set -euo pipefail
while read -r _ local_commit remote_ref remote_commit; do
    [[ "$remote_ref" == refs/heads/main ]] || continue
    [[ ! "$local_commit" =~ ^0+$ ]] || continue # the branch is being deleted
    scripts/checks.sh secrets-push "$1" "$local_commit" "$remote_commit" < /dev/null
done
```

If you made them, make them runnable, and tell git where they are. Everyone who clones your library runs the last line once:

```bash
chmod +x scripts/verify.sh scripts/git-hooks/*
git config core.hooksPath scripts/git-hooks
```

If your default branch is not `main`, change the name in `pre-push`.

Commit all the new files together. Then look through your whole history once, so that an old secret does not stop your next release:

```bash
scripts/checks.sh secrets-history
```

## 5. Call it from your release script

If a script makes your releases, add these to it. If you release by hand, run them yourself at the same points.

1. `scripts/checks.sh ready` and `scripts/checks.sh secrets-history`, before the build.
2. The settings and the goal of step 3, in its Maven command, which must also have `clean`.
3. `scripts/checks.sh vulnerabilities target/bom.json`, after the build and before the tag.
4. `scripts/checks.sh secrets-staged`, before any commit it makes.

The parent's own [release script](../../../scripts/release/release.sh) does this.

## See also

- [The gates](README.md)
- [Moving to a new release](../05-new-release.md)
- [script-checks.md](../../design/reference/script-checks.md#5-the-files-and-what-a-child-copies): the files, and whose each one is.
