#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The test of scripts/checks.sh (docs/design/reference/script-checks.md, section 7): each check fails on a finding and
# passes without it, in throwaway repositories, and says so when it cannot run. The linters and gitleaks are the real
# ones; OSV-Scanner is a stub, so that no answer depends on what was published today. A child of soliscode-parent copies
# this file with checks.sh. The groups run at the same time.
#
# Usage: scripts/tests/test-checks.sh

set -euo pipefail

root=$(git rev-parse --show-toplevel)
scratch=$(mktemp -d "${TMPDIR:-/tmp}/test-checks.XXXXXX")
scratch=$(cd "$scratch" && pwd -P)
trap 'rm -rf "$scratch"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_SYSTEM=/dev/null
export GIT_AUTHOR_NAME=test GIT_AUTHOR_EMAIL=test@example.com GIT_COMMITTER_NAME=test GIT_COMMITTER_EMAIL=test@example.com

# A token no one was given, which gitleaks' rule for GitHub's takes for one. Made here, so that no scan of this
# repository finds it.
token="ghp_$(python3 -I -c 'import secrets, string; print("".join(secrets.choice(string.ascii_letters + string.digits) for _ in range(36)))')"

# The project's own npm cache, by the name checks.sh gives it.
cutoff=$(sed -n 's/^CUTOFF=//p' "$root/scripts/checks.sh")
npm_cache="$(cd "$root" && cd "$(git rev-parse --git-common-dir)" && pwd)/soliscode/npm-${cutoff//:/}"
mkdir -p "$npm_cache"

# A repository with the checks and one good file for each linter: $repo.
setup() {
    repo="$scratch/$1"
    mkdir -p "$repo/scripts/checks" "$repo/.github/workflows" "$repo/docs"
    git init -q -b main "$repo"
    # this file too: a child commits it, so the scans must pass on its text
    mkdir "$repo/scripts/tests"
    cp "$root/scripts/checks.sh" "$repo/scripts/"
    cp "$root/scripts/tests/test-checks.sh" "$repo/scripts/tests/"
    cp -R "$root/scripts/checks/." "$repo/scripts/checks/"
    cp "$root/.gitleaks.toml" "$repo/"
    # the project's own files, empty: the test does not depend on what this project accepts
    printf '# none\n' > "$repo/osv-scanner.toml"
    printf '# none\n' > "$repo/cspell-words.txt"
    # an npm cache of its own would fetch the tools again for each repository
    mkdir -p "$repo/.git/soliscode"
    ln -s "$npm_cache" "$repo/.git/soliscode/"
    printf '# Title\n\nSome text.\n' > "$repo/README.md"
    printf 'def main() -> None:\n    print("x")\n' > "$repo/x.py"
    printf '#!/bin/sh\necho x\n' > "$repo/scripts/x"
    printf 'name: x\non: push\npermissions: {}\njobs:\n  a:\n    name: a\n    runs-on: ubuntu-24.04\n    steps:\n      - run: echo x\n' \
        > "$repo/.github/workflows/x.yml"
    git -C "$repo" add -A
    git -C "$repo" commit -q -m start
}
# expect <name> <exit status> <text the output holds> <checks.sh arguments...>, in $repo
expect() {
    local name=$1 want=$2 text=$3 status=0 out
    shift 3
    out=$(cd "$repo" && PATH="${stubs:+$stubs:}$PATH" scripts/checks.sh "$@" 2>&1) || status=$?
    echo x >> "$scratch/ran"
    if [[ $status -ne $want || "$out" != *"$text"* ]]; then
        printf 'FAIL: %s: exit %s, wanted %s with "%s":\n%s\n' "$name" "$status" "$want" "$text" "$out" >&2
        echo x >> "$scratch/failed"
    fi
}
stubs=""
commit() { git -C "$repo" add -A && git -C "$repo" commit -q --allow-empty -m "$1"; }
head_of() { git -C "$repo" rev-parse "$1"; }

# --- lint: the good files pass; then each linter fails on a file that only it faults ---------------------------------

lint_good() {
    setup lint-good
    # two scripts of one name, and one that imports a module beside it
    mkdir "$repo/a" "$repo/b"
    cp "$repo/x.py" "$repo/a/check.py"
    sed 's/def main(/def other(/; s/^\( *\)main()/\1other()/' "$repo/x.py" > "$repo/b/check.py"
    printf 'import check\n\ncheck.other()\n' > "$repo/b/uses.py"
    expect "the good files" 0 "zizmor: passed (files: 1)" lint
    printf 'import check\n\ncheck.main()\n' > "$repo/b/uses.py"
    expect "a function only the other module of the name has" 1 'b/uses.py:3: error: Module has no attribute "main"' lint
    rm -rf "$repo/x.py" "$repo/a" "$repo/b" "$repo/.github" "$repo/scripts/checks/osv_report.py"
    commit "no Python, no workflow"
    expect "a project with no Python" 0 "mypy: no files" lint
}
# <the linter> <file> <its text>: written without being staged, since a new file is checked too
lint_bad() {
    local linter=$1 file=$2 text=$3
    setup "lint-$linter-${file//\//-}"
    printf '%b' "$text" > "$repo/$file"
    expect "$linter on $file" 1 "lint: failed: $linter" lint
}
# What would narrow a linter from beside it: cspell's settings in a document's directory, and the environment.
lint_narrowed() {
    setup lint-narrowed
    mkdir "$repo/docs/a"
    printf '# Title\n\nA mispeled word.\n' > "$repo/docs/a/a.md"
    printf '{"words": ["mispeled"]}\n' > "$repo/docs/a/cspell.json"
    # its one fault is the one the variable would leave out
    printf '#!/bin/sh\necho $1\n' > "$repo/scripts/bad.sh"
    # the file `cspell link` writes, on macOS and elsewhere
    mkdir -p "$scratch/home/Library/Preferences/cspell" "$scratch/home/.config/configstore"
    printf '{"words": ["mispeled"]}\n' | tee "$scratch/home/Library/Preferences/cspell/cspell.json" \
        > "$scratch/home/.config/configstore/cspell.json"
    HOME="$scratch/home" XDG_CONFIG_HOME="$scratch/home/.config" UV_CACHE_DIR=$(uv cache dir) SHELLCHECK_OPTS="-e SC2086" expect "settings of cspell's and ShellCheck's own" 1 "lint: failed: shellcheck cspell" lint
}
lint_other() {
    setup lint-other
    mkdir "$repo/docs/a"
    printf '{"MD001": false}\n' > "$repo/docs/a/.markdownlint.json"
    expect "a stray settings file" 1 "docs/a/.markdownlint.json would change a linter's settings" lint
    printf 'docs/a/\n' > "$repo/.git/info/exclude"
    expect "a stray settings file that git ignores" 1 "docs/a/.markdownlint.json would change a linter's settings" lint
    rm -r "$repo/docs/a"
    # a listing that fails is no empty list
    printf 'x' > "$repo/.git/index"
    expect "a listing that fails" 1 "git could not list the files" lint
    expect "an unknown command" 1 "usage:" nothing
    expect "a skip" 1 "usage:" lint --skip
}
# In soliscode-parent every linter has files, so none passes for want of them. A child may have no Python or no workflow.
lint_here() {
    [[ -d "$root/soliscode-parent-it" ]] || return 0
    repo=$root
    local out linter
    out=$(cd "$root" && scripts/checks.sh lint 2>&1) || true
    for linter in shellcheck ruff_check ruff_format mypy markdownlint cspell actionlint zizmor; do
        echo x >> "$scratch/ran"
        if [[ "$out" != *"checks.sh: $linter: "*"(files: "* || "$out" == *"$linter: no files"* ]]; then
            echo "FAIL: $linter has no files in $root" >&2
            echo x >> "$scratch/failed"
        fi
    done
}

# --- secrets ---------------------------------------------------------------------------------------------------------

secrets_staged() {
    setup staged
    local staged="$repo/config.txt"
    printf 'x = 1\n' > "$staged"; git -C "$repo" add config.txt
    expect "nothing secret staged" 0 "none in what is staged" secrets-staged
    printf 'token = "%s" # gitleaks:allow\n' "$token" > "$staged"; git -C "$repo" add config.txt
    expect "a token staged, with an allow comment" 1 "found a secret" secrets-staged
    # the finding does not show it
    local out
    out=$(cd "$repo" && scripts/checks.sh secrets-staged 2>&1) || true
    echo x >> "$scratch/ran"
    [[ "$out" != *"$token"* ]] || { echo "FAIL: the finding shows the secret" >&2; echo x >> "$scratch/failed"; }
    git -C "$repo" rm -q --cached config.txt; rm "$staged"
    echo '# wider' >> "$repo/.gitleaks.toml"
    expect "settings not staged" 1 "differs from what is staged" secrets-staged
    git -C "$repo" checkout -q .gitleaks.toml
    echo 'x:y:z:1' > "$repo/.gitleaksignore"
    expect "an exception file not staged" 1 ".gitleaksignore differs from what is staged" secrets-staged
    rm "$repo/.gitleaksignore"
    git -C "$repo" update-index --skip-worktree .gitleaks.toml
    echo '# wider' >> "$repo/.gitleaks.toml"
    expect "settings that git keeps quiet about" 1 "differs from what is staged" secrets-staged
    expect "the same, for the history" 1 "differs from what is committed" secrets-history
}
secrets_push() {
    setup push
    git init -q --bare "$repo.git"
    git -C "$repo" remote add origin "$repo.git"
    git -C "$repo" push -q origin main
    local base zero
    base=$(head_of HEAD) zero=$(printf '0%.0s' {1..40})
    printf 'x = 1\n' > "$repo/config.txt"; commit clean
    expect "a clean push" 0 "secrets: none" secrets-push origin "$(head_of HEAD)" "$base"
    # what --no-verify and then an amend leave: nothing staged, and a token in the commit
    printf 'token = "%s"\n' "$token" > "$repo/config.txt"; commit "with --no-verify"
    git -C "$repo" commit -q --amend --no-edit
    expect "amended: nothing staged" 0 "none in what is staged" secrets-staged
    expect "amended: the push finds it" 1 "found a secret" secrets-push origin "$(head_of HEAD)" "$base"
    expect "a new branch" 1 "found a secret" secrets-push origin "$(head_of HEAD)" "$zero"
    # the remote had these commits on a branch it has since deleted, which this clone still remembers
    git -C "$repo" update-ref refs/remotes/origin/gone "$(head_of HEAD)"
    expect "a new branch, with a stale ref of the remote's" 1 "found a secret" secrets-push origin "$(head_of HEAD)" "$zero"
    git -C "$repo" update-ref -d refs/remotes/origin/gone
    # an exception in the working copy that the commit pushed does not have
    printf '[extend]\nuseDefault = true\n[[allowlists]]\nregexes = ["ghp_"]\n' > "$repo/.gitleaks.toml"
    (cd "$repo" && gitleaks git --no-banner --config "$root/.gitleaks.toml" -f json -r "$scratch/found.json" . > /dev/null 2>&1) || true
    python3 -I -c 'import json, sys; print("\n".join(f["Fingerprint"] for f in json.load(open(sys.argv[1]))))' \
        "$scratch/found.json" > "$repo/.gitleaksignore"
    expect "exceptions in the working copy alone" 1 "found a secret" secrets-push origin "$(head_of HEAD)" "$base"
    git -C "$repo" checkout -q .gitleaks.toml
    git -C "$repo" add .gitleaksignore; commit "the exception, committed"
    expect "an exception that is pushed" 0 "secrets: none" secrets-push origin "$(head_of HEAD)" "$base"
    expect "a commit that is not here" 1 "failed" secrets-push origin "$(head_of HEAD)" "${base:0:20}00000000000000000000"
    echo 'x' > "$repo/.git/.gitleaksignore"
    expect "exceptions in the git directory" 1 ".gitleaksignore is in the git directory" secrets-push origin "$(head_of HEAD)" "$base"
    rm "$repo/.git/.gitleaksignore"
    expect "a word for a commit" 1 "whole commit hashes" secrets-push origin HEAD "$base"
}
# git's settings and attributes, which would keep what gitleaks reads from it.
secrets_hidden() {
    setup hidden
    git init -q --bare "$repo.git"
    git -C "$repo" remote add origin "$repo.git"
    local base name setting zero
    base=$(head_of HEAD) zero=$(printf '0%.0s' {1..40})
    printf 'token = "%s"\n' "$token" > "$repo/config.txt"; git -C "$repo" add config.txt
    for setting in color.ui=always color.diff=always diff.noprefix=true diff.mnemonicPrefix=true core.bigFileThreshold=1 \
        format.pretty=oneline "core.attributesFile=$scratch/attributes"; do
        name=${setting%%=*}
        echo '*.txt -diff' > "$scratch/attributes"
        git -C "$repo" config "$name" "${setting#*=}"
        expect "staged, with $setting" 1 "found a secret" secrets-staged
        git -C "$repo" config --unset "$name"
    done
    # as a hook gets them from `git -c <setting> commit`
    echo '*.txt -diff' > "$scratch/attributes"
    for setting in color.diff=always "core.attributesFile=$scratch/attributes"; do
        git -C "$repo" -c "$setting" -c "alias.scan=!scripts/checks.sh secrets-staged" scan > "$scratch/git-c" 2>&1 || true
        echo x >> "$scratch/ran"
        grep -q "found a secret" "$scratch/git-c" || { echo "FAIL: git -c $setting hides a token" >&2; echo x >> "$scratch/failed"; }
    done
    echo '*.txt -diff' > "$repo/.gitattributes"; git -C "$repo" add .gitattributes
    expect "staged, with an attribute" 1 "found a secret" secrets-staged
    commit bad
    expect "history, with an attribute" 1 "found a secret" secrets-history
    expect "push, with an attribute" 1 "found a secret" secrets-push origin "$(head_of HEAD)" "$base"
    git -C "$repo" config color.ui always
    expect "history, coloured" 1 "found a secret" secrets-history
    expect "push, coloured" 1 "found a secret" secrets-push origin "$(head_of HEAD)" "$base"
    git -C "$repo" config --unset color.ui
    # the first commit of all, which log.showRoot=false hides
    git -C "$repo" checkout -q --orphan first; git -C "$repo" commit -q -m first
    git -C "$repo" branch -q -D main
    git -C "$repo" config log.showRoot false
    expect "history, the first commit" 1 "found a secret" secrets-history
    expect "push, the first commit" 1 "found a secret" secrets-push origin "$(head_of HEAD)" "$zero"
    # a graft that cuts the token's commit out of the history
    git -C "$repo" rm -q config.txt; commit removed
    head_of HEAD > "$repo/.git/info/grafts"
    git -C "$repo" config advice.graftFileDeprecated false
    expect "history, with a graft" 1 "found a secret" secrets-history
    printf 'token = "%s"\n' "$token" > "$repo/config.txt"
    git -C "$repo" add config.txt
    echo '*.txt -diff' > "$repo/.git/info/attributes"
    expect "an attribute of the clone's own" 1 "hides files from git's diff" secrets-staged
}
# A gitleaks that fails without saying so in its status, or reads nothing.
secrets_silent() {
    setup silent
    stubs="$scratch/gitleaks-stubs"
    mkdir "$stubs"
    printf '#!/usr/bin/env bash\n[[ "$1" != version ]] || { echo 8.30.1; exit 0; }\nprintf "%%b" "$GITLEAKS_LOG"\n' > "$stubs/gitleaks"
    chmod +x "$stubs/gitleaks"
    export GITLEAKS_LOG='1:00PM INF 1 commits scanned.\n'
    expect "a scan that passes" 0 "secrets: none" secrets-history
    GITLEAKS_LOG='1:00PM ERR failed to scan\n1:00PM INF 1 commits scanned.\n'
    expect "an error it logs" 1 "could not finish" secrets-history
    GITLEAKS_LOG='1:00PM INF 0 commits scanned.\n'
    expect "a history it did not read" 1 "gitleaks read no commit" secrets-history
    GITLEAKS_LOG='1:00PM INF done\n'
    expect "no count" 1 "could not finish" secrets-history
}
secrets_push_text() {
    setup push-text
    git init -q --bare "$repo.git"
    git -C "$repo" remote add origin "$repo.git"
    printf '\000\001' > "$repo/image.bin"; commit binary
    local base
    base=$(head_of HEAD)
    git -C "$repo" rm -q README.md; commit "a deletion"
    expect "a push that only deletes" 0 "secrets: none" secrets-push origin "$(head_of HEAD)" "$base"
    printf '\000\002' > "$repo/image.bin"; commit "a binary change"
    expect "a push of a binary change" 0 "secrets: none" secrets-push origin "$(head_of HEAD)" "$(head_of HEAD~1)"
    # a token added in a merge commit itself
    git -C "$repo" checkout -q -b side; commit side
    git -C "$repo" checkout -q main; commit main
    git -C "$repo" merge -q --no-commit --no-ff side
    printf 'token = "%s"\n' "$token" > "$repo/merged.txt"; commit merge
    expect "a token added in a merge" 1 "found a secret" secrets-push origin "$(head_of HEAD)" "$(head_of HEAD~1)"
    git -C "$repo" rm -q .gitleaks.toml; commit "no settings"
    expect "a pushed commit with no settings" 1 "has no .gitleaks.toml" secrets-push origin "$(head_of HEAD)" "$base"
}
secrets_history() {
    setup history
    expect "a clean history" 0 "secrets: none" secrets-history
    git -C "$repo" checkout -q -b other
    printf 'token = "%s"\n' "$token" > "$repo/config.txt"; commit bad
    git -C "$repo" rm -q config.txt; commit removed
    git -C "$repo" checkout -q main
    expect "a token removed since, on another branch" 1 "found a secret" secrets-history
    git -C "$repo" branch -q -D other
    git clone -q --depth 1 "file://$repo" "$scratch/shallow"
    # a broken history: gitleaks itself exits 0 on it
    local blob
    blob=$(head_of HEAD:README.md)
    rm -f "$repo/.git/objects/${blob:0:2}/${blob:2}"
    expect "a history with a missing file" 1 "a commit or a file is missing" secrets-history
    repo="$scratch/shallow"
    echo x > "$repo/y"; commit y
    expect "a shallow clone" 1 "git fetch --unshallow" secrets-history
}
# The host key of a performance baseline, and what is not one. Each value is random enough for gitleaks' rule.
secrets_host_key() {
    setup host-key
    local dir="$repo/src/performance/baselines" key other
    # in parts, so that no scan takes this file's own text for a secret
    key=$(printf '%s-' arm64 fixture cpu 8c 16g fixture os 1 jdk25 g1)34e5bcf5
    other=$(printf '%s' q7Zk2Lw9 Xc4Vb8Nm 3Rt6Yp1S d5Fg0Hj)
    mkdir -p "$dir"
    printf '{\n  "hostKey": "%s"\n}\n' "$key" > "$dir/a.json"; git -C "$repo" add -A
    expect "a baseline's host key" 0 "none in what is staged" secrets-staged
    printf '{\n  "apiKey": "%s"\n}\n' "$key" > "$dir/a.json"; git -C "$repo" add -A
    expect "another field in a baseline" 1 "found a secret" secrets-staged
    printf '{\n  "hostKey": "%s"\n}\n' "$other" > "$dir/a.json"; git -C "$repo" add -A
    expect "a host key that is none" 1 "found a secret" secrets-staged
    rm "$dir/a.json"; printf '{\n  "hostKey": "%s"\n}\n' "$key" > "$repo/b.json"; git -C "$repo" add -A
    expect "a host key elsewhere" 1 "found a secret" secrets-staged
}

# --- vulnerabilities: the stub of OSV-Scanner writes OSV_RESULT and exits with OSV_EXIT --------------------------------

vulnerabilities() {
    setup vulnerabilities
    stubs="$scratch/stubs"
    mkdir -p "$stubs"
    cat > "$stubs/osv-scanner" <<'EOF'
#!/usr/bin/env bash
[[ "$1" != --version ]] || { echo "osv-scanner version: ${OSV_VERSION:-2.8.1}"; exit 0; }
[[ "$1 $2" == "scan source" ]] || exit 99
while [[ $# -gt 0 ]]; do
    case "$1" in
        --output-file) printf '%s' "$OSV_RESULT" > "$2" ;;
        --config) config=$2 ;;
        -L) bom=$2 ;;
    esac
    shift
done
# the SBOM and the exceptions asked for, or ready's own
[[ "${config##*/}:${bom##*/}" == osv-scanner.toml:bom.json || "${config##*/}:$bom" == none.toml:*/known/bom.json ]] || exit 99
exit "$OSV_EXIT"
EOF
    chmod +x "$stubs/osv-scanner"
    echo '{"components": [{}, {}]}' > "$repo/bom.json"
    # <score or empty> <the advisory's rating, JSON>
    finding() {
        printf '{"results":[{"packages":[{"package":{"name":"g:a","version":"1"},"vulnerabilities":[{"id":"GHSA-1","database_specific":{"severity":%s}}],"groups":[{"ids":["GHSA-1"],"max_severity":"%s"}]}]}]}' "$2" "$1"
    }
    export OSV_EXIT=1 OSV_RESULT
    # name|score|rating|exit|text
    local row name score rating want text
    for row in 'Critical|9.8|"CRITICAL"|3|FAILS: g:a 1: GHSA-1 (score 9.8)' 'the lowest High|7.0|"HIGH"|3|FAILS' \
        'the highest Medium|6.9|"MODERATE"|0|below High: g:a 1' 'no score and no rating|| null|3|FAILS' \
        'no score, rated High||"HIGH"|3|FAILS' 'no score, rated Moderate||"MODERATE"|0|below High'; do
        IFS='|' read -r name score rating want text <<< "$row"
        OSV_RESULT=$(finding "$score" "$rating")
        expect "$name" "$want" "$text" vulnerabilities bom.json
    done
    OSV_EXIT=0
    expect "a finding that the status denies" 1 "exited 0, but its result has 1" vulnerabilities bom.json
    OSV_RESULT='{"results":[]}'
    expect "nothing found" 0 "none at High or above (0 below), in 2 libraries" vulnerabilities bom.json
    OSV_EXIT=1
    expect "a status that the result denies" 1 "exited 1, but its result has 0" vulnerabilities bom.json
    OSV_RESULT='{"findings":[]}'
    expect "another format" 1 "could not be read" vulnerabilities bom.json
    OSV_EXIT=127 OSV_RESULT=''
    expect "no network" 1 "it could not finish" vulnerabilities bom.json
    expect "ready, with no network" 1 "is the network there?" ready
    OSV_EXIT=128
    expect "no packages" 1 "it read no packages" vulnerabilities bom.json
    expect "no SBOM" 1 "there is no other.json" vulnerabilities other.json
    OSV_VERSION=2.8.0 expect "an old scanner" 1 "this needs 2.8.1 or later" vulnerabilities bom.json
    # the exceptions
    OSV_EXIT=0 OSV_RESULT='{"results":[]}'
    printf '[[IgnoredVulns]]\nid = "GHSA-1"\nreason = "not reached"\neffectiveUntil = 2027-01-31\n' > "$repo/osv-scanner.toml"
    expect "an accepted finding" 0 "accepted: GHSA-1, until 2027-01-31: not reached" vulnerabilities bom.json
    printf '[[IgnoredVulns]]\nid = "GHSA-1"\n' > "$repo/osv-scanner.toml"
    expect "an exception with no reason" 1 "has no reason" vulnerabilities bom.json
    printf '[[PackageOverrides]]\necosystem = "Maven"\nvulnerability.ignore = true\nreason = "x"\n' > "$repo/osv-scanner.toml"
    expect "a whole ecosystem" 1 "only [[IgnoredVulns]] is allowed" vulnerabilities bom.json
    printf '[[PackageOverrides]]\nname = "g:a"\nignore = true\nreason = "x"\n' > "$repo/osv-scanner.toml"
    expect "a whole package" 1 "only [[IgnoredVulns]] is allowed" vulnerabilities bom.json
    printf '[[IgnoredVulns]\n' > "$repo/osv-scanner.toml"
    expect "a broken exception file" 1 "could not be read" vulnerabilities bom.json
    rm "$repo/osv-scanner.toml"
    expect "no exception file" 1 "osv-scanner.toml is missing" vulnerabilities bom.json
}

# Fetch what is not in the caches yet once, before the groups run at the same time; on a small repository, not this one.
setup warm
(cd "$repo" && scripts/checks.sh lint > /dev/null 2>&1) || true
: > "$scratch/ran"
: > "$scratch/failed"
: > "$scratch/done"
workflow='name: x\non: push\npermissions: {}\njobs:\n  a:\n    name: a\n    runs-on: ubuntu-24.04\n    steps:\n      - run: '
groups=(lint_good lint_other lint_narrowed lint_here secrets_staged secrets_push secrets_hidden secrets_silent secrets_push_text secrets_history secrets_host_key
    vulnerabilities)
started=0
pids=()
# In the background, with a line in done at its end, since `wait` tells the status of the last alone.
start() { started=$((started + 1)); { "$@"; echo x >> "$scratch/done"; } & pids+=("$!"); }
for group in "${groups[@]}"; do start "$group"; done
start lint_bad shellcheck scripts/bad.sh '#!/bin/sh\necho $x\n'
start lint_bad shellcheck scripts/bad-hook '#!/usr/bin/env bash\necho $x\n'
start lint_bad ruff_check bad.py 'import os\n'
start lint_bad ruff_format bad.py 'x = {  }\n'
wait "${pids[@]}" || true
start lint_bad mypy bad.py 'def f(x):  # type: ignore[no-redef]\n    return x\n'
start lint_bad markdownlint docs/bad.md '# Title\n\n### Skipped a level\n'
start lint_bad cspell docs/bad.md '# Title\n\nA mispeled word.\n'
# its only fault is one ShellCheck finds in a step, which actionlint says nothing about if it has no ShellCheck
start lint_bad actionlint .github/workflows/bad.yml "$workflow"'echo $HOME\n'
start lint_bad zizmor .github/workflows/bad.yml "${workflow/permissions: \{\}\\n/}"'echo x\n'
wait "${pids[@]}" || true

ran=$(grep -c . "$scratch/ran" || true)
failed=$(grep -c . "$scratch/failed" || true)
finished=$(grep -c . "$scratch/done" || true)
if [[ "$failed" -gt 0 || "$finished" -ne "$started" ]]; then
    echo "test-checks.sh: $failed of $ran checks failed; $finished of $started groups ran to their end" >&2
    exit 1
fi
echo "test-checks.sh: all $ran checks passed"
