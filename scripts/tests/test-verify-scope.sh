#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The test of which verify a merge needs (#40; docs/design/reference/build-and-test.md, "What a merge's verify
# runs"): merge_scope on a table of changed paths, the collection of the paths (changed_paths, merge_run) in a scratch
# repository, and record_is_full and record_replaces on records of each kind. scripts/verify.sh runs it, in the scoped
# run and the full one; it sources scope.sh and records.sh, never verify.sh, so it cannot call itself. The tables are
# arrays, not here-documents, as in test-publish-javadoc.sh.
#
# Usage: scripts/tests/test-verify-scope.sh

set -euo pipefail

root=$(git rev-parse --show-toplevel)
# shellcheck source=../lib/scope.sh
source "$root/scripts/lib/scope.sh"
# shellcheck source=../lib/records.sh
source "$root/scripts/lib/records.sh"

failures=0
ran=0
fail() {
    echo "FAIL: $*" >&2
    failures=$((failures + 1))
}

# The changed paths, separated by spaces (none has one), and the run merge_scope must print: scoped, or the start of
# its full answer.
scope_cases=(
    "claude-plugin/hooks/x.py .claude-plugin/marketplace.json .claude/skills/gates/SKILL.md|scoped"
    "claude-plugin/scripts/maven_timings.py|full"
    "scripts/test-plugin.sh scripts/lib/check_plugin_validation.py|scoped"
    "docs/guide/README.md doc-templates/README.md|scoped"
    "README.md CLAUDE.md AGENTS.md RELEASES.md CONTRIBUTING.md CLA.md CLA-SIGNATURES.md|scoped"
    "scripts/publish-javadoc.sh scripts/pages-site.sh scripts/tests/test-x.sh .github/workflows/pages.yml .github/pull_request_template.md|scoped"
    ".gitlab-ci.yml|full .gitlab-ci.yml"
    "scripts/checks/ruff.toml scripts/checks/.markdownlint-cli2.jsonc .gitleaks.toml cspell-words.txt|scoped"
    "scripts/checks/osv_report.py|full scripts/checks/osv_report.py"
    "scripts/checks.sh|full scripts/checks.sh"
    "osv-scanner.toml|full osv-scanner.toml"
    "pom.xml|full pom.xml needs the build"
    ".mvn/jvm.config|full .mvn/jvm.config"
    "soliscode-build-tools/pom.xml|full soliscode-build-tools/pom.xml"
    "soliscode-parent-it/src/it/passing/pom.xml|full soliscode-parent-it"
    "LICENSE.txt|full LICENSE.txt"
    "NOTICE|full NOTICE"
    "licenses/UPL-1.0.txt|full licenses/"
    "scripts/verify.sh|full scripts/verify.sh"
    "scripts/lib/scope.sh|full scripts/lib/scope.sh"
    "scripts/lib/records.sh|full scripts/lib/records.sh"
    "scripts/release/release.sh|full scripts/release"
    "scripts/git-hooks/pre-commit|full scripts/git-hooks"
    "scripts/install-git-hooks.sh|full scripts/install-git-hooks.sh"
    ".gitignore|full .gitignore"
    "soliscode-architecture/README.md|full soliscode-architecture/README.md"
    "something-new.txt|full something-new.txt"
    "docs/a.md pom.xml|full pom.xml"
    "|full no change from main"
)
for row in "${scope_cases[@]}"; do
    paths=${row%%|*} expected=${row#*|}
    ran=$((ran + 1))
    if [[ -z "$paths" ]]; then
        got=$(printf '' | merge_scope)
    else
        # shellcheck disable=SC2086 # the paths are words
        got=$(printf '%s\0' $paths | merge_scope)
    fi
    if [[ "$got" != "$expected"* ]]; then
        fail "merge_scope '$paths': expected '$expected', got '$got'"
    fi
done
# Paths exactly as git -z gives them: one with a space and one with a newline, each on no list, and a document
# whose name has a space.
ran=$((ran + 1))
got=$(printf '%s\0' 'docs/a b.md' | merge_scope)
[[ "$got" == scoped ]] || fail "merge_scope on 'docs/a b.md': expected scoped, got '$got'"
ran=$((ran + 1))
got=$(printf '%s\0' $'odd\nname' | merge_scope)
[[ "$got" == "full odd"* ]] || fail "merge_scope on a path with a newline: expected full, got '$got'"

# The collection, in a scratch repository with a main: an untracked POM, a file moved from docs/ into a module and
# one moved from a module into docs/, a staged-only POM change and a docs-only change; then HEAD at main with a clean tree, and a repository with no main.
scratch=$(mktemp -d "${TMPDIR:-/tmp}/test-verify-scope.XXXXXX")
trap 'rm -rf "$scratch"' EXIT
mkdir -p "$scratch/repo/docs" "$scratch/repo/soliscode-x" "$scratch/no-hooks"
g() { git -C "$scratch/repo" -c user.name=test -c user.email=test@example.com -c commit.gpgsign=false \
    -c core.hooksPath="$scratch/no-hooks" "$@"; }
printf 'a\n' > "$scratch/repo/docs/a.md"
printf '<project/>\n' > "$scratch/repo/pom.xml"
printf 'x\n' > "$scratch/repo/soliscode-x/keep"
g init -q
g symbolic-ref HEAD refs/heads/main
g add -A
g commit -q -m base
g checkout -q -b work
# Each case starts from the branch as committed, with nothing staged or untracked.
reset_work() { g checkout -q -f work; g clean -fdq; }
# The run for the scratch repository's working copy, as verify.sh asks for it.
run_here() { (cd "$scratch/repo" && merge_run "$(working_tree)"); }
collection_cases=(
    "untracked pom|full soliscode-y/pom.xml"
    "moved from docs|full soliscode-x/a.md"
    "moved into docs|full soliscode-x/keep"
    "staged pom|full pom.xml"
    "docs only|scoped"
    "clean main|full no change from main"
    "many paths|full pom.xml needs the build"
)
for row in "${collection_cases[@]}"; do
    name=${row%%|*} expected=${row#*|}
    reset_work
    case "$name" in
        "untracked pom") mkdir -p "$scratch/repo/soliscode-y"; printf '<project/>\n' > "$scratch/repo/soliscode-y/pom.xml" ;;
        "moved from docs") g mv docs/a.md soliscode-x/a.md ;;
        # Only --no-renames names the module's path: as a rename, the move shows as docs/keep alone.
        "moved into docs") g mv soliscode-x/keep docs/keep ;;
        "staged pom") printf '<project><x/></project>\n' > "$scratch/repo/pom.xml"; g add pom.xml ;;
        "docs only") printf 'b\n' > "$scratch/repo/docs/a.md" ;;
        "clean main") g checkout -q main ;;
        # A build path first, then far more than a pipe holds (64 KB): merge_scope must read the rest, or git diff
        # gets SIGPIPE and, under pipefail, merge_run fails with nothing printed.
        "many paths") printf '<project><y/></project>\n' > "$scratch/repo/pom.xml"
            python3 -I -c 'import os, sys
d = os.path.join(sys.argv[1], "soliscode-x", "many")
os.makedirs(d)
for i in range(3000):
    open(os.path.join(d, "a-file-with-a-long-name-to-fill-the-pipe-%04d.txt" % i), "w").close()' "$scratch/repo" ;;
    esac
    ran=$((ran + 1))
    status=0
    got=$(run_here) || status=$?
    [[ "$status" == 0 && "$got" == "$expected"* ]] \
        || fail "merge_run, $name: expected '$expected', got '$got' (exit $status)"
done
ran=$((ran + 1))
reset_work
g branch -q -m main trunk
got=$(run_here)
[[ "$got" == "full no merge base with main" ]] || fail "merge_run with no main: expected full, got '$got'"

# Added in #52: after a vulnerability scan that found something, a branch of documents alone needs the full run too.
ran=$((ran + 1))
g branch -q -m trunk main
reset_work
printf 'b\n' > "$scratch/repo/docs/a.md"
mkdir -p "$scratch/repo/.git/soliscode"
touch "$scratch/repo/.git/soliscode/vulnerability-found"
got=$(run_here)
rm "$scratch/repo/.git/soliscode/vulnerability-found"
[[ "$got" == "full the last vulnerability scan found something"* && "$(run_here)" == scoped ]] \
    || fail "merge_run with the vulnerability marker: expected full, and scoped without it, got '$got'"

# The records: of each kind, and two from before #40, with no kind=.
records=$scratch/records
mkdir -p "$records"
printf '%s\n' kind=full performance=ran > "$records/full-ran"
printf '%s\n' kind=full performance=left-out > "$records/full"
# Added in #43: a full record of each category; one from before #43, with no category=, counts as merge
printf '%s\n' kind=full category=merge performance=left-out > "$records/full-merge"
printf '%s\n' kind=full category=release performance=not-needed > "$records/full-release"
printf '%s\n' kind=scoped paths=3 > "$records/scoped"
printf '%s\n' date=2026-11-20T10:00:00Z commit=abc tree=def projects=76 performance=left-out > "$records/old"
printf '%s\n' date=2026-11-20T10:00:00Z commit=abc tree=def projects=105 performance=ran > "$records/old-ran"
# A record cut short, or empty, as a reader could see one being written: never a full one.
printf '' > "$records/empty"
printf '%s\n' date=2026-11-20T10:00:00Z > "$records/cut"
# record|whether record_is_full holds
full_cases=("full-ran|yes" "full|yes" "full-merge|yes" "full-release|yes" "scoped|no" "old|yes" "old-ran|yes" "missing|no" "empty|no" "cut|no")
for row in "${full_cases[@]}"; do
    record=${row%%|*} expected=${row#*|}
    ran=$((ran + 1))
    record_is_full "$records/$record" && got=yes || got=no
    [[ "$got" == "$expected" ]] || fail "record_is_full $record: expected $expected, got $got"
done
# the record already there|the run's kind|its performance=|its category (#43; empty: merge)|whether the run replaces it
replace_cases=(
    "missing|scoped||yes"
    "scoped|scoped||no"
    "full|scoped||no"
    "old|scoped||no"
    "scoped|full|left-out|yes"
    "full|full|left-out|yes"
    "full-ran|full|left-out|no"
    "full-ran|full|not-needed|no"
    "full-ran|full|ran|yes"
    "old-ran|full|left-out|no"
    "full-release|full|left-out|no"
    "full-release|full|left-out|merge|no"
    "full-release|full|not-needed|release|yes"
    "full-merge|full|not-needed|release|yes"
    "full|full|left-out|merge|yes"
    "full-ran|full|not-needed|release|no"
)
for row in "${replace_cases[@]}"; do
    IFS='|'
    # shellcheck disable=SC2206 # splitting on | is the point; an empty field stays
    fields=($row)
    unset IFS
    if (( ${#fields[@]} == 5 )); then
        category=${fields[3]} expected=${fields[4]}
    else
        category="" expected=${fields[3]}
    fi
    record=${fields[0]} kind=${fields[1]} performance=${fields[2]}
    ran=$((ran + 1))
    record_replaces "$records/$record" "$kind" "$performance" ${category:+"$category"} && got=yes || got=no
    [[ "$got" == "$expected" ]] || fail "record_replaces $record $kind '$performance' '$category': expected $expected, got $got"
done

# Added in #43: the lock verify.sh holds across record_replaces and the write (with_lock.py). Two writers started
# together: the second waits at the lock while the first holds it, and starts only once the first has ended.
lock=$scratch/tree.lock
lock_log=$scratch/lock.log
with_lock() { python3 -I "$root/scripts/lib/with_lock.py" "$@"; }
: > "$lock_log"
with_lock "$lock" bash -c 'echo first-start >> "$1"; sleep 1; echo first-end >> "$1"' _ "$lock_log" &
first=$!
# the second starts only once the first holds the lock (its line is written), not after a fixed wait
for _ in $(seq 1 100); do grep -q first-start "$lock_log" && break; sleep 0.05; done
with_lock "$lock" bash -c 'echo second-start >> "$1"' _ "$lock_log"
wait "$first"
ran=$((ran + 1))
[[ "$(tr '\n' ' ' < "$lock_log")" == "first-start first-end second-start " ]] \
    || fail "with_lock, two writers: the second did not wait for the first: $(tr '\n' ' ' < "$lock_log")"
# A holder killed with kill -9: the next takes the lock at once, with no stale lock left
# (the helper itself, not the function, so that $! is the holder: with_lock.py replaces itself with the command)
python3 -I "$root/scripts/lib/with_lock.py" "$lock" bash -c 'touch "$1"; exec sleep 30' _ "$scratch/held" &
holder=$!
for _ in $(seq 1 100); do [[ -e "$scratch/held" ]] && break; sleep 0.05; done
rm -f "$scratch/held"
kill -9 "$holder"
wait "$holder" 2> /dev/null || true
ran=$((ran + 1))
status=0
with_lock --timeout 2 "$lock" true || status=$?
[[ "$status" == 0 ]] || fail "with_lock after a holder killed with kill -9: exit $status, expected 0"
# Held past the timeout: exit 75, and the command does not run
python3 -I "$root/scripts/lib/with_lock.py" "$lock" bash -c 'touch "$1"; exec sleep 3' _ "$scratch/held" &
holder=$!
for _ in $(seq 1 100); do [[ -e "$scratch/held" ]] && break; sleep 0.05; done
rm -f "$scratch/held"
ran=$((ran + 1))
status=0
with_lock --timeout 1 "$lock" touch "$scratch/should-not-exist" 2> /dev/null || status=$?
[[ "$status" == 75 && ! -e "$scratch/should-not-exist" ]] || fail "with_lock past its timeout: exit $status, expected 75 and no run"
wait "$holder"

expected_count=$(( ${#scope_cases[@]} + 2 + ${#collection_cases[@]} + 2 + ${#full_cases[@]} + ${#replace_cases[@]} + 3 ))
if (( ran != expected_count || ran == 0 )); then
    echo "test-verify-scope.sh: ran $ran of $expected_count cases" >&2
    exit 1
fi
if (( failures > 0 )); then
    echo "test-verify-scope.sh: $failures of $ran failed" >&2
    exit 1
fi
echo "test-verify-scope.sh: all $ran cases passed"
