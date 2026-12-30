#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The test of how scripts/verify.sh and the pre-commit hook use the script checks (#52;
# docs/design/reference/script-checks.md, sections 1 and 7): what a failed check, a finding and a passing scan leave of
# the records. In scratch repositories, with stubs of mvn, checks.sh and the other tests. Nothing is built or scanned.
#
# Usage: scripts/tests/test-verify.sh

set -euo pipefail

root=$(git rev-parse --show-toplevel)
failures=0
ran=0
check() {   # <name> <command...>: the command succeeds
    ran=$((ran + 1))
    local name=$1; shift
    "$@" || { echo "FAIL: $name" >&2; failures=$((failures + 1)); }
}
holds() { [[ "$1" == *"$2"* ]] || { echo "lacks '$2': $1" >&2; return 1; }; }
same() { [[ "$1" == "$2" ]] || { printf 'got:  %s\nwant: %s\n' "$1" "$2" >&2; return 1; }; }
not() { ! "$@"; }

scratch=$(mktemp -d "${TMPDIR:-/tmp}/test-verify.XXXXXX")
scratch=$(cd "$scratch" && pwd -P)
trap 'rm -rf "$scratch"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_SYSTEM=/dev/null
export GIT_AUTHOR_NAME=test GIT_AUTHOR_EMAIL=test@example.com GIT_COMMITTER_NAME=test GIT_COMMITTER_EMAIL=test@example.com

# mvn: a line in LOG, and what a green build leaves.
mkdir "$scratch/stubs"
cat > "$scratch/stubs/mvn" <<'EOF'
#!/usr/bin/env bash
echo "mvn $*" >> "$LOG"
echo '<project/>' > .flattened-pom.xml
mkdir -p target soliscode-parent-it/target/invoker-reports
echo '<build-job project="one/pom.xml" result="success"/>' > soliscode-parent-it/target/invoker-reports/BUILD-one.xml
EOF
chmod +x "$scratch/stubs/mvn"
# checks.sh: a line in LOG; fails the command FAIL_CHECK names with FAIL_STATUS; runs DURING at `lint`, which stands for
# what another worktree does while this run's tests go on.
cat > "$scratch/checks.sh" <<'EOF'
#!/usr/bin/env bash
echo "checks $1" >> "$LOG"
[[ $# -eq 1 || -z "${ARGS:-}" ]] || echo "$*" >> "$ARGS"
[[ "$1" != lint || -z "${DURING:-}" ]] || bash -c "$DURING"
[[ "$1" != "${FAIL_CHECK:-}" ]] || { echo "what $1 found"; exit "${FAIL_STATUS:-1}"; }
EOF
chmod +x "$scratch/checks.sh"

repo="$scratch/repo"
records="$repo/.git/soliscode"
mkdir -p "$repo/scripts/lib" "$repo/scripts/tests" "$repo/scripts/git-hooks" "$repo/docs" \
    "$repo/.claude/skills/guide/scripts" "$repo/soliscode-parent-it/src/it/one"
git init -q -b main "$repo"
cp "$root/scripts/verify.sh" "$scratch/checks.sh" "$repo/scripts/"
cp "$root/scripts/lib/"*.sh "$root/scripts/lib/with_lock.py" "$repo/scripts/lib/"
cp "$root/scripts/git-hooks/"* "$repo/scripts/git-hooks/"
printf '#!/usr/bin/env bash\n' > "$repo/scripts/test-plugin.sh"
cp "$repo/scripts/test-plugin.sh" "$repo/scripts/tests/test-x.sh"
chmod +x "$repo/scripts/test-plugin.sh" "$repo/scripts/tests/test-x.sh"
: > "$repo/.claude/skills/guide/scripts/check_links.py"
echo '<project/>' | tee "$repo/pom.xml" > "$repo/soliscode-parent-it/src/it/one/pom.xml"
printf 'target/\n.flattened-pom.xml\n' > "$repo/.gitignore"
echo a > "$repo/docs/a.md"
git -C "$repo" add -A
git -C "$repo" commit -q -m one
git -C "$repo" tag v1.1.0
git -C "$repo" checkout -q -b work

verify() {   # prints the output, then the exit status
    local status=0 out
    : > "$scratch/log"
    out=$(cd "$repo" && env -u MAVEN_OPTS -u MAVEN_ARGS PATH="$scratch/stubs:$PATH" LOG="$scratch/log" \
          bash scripts/verify.sh "$@" 2>&1) || status=$?
    printf '%s\nexit=%s\n' "$out" "$status"
}
order() { sed -E 's/^mvn .*(verify).*/mvn/' "$scratch/log" | tr '\n' ' '; }
record() { (cd "$repo" && source scripts/lib/records.sh && echo "$records/verified/$(working_tree)"); }
marked() { [[ -e "$records/vulnerability-found" ]]; }
document() { echo "$1" > "$repo/docs/a.md"; }

# --- What each run calls, in order. ---
document scoped
out=$(verify)
check "a change to a document is scoped" holds "$out" "green (scoped: 1 changed path"
check "a scoped run lints, and scans nothing" same "$(order)" "checks lint "
check "its record" grep -qx kind=scoped "$(record)"
out=$(verify --full)
check "a full run is green" holds "$out" $'\nexit=0'
check "a full run lints, asks the scanner, builds, scans" same "$(order)" "checks lint checks ready mvn checks vulnerabilities "
check "the build writes the SBOM" grep -q 'clean verify .*org.cyclonedx:cyclonedx-maven-plugin:makeAggregateBom$' "$scratch/log"
check "its record, over the scoped one" grep -qx kind=full "$(record)"
out=$(verify --iterate)
check "the iteration category lints alone" same "$(order)" "checks lint mvn "

# --- A check that fails, or cannot run, leaves no record; and an earlier one stays. ---
for row in "lint|checks lint " "ready|checks lint checks ready " "vulnerabilities|checks lint checks ready mvn checks vulnerabilities "; do
    name=${row%%|*}
    document "$name fails"
    out=$(FAIL_CHECK=$name verify --full)
    check "$name failing fails it" holds "$out" $'\nexit=1'
    check "$name failing: where it stops" same "$(order)" "${row#*|}"
    check "$name failing: no record" not test -e "$(record)"
    check "$name failing: no marker" not marked
done
document scoped
out=$(FAIL_CHECK=vulnerabilities verify --full)
check "a scan that could not finish keeps an earlier record" test -e "$(record)"

# --- A finding: the tree's record goes, and a scoped change needs a full run until one passes. ---
out=$(FAIL_CHECK=vulnerabilities FAIL_STATUS=3 verify --full)
check "a finding fails it" holds "$out" "known vulnerability at High or above"
check "a finding takes back the record" not test -e "$(record)"
check "a finding leaves the marker" marked
out=$(FAIL_CHECK=vulnerabilities FAIL_STATUS=1 verify --full)
check "a scan that could not finish keeps the marker" marked
document "after a finding"
out=$(FAIL_CHECK=vulnerabilities FAIL_STATUS=3 verify)
check "a document alone now needs the full run" holds "$out" "full (the last vulnerability scan found something"
check "and it is not green" not test -e "$(record)"
# a scan by hand, of anything, is not a build's
(cd "$repo" && LOG="$scratch/log" scripts/checks.sh vulnerabilities other.json)
check "a scan by hand keeps the marker" marked
out=$(verify)
check "a build whose scan passes is green" holds "$out" $'\nexit=0'
check "and removes the marker" not marked
document "after the fix"
check "then a document is scoped again" holds "$(verify)" "green (scoped"

# --- Another worktree's finding while this run's tests go on: nothing green is written after it. ---
note='source scripts/lib/records.sh; locked note_scan 3 "$(working_tree)"'
document "a race"
out=$(DURING=$note verify)
check "a finding during a scoped run" holds "$out" "a vulnerability scan found something while this ran"
check "a finding during a scoped run: no record" not test -e "$(record)"
(cd "$repo" && source scripts/lib/records.sh && locked note_scan 0 x)
# the finding holds the lock when the record is to be written: the record waits, and then is not
(cd "$repo" && python3 -I scripts/lib/with_lock.py "$records/verified/.lock" bash -c \
    'touch "$1"; sleep 2; source scripts/lib/records.sh; note_scan 3 "$(working_tree)"' _ "$scratch/held") &
while [[ ! -e "$scratch/held" ]]; do sleep 0.1; done
out=$(verify)
wait
check "a finding noted while the record waits" holds "$out" "a vulnerability scan found something while this ran"
check "a finding noted while the record waits: no record" not test -e "$(record)"
# a whole verify, green, while this one's linters run: this one still shows what its own found
out=$(DURING='env -u DURING -u FAIL_CHECK bash scripts/verify.sh > /dev/null 2>&1' FAIL_CHECK=lint verify)
check "a check's output, with another verify beside it" holds "$out" "what lint found"
check "no output of a check is left over" same "$(find "$records" -name 'verify.log.*' | grep -c . || true)" 0
check "no file is left over" same "$(find "$records/verified" -name '.*.[0-9]*' | grep -c . || true)" 0

# --- The pre-commit hook: a failed scan of what is staged leaves no record. ---
run_hook() {   # <hook> <env and its settings...>
    local name=$1
    shift
    (cd "$repo" && PATH="$scratch/stubs:$PATH" LOG="$scratch/log" "$@" "scripts/git-hooks/$name" origin url > /dev/null 2>&1)
}
git -C "$repo" add docs/a.md
staged="$records/pre-commit/$(git -C "$repo" write-tree)"
check "a secret stops the hook" not run_hook pre-commit env FAIL_CHECK=secrets-staged
check "and leaves no record" not test -e "$staged"
check "without one it passes" run_hook pre-commit env
check "and leaves its record" test -e "$staged"

# --- The pre-push hook: the commits sent to main are scanned for secrets, each push with its own hashes. ---
base=$(git -C "$repo" rev-parse HEAD)
git -C "$repo" commit -q -m two
tip=$(git -C "$repo" rev-parse HEAD)
zero=$(printf '0%.0s' {1..40})
push() { run_hook pre-push env ARGS="$scratch/args" "$@" < "$scratch/refs"; }
printf '%s\n' "refs/heads/x $tip refs/heads/x $zero" "refs/heads/work $tip refs/heads/main $base" > "$scratch/refs"
check "a push to main whose scan passes" push
check "it scans what is sent, to main alone" same "$(cat "$scratch/args")" "secrets-push origin $tip $base"
check "a secret stops the push" not push FAIL_CHECK=secrets-push
echo "(delete) $zero refs/heads/main $tip" > "$scratch/refs"; : > "$scratch/args"
check "a deletion passes" push
check "and scans nothing" same "$(cat "$scratch/args")" ""

if [[ $failures -gt 0 ]]; then
    echo "test-verify.sh: $failures of $ran checks failed" >&2
    exit 1
fi
echo "test-verify.sh: all $ran checks passed"
