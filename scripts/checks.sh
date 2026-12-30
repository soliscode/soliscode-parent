#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The gates Maven does not run: known vulnerabilities, secrets, and the linting of scripts, documents and workflows
# (docs/design/reference/script-checks.md in soliscode-parent). verify.sh, release.sh and the git hooks call it. A child
# of soliscode-parent copies this file, scripts/checks/ and scripts/tests/test-checks.sh unchanged; .gitleaks.toml,
# osv-scanner.toml and cspell-words.txt, at the root, are the project's own.
#
# There is no option that skips or narrows a check. Anything that keeps one from running fails it.
#
# Usage: scripts/checks.sh lint
#        scripts/checks.sh ready
#        scripts/checks.sh vulnerabilities <bom.json>
#        scripts/checks.sh secrets-staged | secrets-history
#        scripts/checks.sh secrets-push <remote> <local commit> <remote commit>
# Exit: 0 passed, 1 failed or could not run, 3 (vulnerabilities) a vulnerability at High or above.

set -euo pipefail

die() { echo "checks.sh: $*" >&2; exit 1; }

# The linters, pinned with everything they bring by one cut-off time. A new version moves the cut-off with it, and goes
# in script-checks.md, section 4.
CUTOFF=2026-12-30T00:00:00Z
SHELLCHECK=shellcheck-py==0.12.0.1
RUFF=ruff==0.17.8
MYPY=mypy==2.5.0
ACTIONLINT=actionlint-py==1.7.12.25
ZIZMOR=zizmor==1.34.0
CSPELL=cspell@10.7.0
MARKDOWNLINT=markdownlint-cli2@0.25.0
# From Homebrew: at least the versions this was tested with.
OSV_SCANNER_MIN=2.8.1
GITLEAKS_MIN=8.30.1
GIT_MIN=2.41

# Nothing from the environment changes a check.
unset SHELLCHECK_OPTS GITLEAKS_CONFIG GITLEAKS_CONFIG_TOML ZIZMOR_CONFIG MYPYPATH
for name in $(compgen -e); do
    case "$name" in RUFF_* | UV_EXCLUDE_NEWER | UV_OVERRIDE | UV_CONSTRAINT) unset "$name" ;; esac
done
# Nor from git's settings: gitleaks reads what git prints. Colour hides every line from it, log.showRoot=false the first
# commit, and an attribute (-diff, in .gitattributes or a file of the user's) the files it names. These win over the
# clone's own settings; GIT_ATTR_SOURCE, the empty tree, stands in for every .gitattributes, and needs git 2.41.
# Of git's own variables only those that say where the repository is stay: `git -c` reaches a hook in one of the others.
for name in $(compgen -e); do
    case "$name" in
        GIT_DIR | GIT_WORK_TREE | GIT_COMMON_DIR | GIT_INDEX_FILE | GIT_PREFIX | GIT_EXEC_PATH) ;;
        GIT_OBJECT_DIRECTORY | GIT_ALTERNATE_OBJECT_DIRECTORIES | GIT_QUARANTINE_PATH) ;;
        GIT_CONFIG_GLOBAL | GIT_CONFIG_SYSTEM | GIT_CONFIG_NOSYSTEM) ;;
        GIT_*) unset "$name" ;;
    esac
done
settings=(color.ui=false color.diff=false log.showRoot=true format.pretty=medium diff.noprefix=false
    diff.mnemonicPrefix=false core.attributesFile=/dev/null core.bigFileThreshold=512m)
export GIT_CONFIG_COUNT=${#settings[@]} GIT_NO_REPLACE_OBJECTS=1 GIT_ATTR_NOSYSTEM=1
for i in "${!settings[@]}"; do
    export "GIT_CONFIG_KEY_$i=${settings[i]%%=*}" "GIT_CONFIG_VALUE_$i=${settings[i]#*=}"
done

root=$(git rev-parse --show-toplevel)
cd "$root"
conf="$root/scripts/checks"
work=$(mktemp -d "${TMPDIR:-/tmp}/soliscode-checks.XXXXXX")
trap 'rm -rf "$work"' EXIT
export GIT_GRAFT_FILE="$work/no-grafts" # a file that is not there; git warns about any that is

need() { command -v "$1" > /dev/null || die "$1 is not on the PATH. Install it: $2"; }

# Fails unless the version $2 of $1 is at least $3.
at_least() {
    [[ "$2" =~ ^[0-9]+(\.[0-9]+)+$ ]] || die "could not read the version of $1 ('$2')"
    [[ "$(printf '%s\n%s\n' "$3" "$2" | sort -V | head -1)" == "$3" ]] \
        || die "$1 is $2; this needs $3 or later: brew install $1, or brew upgrade $1"
}

# A pinned Python tool: uv <package> [--with <package>] <program> <arguments>. From uv's cache where it is there, so
# that only the first run needs the network.
uv_tool() {
    local package=$1 mode=()
    shift
    local with=()
    if [[ "$1" == --with ]]; then with=(--with "$2"); shift 2; fi
    local launch=(uvx --isolated --no-config --exclude-newer "$CUTOFF" --from "$package" ${with[@]+"${with[@]}"})
    "${launch[@]}" --offline python -c '' > /dev/null 2>&1 && mode=(--offline)
    "${launch[@]}" ${mode[@]+"${mode[@]}"} "$@"
}

# A pinned npm tool: npm_tool <package> <program> <arguments>. npx keys its cache by the package alone, so the cache is
# this script's own, named for the cut-off.
npm_tool() {
    local package=$1 mode=() cache
    shift
    cache="$(cd "$(git rev-parse --git-common-dir)" && pwd)/soliscode/npm-${CUTOFF//:/}"
    mkdir -p "$cache"
    local launch=(env "npm_config_cache=$cache" npm_config_update_notifier=false npx --yes --before="$CUTOFF")
    "${launch[@]}" --offline --package "$package" -- "$1" --version > /dev/null 2>&1 && mode=(--offline)
    "${launch[@]}" ${mode[@]+"${mode[@]}"} --package "$package" -- "$@"
}

# --- lint ------------------------------------------------------------------------------------------------------------

# The project's files, NUL-separated: tracked, and untracked but not ignored, that are still there.
list_files() {
    git ls-files -z --cached --others --exclude-standard > "$work/listed" || die "git could not list the files"
    local path
    while IFS= read -r -d '' path; do
        [[ ! -f "$path" ]] || printf '%s\0' "$path"
    done < "$work/listed" | sort -zu > "$work/files"
    [[ -s "$work/files" ]] || die "git lists no files here"
}

# Sets the array `files` to those of the kind $1.
select_files() {
    local path first
    files=()
    while IFS= read -r -d '' path; do
        case "$1:$path" in
            shell:scripts/*.sh) files+=("$path") ;;
            shell:scripts/*)
                first=""
                IFS= read -r first < "$path" 2> /dev/null || true
                [[ ! "$first" =~ ^#!.*[/\ ](ba)?sh([[:space:]]|$) ]] || files+=("$path") ;;
            python:*.py) files+=("$path") ;;
            docs:docs/*.md) files+=("$path") ;;
            docs:*/*) ;;
            docs:*.md) files+=("$path") ;;
            workflows:.github/workflows/*.yml | workflows:.github/workflows/*.yaml) files+=("$path") ;;
        esac
    done < "$work/files"
}

# A tool's own file that it would merge with, or prefer to, the one named here: markdownlint-cli2's, which it reads from the
# directories of the documents, even a file git ignores. (cspell's are turned off by --no-config-search.)
refuse_stray_settings() {
    local path
    git ls-files -z --cached --others -- ':(glob).markdownlint*' ':(glob)docs/**/.markdownlint*' > "$work/stray" \
        || die "git could not list the files"
    while IFS= read -r -d '' path; do
        case "$path" in
            scripts/checks/*) ;;
            .markdownlint* | */.markdownlint*)
                die "lint: $path would change a linter's settings; they are in scripts/checks/ alone" ;;
        esac
    done < <(cat "$work/files" "$work/stray")
}

run_shellcheck() { uv_tool "$SHELLCHECK" shellcheck --rcfile "$conf/shellcheckrc" "$@"; }
run_ruff_check() { uv_tool "$RUFF" ruff check --no-cache --config "$conf/ruff.toml" "$@"; }
run_ruff_format() { uv_tool "$RUFF" ruff format --check --no-cache --config "$conf/ruff.toml" "$@"; }
# mypy names a script by its file, so two of one name (two check.py) cannot be read in one run. A directory goes in whole, so
# that a script is checked against the module beside it, and one with a name the run already has waits for the next. A name
# imported from another directory is looked for in the run's own files first, then in every directory named here.
run_mypy() {
    local left=("$@") batch later path dir names clash dirs status=0
    while [[ ${#left[@]} -gt 0 ]]; do
        batch=() later=() names=/
        while IFS= read -r dir; do
            clash=false
            for path in "${left[@]}"; do
                [[ "$(dirname "$path")" != "$dir" || "$names" != *"/${path##*/}/"* ]] || clash=true
            done
            for path in "${left[@]}"; do
                [[ "$(dirname "$path")" == "$dir" ]] || continue
                if $clash; then
                    later+=("$path")
                else
                    batch+=("$path")
                    names+="${path##*/}/"
                fi
            done
        done < <(for path in "${left[@]}"; do dirname "$path"; done | sort -u)
        dirs=$(for path in "${batch[@]}" "$@"; do dirname "$path"; done | awk '!seen[$0]++' | paste -sd: -)
        MYPYPATH=$dirs uv_tool "$MYPY" mypy --cache-dir=/dev/null --config-file "$conf/mypy.ini" "${batch[@]}" || status=1
        left=(${later[@]+"${later[@]}"})
    done
    return "$status"
}
run_markdownlint() {
    npm_tool "$MARKDOWNLINT" markdownlint-cli2 --config "$conf/.markdownlint-cli2.jsonc" --no-globs "${@/#/:}"
}
run_cspell() {
    # cspell merges a settings file from the user's home directory (cspell link writes it), so it gets an empty one
    HOME="$work" XDG_CONFIG_HOME="$work" npm_tool "$CSPELL" cspell lint --config "$conf/cspell.json" --no-config-search --no-progress --no-gitignore --show-suggestions "$@"
}
run_actionlint() {
    # actionlint says nothing if it has no ShellCheck: the pinned one is in the same environment, and is named
    uv_tool "$ACTIONLINT" --with "$SHELLCHECK" sh -c \
        'shellcheck=$(command -v shellcheck) || exit 1; exec actionlint -config-file "$0" -shellcheck "$shellcheck" "$@"' \
        "$conf/actionlint.yaml" "$@"
}
run_zizmor() { uv_tool "$ZIZMOR" zizmor --offline --no-config --no-progress "$@"; }

lint() {
    need uvx "brew install uv"
    need npx "brew install node"
    list_files
    refuse_stray_settings
    # name:kind:command; at the same time, each to a log of its own, so that every failure is shown
    local linters=(shellcheck:shell ruff_check:python ruff_format:python mypy:python markdownlint:docs cspell:docs
        actionlint:workflows zizmor:workflows)
    local entry name pids=() counts=() i=0 failed=()
    for entry in "${linters[@]}"; do
        name=${entry%%:*}
        select_files "${entry#*:}"
        counts+=("${#files[@]}")
        if [[ ${#files[@]} -eq 0 ]]; then
            pids+=("")
            continue
        fi
        "run_$name" "${files[@]}" > "$work/$name.log" 2>&1 &
        pids+=("$!")
    done
    for entry in "${linters[@]}"; do
        name=${entry%%:*}
        if [[ -z "${pids[i]}" ]]; then
            echo "checks.sh: $name: no files"
        elif wait "${pids[i]}"; then
            echo "checks.sh: $name: passed (files: ${counts[i]})"
        else
            failed+=("$name")
            echo "checks.sh: $name: FAILED (files: ${counts[i]})" >&2
            cat "$work/$name.log" >&2
        fi
        i=$((i + 1))
    done
    [[ ${#failed[@]} -eq 0 ]] || die "lint: failed: ${failed[*]}"
}

# --- vulnerabilities -------------------------------------------------------------------------------------------------

need_osv_scanner() {
    need osv-scanner "brew install osv-scanner"
    at_least osv-scanner "$(osv-scanner --version 2> /dev/null | sed -n 's/^osv-scanner version: //p')" "$OSV_SCANNER_MIN"
    need python3 "brew install python"
    python3 -I -c 'import sys; sys.exit(sys.version_info < (3, 11))' || die "python3 is older than 3.11"
    [[ -f osv-scanner.toml ]] || die "osv-scanner.toml is missing (script-checks.md, section 5)"
    python3 -I "$conf/osv_report.py" config osv-scanner.toml
}

# Scans the SBOM $1, with the exceptions in $2, and leaves the result in $work/osv.json and its status in `status`.
scan() {
    status=0
    osv-scanner scan source --config "$2" --format json --output-file "$work/osv.json" -L "$1" > "$work/osv.log" 2>&1 \
        || status=$?
    [[ $status -eq 0 || $status -eq 1 ]] || cat "$work/osv.log" >&2
}

ready() {
    need_osv_scanner
    # One package with a known vulnerability (log4j-core 2.14.1): an answer without it is no answer.
    mkdir "$work/known"
    printf '%s' '{"bomFormat":"CycloneDX","specVersion":"1.6","version":1,"components":[{"type":"library",' \
        '"group":"org.apache.logging.log4j","name":"log4j-core","version":"2.14.1",' \
        '"purl":"pkg:maven/org.apache.logging.log4j/log4j-core@2.14.1?type=jar"}]}' > "$work/known/bom.json"
    : > "$work/none.toml"
    scan "$work/known/bom.json" "$work/none.toml"
    if [[ $status -ne 1 ]] || ! grep -q GHSA-jfh8-c2jp-5v3q "$work/osv.json"; then
        die "ready: OSV-Scanner did not find a vulnerability everyone knows (exit $status); is the network there?"
    fi
    echo "checks.sh: ready: OSV-Scanner answers"
}

vulnerabilities() {
    [[ -s "$1" ]] || die "vulnerabilities: there is no $1; Maven's makeAggregateBom writes it"
    need_osv_scanner
    scan "$1" osv-scanner.toml
    python3 -I "$conf/osv_report.py" result "$work/osv.json" "$status" "$1"
}

# --- secrets ---------------------------------------------------------------------------------------------------------

# What each scan needs before it runs git.
need_gitleaks() {
    need gitleaks "brew install gitleaks"
    at_least git "$(git version | sed -nE 's/^git version ([0-9.]*[0-9]).*/\1/p')" "$GIT_MIN"
    GIT_ATTR_SOURCE=$(git hash-object -t tree /dev/null)
    export GIT_ATTR_SOURCE
    # the one file of attributes that nothing stands in for
    ! grep -qE 'diff|binary' "$(git rev-parse --git-path info/attributes)" 2> /dev/null \
        || die "secrets: $(git rev-parse --git-path info/attributes) hides files from git's diff, and so from this scan"
    at_least gitleaks "$(gitleaks version 2> /dev/null)" "$GITLEAKS_MIN"
}

# Runs gitleaks with the settings $1 and the exceptions $2 over the repository $3, the rest its own arguments, and sets
# `scanned` to how many commits it read. Its status is not enough: it is 0 when its own git fails (script-checks.md,
# section 3), so an error it logs fails the check too.
gitleaks_git() {
    local status=0 commits config=$1 ignore=$2 where=$3
    shift 3
    [[ -f "$config" ]] || die ".gitleaks.toml is missing (script-checks.md, section 5)"
    gitleaks git --config "$config" --gitleaks-ignore-path "$ignore" --ignore-gitleaks-allow --redact --verbose --no-banner \
        --no-color "$@" "$where" > "$work/gitleaks.log" 2>&1 || status=$?
    commits=$(sed -nE 's/.* ([0-9]+) commits scanned\..*/\1/p' "$work/gitleaks.log")
    if [[ $status -ne 0 ]] || grep -qE '(^| )(ERR|FTL) ' "$work/gitleaks.log" || [[ -z "$commits" ]]; then
        cat "$work/gitleaks.log" >&2
        die "secrets: gitleaks found a secret, or could not finish (see above). A secret that was committed is to be revoked, not only removed"
    fi
    scanned=$commits
}

# Fails unless the working copy's settings and exceptions, which the scan reads, are those of $1 (HEAD, or nothing for the
# index), which the message calls $2. By their contents: git can be told to say nothing of a change (update-index --skip-worktree).
settings_are() {
    local file here there
    for file in .gitleaks.toml .gitleaksignore; do
        here="" there=""
        [[ ! -e "$file" ]] || here=$(git hash-object --path="$file" "$file")
        there=$(git rev-parse -q --verify "$1:$file") || true
        [[ "$here" == "$there" ]] || die "secrets: $file differs from what is $2; the scan reads the working copy's"
    done
}

secrets_staged() {
    need_gitleaks
    settings_are "" staged
    git diff --staged > /dev/null || die "secrets: git could not read what is staged"
    gitleaks_git .gitleaks.toml . . --staged --pre-commit
    echo "checks.sh: secrets: none in what is staged"
}

# Every commit `git log` lists for the arguments from $4 on; $1 to $3 as gitleaks_git's. A merge commit is read against its
# first parent: git shows no change for one otherwise.
secrets_log() {
    local config=$1 ignore=$2 where=$3 added
    shift 3
    git log -p --diff-merges=first-parent "$@" > "$work/log" || die "secrets: git log $* failed; a commit or a file is missing"
    # A commit that adds no line of text (a deletion, a rename, a binary file) is not one gitleaks counts.
    added=$(grep -aEc '^\+[^+]' "$work/log" || true)
    rm -f "$work/log"
    gitleaks_git "$config" "$ignore" "$where" --log-opts "--diff-merges=first-parent $*"
    [[ "$added" -eq 0 || "$scanned" -gt 0 ]] || die "secrets: gitleaks read no commit of git log $*"
    echo "checks.sh: secrets: none in the commits of git log $*"
}

secrets_history() {
    need_gitleaks
    [[ "$(git rev-parse --is-shallow-repository)" == false ]] \
        || die "secrets: this clone is shallow, so its history is cut short: git fetch --unshallow"
    settings_are HEAD committed
    secrets_log .gitleaks.toml . . --full-history --all
}

# The commits a push sends: those of <local commit> that <remote commit> does not have, or for a new branch every one of
# them, since this clone may remember branches the remote has deleted. The settings and the exceptions are the pushed
# commit's; the git directory is what gitleaks scans, since it would read the working copy's .gitleaksignore there
# whatever it is told.
secrets_push() {
    local remote=$1 tip=$2 old=$3
    need_gitleaks
    [[ "$tip$old" =~ ^[0-9a-f]+$ && ${#tip} -eq ${#old} ]] || die "secrets-push needs two whole commit hashes"
    # gitleaks reads one from the directory it scans too, whatever file it is given
    [[ ! -e "$(git rev-parse --absolute-git-dir)/.gitleaksignore" ]] \
        || die "secrets: a .gitleaksignore is in the git directory; an exception is made in the project's own, and committed"
    git remote get-url "$remote" > /dev/null 2>&1 || die "secrets-push: $remote is no remote here"
    git show "$tip:.gitleaks.toml" > "$work/pushed.toml" 2> /dev/null \
        || die "secrets: the commit pushed has no .gitleaks.toml (script-checks.md, section 5)"
    : > "$work/pushed.ignore"
    ! git cat-file -e "$tip:.gitleaksignore" 2> /dev/null || git show "$tip:.gitleaksignore" > "$work/pushed.ignore"
    local range=("$old..$tip")
    [[ ! "$old" =~ ^0+$ ]] || range=("$tip")
    secrets_log "$work/pushed.toml" "$work/pushed.ignore" "$(git rev-parse --absolute-git-dir)" "${range[@]}"
}

case "${1:-}:$#" in
    lint:1) lint ;;
    ready:1) ready ;;
    vulnerabilities:2) vulnerabilities "$2" ;;
    secrets-staged:1) secrets_staged ;;
    secrets-history:1) secrets_history ;;
    secrets-push:4) secrets_push "$2" "$3" "$4" ;;
    *) die "usage: scripts/checks.sh lint | ready | vulnerabilities <bom.json> | secrets-staged | secrets-history | secrets-push <remote> <local commit> <remote commit>" ;;
esac
