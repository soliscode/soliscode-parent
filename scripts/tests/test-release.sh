#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The test of what #51 added to scripts/release/release.sh (docs/design/reference/api-compatibility-and-releases.md,
# section 3): the timestamp, the second build and its command line, that nothing is tagged when its files differ, the
# API baselines the second commit moves, what is left when that commit fails, and that a moved baseline alone does not
# need the performance-* child projects. Against a scratch repository with a bare origin and a stub of mvn. Nothing is
# built. scripts/verify.sh runs it.
#
# Usage: scripts/tests/test-release.sh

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

scratch=$(mktemp -d "${TMPDIR:-/tmp}/test-release.XXXXXX")
scratch=$(cd "$scratch" && pwd -P)
trap 'rm -rf "$scratch"' EXIT

# --- The stub: mvn records where it ran and its arguments, a line each run, and writes the flattened POM; the second
# build, artifact:compare, exits with COMPARE_EXIT. ---
mkdir -p "$scratch/stubs"
cat > "$scratch/stubs/mvn" <<'EOF'
#!/usr/bin/env bash
echo "$(pwd -P)|$*" >> "$MVN_LOG"
for a in "$@"; do [[ "$a" == -Drevision=* ]] && v=${a#-Drevision=}; done
echo "<project xmlns=\"http://maven.apache.org/POM/4.0.0\"><version>$v</version></project>" > .flattened-pom.xml
[[ "$*" != *artifact:compare* ]] || exit "${COMPARE_EXIT:-0}"
EOF
chmod +x "$scratch/stubs/mvn"
# Added in #52: scripts/checks.sh, which writes its command in mvn's log, and fails the one FAIL_CHECK names.
cat > "$scratch/stubs/checks.sh" <<'EOF'
#!/usr/bin/env bash
echo "checks|$*" >> "$MVN_LOG"
[[ "$1" != "${FAIL_CHECK:-}" ]] || exit "${FAIL_STATUS:-1}"
EOF
chmod +x "$scratch/stubs/checks.sh"

modules=(soliscode-architecture soliscode-performance-api soliscode-performance-maven-plugin)
baseline() { git -C "$repo" show "$1:$2/pom.xml" | sed -n 's:.*<soliscode.api.baseline>\(.*\)</soliscode.api.baseline>.*:\1:p'; }

# A repository on main as release.sh wants it, after a release 1.1.0, with a record for HEAD: $repo.
setup() {
    repo="$scratch/$1"
    git init -q -b main "$repo"
    git -C "$repo" config user.email test@example.com
    git -C "$repo" config user.name test
    git -C "$repo" config commit.gpgSign false
    git -C "$repo" config tag.gpgSign false
    git -C "$repo" config core.hooksPath "$repo/.git/hooks"
    mkdir -p "$repo/scripts/release" "$repo/scripts/lib" "$repo/claude-plugin/.claude-plugin" "$repo/.claude-plugin"
    cp "$root/scripts/release/release.sh" "$repo/scripts/release/"
    cp "$root/scripts/lib/records.sh" "$root/scripts/lib/with_lock.py" "$repo/scripts/lib/"
    cp "$scratch/stubs/checks.sh" "$repo/scripts/checks.sh"
    printf '#!/usr/bin/env bash\n' > "$repo/scripts/test-plugin.sh"; chmod +x "$repo/scripts/test-plugin.sh"
    echo '.flattened-pom.xml' > "$repo/.gitignore"
    echo '<project><properties><revision>1.1-SNAPSHOT</revision></properties></project>' > "$repo/pom.xml"
    local m
    for m in "${modules[@]}" soliscode-performance-fixtures; do
        mkdir -p "$repo/$m"
        printf '<project>\n    <soliscode.api.baseline>none</soliscode.api.baseline>\n</project>\n' > "$repo/$m/pom.xml"
    done
    printf '# Releases\n\n## Unreleased\n\n- x\n' > "$repo/RELEASES.md"
    echo '{"name": "soliscode"}' > "$repo/claude-plugin/.claude-plugin/plugin.json"
    echo '{"name": "soliscode-main", "plugins": []}' > "$repo/.claude-plugin/marketplace.json"
    git -C "$repo" add -A
    git -C "$repo" commit -q -m one
    git -C "$repo" tag -a -m 1.1.0 v1.1.0
    echo change > "$repo/notes.txt"
    git -C "$repo" add notes.txt
    # a zone other than UTC, which the timestamp is in
    GIT_COMMITTER_DATE=2026-01-02T03:04:05+02:00 git -C "$repo" commit -q -m two
    git init -q --bare "$repo.git"
    git -C "$repo" remote add origin "$repo.git"
    mkdir -p "$repo/.git/soliscode/verified"
    printf '%s\n' kind=full projects=5 tree=x category=release performance=not-needed \
        > "$repo/.git/soliscode/verified/$(git -C "$repo" rev-parse 'HEAD^{tree}')"
    echo '- A change.' > "$scratch/changes.md"
}
release() {   # prints the output, then the exit status
    local status=0 out
    : > "$scratch/mvn.log"
    out=$(cd "$repo" && env -u MAVEN_OPTS -u MAVEN_ARGS PATH="$scratch/stubs:$PATH" MVN_LOG="$scratch/mvn.log" \
          bash scripts/release/release.sh --changes "$scratch/changes.md" 2>&1) || status=$?
    printf '%s\nexit=%s\n' "$out" "$status"
}

# --- A release: two builds at one timestamp, the second in another directory, and the baselines moved after it. ---
setup good
out=$(release)
check "a release succeeds" holds "$out" $'\nexit=0'
args='-Drevision=1.1.1 -Dproject.build.outputTimestamp=2026-01-02T01:04:05Z'
# Since #52 the script checks around them: the history before anything is built, the dependencies before the tag.
check "the checks and the builds, in order" same "$(sed -e 's/^checks|//' -e "s:^/.*:build:" "$scratch/mvn.log" | tr '\n' ' ')" \
    "secrets-history ready build vulnerabilities target/bom.json build secrets-staged "
grep -v '^checks|' "$scratch/mvn.log" > "$scratch/builds"
check "two builds" same "$(grep -c . "$scratch/builds")" 2
check "the first build" same "$(sed -n 1p "$scratch/builds")" "$repo|-B $args -P it-no-performance,!soliscode-merge,!soliscode-iterate,!mutation clean install -Dcyclonedx.skipNotDeployed=false -Dcyclonedx.skipAttach=true -DincludeTestScope=true -DoutputReactorProjects=false org.cyclonedx:cyclonedx-maven-plugin:makeAggregateBom"
second=$(sed -n 2p "$scratch/builds")
check "the second build" same "${second#*|}" "-B $args -DskipTests -P !soliscode-merge,!soliscode-iterate -pl !soliscode-parent-it -Dcompare.fail=true clean package artifact:compare"
check "the second build ran elsewhere" test "${second%%|*}" != "$repo"
check "its worktree is gone" same "$(git -C "$repo" worktree list | grep -c .)" 1
check "RELEASES.md says how to build it again" holds "$(git -C "$repo" show v1.1.1:RELEASES.md)" "$args"
# Added in #56: markdownlint, one of the script checks, wants a blank line on each side of a heading and of a list.
check "RELEASES.md has a blank line around the Changes heading" holds "$(git -C "$repo" show v1.1.1:RELEASES.md)" \
    $'\n\n### Changes\n\n- A change.'
for m in "${modules[@]}"; do
    check "$m on the tag" same "$(baseline v1.1.1 "$m")" none
    check "$m on main" same "$(baseline main "$m")" 1.1.1
done
check "the fixtures on main" same "$(baseline main soliscode-performance-fixtures)" none
check "a clean working copy" same "$(git -C "$repo" status --porcelain)" ""
check "the tag is pushed" git -C "$repo.git" rev-parse -q --verify refs/tags/v1.1.1 > /dev/null

# --- A moved baseline alone does not need the performance-* child projects (#33); another change to that POM does. ---
needed() { (cd "$repo" && source scripts/lib/records.sh && performance_needed "${1:-HEAD}") > /dev/null; }
not() { ! "$@"; }
check "the moved baselines need no performance run" not needed
moved=$(git -C "$repo" rev-parse HEAD)
sed -i.bak 's/>none</>1.0.0</' "$repo/soliscode-performance-fixtures/pom.xml" && rm "$repo/soliscode-performance-fixtures/pom.xml.bak"
git -C "$repo" commit -q -am fixtures
check "the fixtures' baseline, which no release moves, needs one" needed
git -C "$repo" reset -q --hard "$moved"
sed -i.bak 's/<soliscode.api.baseline>1.1.1/<x>2<\/x>&/' "$repo/soliscode-performance-api/pom.xml" && rm "$repo/soliscode-performance-api/pom.xml.bak"
git -C "$repo" commit -q -am line
check "another change on the baseline's own line needs one" needed
git -C "$repo" reset -q --hard "$moved"
mkdir -p "$repo/soliscode-parent-it/src/it/performance-x"
echo '<project><soliscode.api.baseline>1.0.0</soliscode.api.baseline></project>' > "$repo/soliscode-parent-it/src/it/performance-x/pom.xml"
git -C "$repo" add soliscode-parent-it
git -C "$repo" commit -q -m project
check "a child project's baseline needs one" needed
git -C "$repo" reset -q --hard "$moved"
echo '<!-- another change -->' >> "$repo/soliscode-performance-api/pom.xml"
git -C "$repo" commit -q -am three
check "another change needs one" needed

# --- The second build's files differ: no tag, no commit, nothing left. ---
setup differs
head=$(git -C "$repo" rev-parse HEAD)
# another worktree, out of reach for now, as on a volume that is not mounted
git -C "$repo" worktree add -q --detach "$scratch/away" HEAD
mv "$scratch/away" "$scratch/unmounted"
out=$(COMPARE_EXIT=1 release)
check "a difference stops it" holds "$out" "nothing is tagged"
check "a difference fails it" not holds "$out" $'\nexit=0' 2> /dev/null
check "no tag" not git -C "$repo" rev-parse -q --verify refs/tags/v1.1.1
check "no commit" same "$(git -C "$repo" rev-parse HEAD)" "$head"
check "no change" same "$(git -C "$repo" status --porcelain)" ""
check "no worktree of its own left, and the other one still known" same \
    "$(git -C "$repo" worktree list --porcelain | grep '^worktree ')" "worktree $repo"$'\n'"worktree $scratch/away"

# --- Added in #52: a check that fails. Before the build, nothing is built; the scan after it, nothing is tagged. ---
for row in "secrets-history|0" "ready|0" "vulnerabilities|1" "secrets-staged|2"; do
    name=${row%|*}
    setup "check-$name"
    head=$(git -C "$repo" rev-parse HEAD)
    out=$(FAIL_CHECK=$name release)
    check "$name failing fails it" not holds "$out" $'\nexit=0' 2> /dev/null
    check "$name failing: builds" same "$(grep -vc '^checks|' "$scratch/mvn.log" || true)" "${row#*|}"
    check "$name failing: no tag" not git -C "$repo" rev-parse -q --verify refs/tags/v1.1.1
    check "$name failing: no commit" same "$(git -C "$repo" rev-parse HEAD)" "$head"
    check "$name failing: a clean working copy" same "$(git -C "$repo" status --porcelain)" ""
done

# A finding (3) also leaves the marker, which makes the next merge's verify a full one, and takes back the record; a
# release whose scan passes removes the marker.
setup finding
record="$repo/.git/soliscode/verified/$(git -C "$repo" rev-parse 'HEAD^{tree}')"
marker="$repo/.git/soliscode/vulnerability-found"
cp "$record" "$scratch/record"
out=$(FAIL_CHECK=vulnerabilities FAIL_STATUS=3 release)
check "a finding stops it" holds "$out" "nothing is tagged"
check "a finding: no tag" not git -C "$repo" rev-parse -q --verify refs/tags/v1.1.1
check "a finding leaves the marker" test -e "$marker"
check "a finding takes back the record" not test -e "$record"
cp "$scratch/record" "$record"
check "a release whose scan passes" holds "$(release)" $'\nexit=0'
check "removes the marker" not test -e "$marker"

# --- The last commit fails, as when its hook does: the tag is there, not pushed, and the commit's files are staged. ---
setup hook
printf '#!/usr/bin/env bash\ngrep -q 1.1.1 soliscode-architecture/pom.xml && exit 1\nexit 0\n' > "$repo/.git/hooks/pre-commit"
chmod +x "$repo/.git/hooks/pre-commit"
out=$(release)
check "the failed commit is reported" holds "$out" 'Its files are staged: once the cause is fixed, run git commit -m "Start 1.1-SNAPSHOT after 1.1.1"'
check "the tag is made" git -C "$repo" rev-parse -q --verify refs/tags/v1.1.1 > /dev/null
check "the tag is not pushed" not git -C "$repo.git" rev-parse -q --verify refs/tags/v1.1.1
check "its files are staged" same "$(git -C "$repo" diff --cached --name-only | grep -c .)" 5
check "and nothing else is changed" same "$(git -C "$repo" diff --name-only)" ""

# --- Added in #55: the series, from the root POM's revision, and the last release across series. ---
revision() {   # the POM's revision set to $1, committed, with a record for the new tree
    echo "<project><properties><revision>$1</revision></properties></project>" > "$repo/pom.xml"
    git -C "$repo" commit -q -am "revision $1"
    printf '%s\n' kind=full projects=5 tree=x category=release performance=ran \
        > "$repo/.git/soliscode/verified/$(git -C "$repo" rev-parse 'HEAD^{tree}')"
}
lib() { (cd "$repo" && source scripts/lib/records.sh && "$@" 2>&1) || true; }
setup series
revision 1.2-SNAPSHOT
check "the first of a new series" same "$(lib next_version)" 1.2.0
out=$(release)
check "its release" holds "$out" "released 1.2.0"
check "main stays in it" same "$(git -C "$repo" log -1 --format=%s)" "Start 1.2-SNAPSHOT after 1.2.0"
check "its baselines" same "$(baseline main soliscode-architecture)" 1.2.0
check "the next is a patch" same "$(lib next_version)" 1.2.1
for t in v1.2.9 v1.2.10 v1.0.5 v0.1.19 v1.3.0-rc1; do git -C "$repo" tag "$t"; done
check "numbers in order, not text" same "$(lib next_version)" 1.2.11
check "the last release" same "$(lib last_release_tag)" v1.2.10
check "the one before 1.2.0, in the series before" same "$(lib last_release_tag v1.2.0)" v1.1.0
check "the one before 1.1.0, past the old 1.0 tags" same "$(lib last_release_tag v1.1.0)" v0.1.19
revision 1.3-SNAPSHOT
check "the next minor" same "$(lib next_version)" 1.3.0
revision 2.0-SNAPSHOT
check "a new major" same "$(lib next_version)" 2.0.0
for r in 1.1 1.0 1.4 1.21 2.1 3.0; do
    revision "$r-SNAPSHOT"
    check "the series $r after 1.2.10" holds "$(lib next_version)" "does not follow the last release, v1.2.10"
done
out=$(release)
check "a release that does not follow is refused" holds "$out" "no version to release"
check "with nothing built" same "$(cat "$scratch/mvn.log")" ""
for r in 1.2.11 1.2 01.2-SNAPSHOT '${x}'; do
    revision "$r"
    check "the revision $r" holds "$(lib next_version)" "not one X.Y-SNAPSHOT"
done
pom() { printf '%s\n' "$1" > "$repo/pom.xml"; git -C "$repo" commit -q -am pom; }
pom '<project xmlns="http://maven.apache.org/POM/4.0.0"><!-- <properties><revision>1.1-SNAPSHOT</revision></properties> --><properties>
  <revision>
    1.3-SNAPSHOT
  </revision></properties><profiles><profile><properties><revision>9.9-SNAPSHOT</revision></properties></profile></profiles></project>'
check "the POM's own revision, not a comment's or a profile's" same "$(lib release_series HEAD)" 1.3
pom '<project><properties><revision>1.3-SNAPSHOT</revision><revision>1.4-SNAPSHOT</revision></properties></project>'
check "two revisions" holds "$(lib next_version)" "'1.3-SNAPSHOT and 1.4-SNAPSHOT', not one X.Y-SNAPSHOT"
pom '<project>'
check "a POM that is no XML" not holds "$(lib next_version)" $'\n1.' 2> /dev/null
check "and it fails" not eval '(cd "$repo" && source scripts/lib/records.sh && next_version) > /dev/null 2>&1'

if [[ $failures -gt 0 ]]; then
    echo "test-release.sh: $failures of $ran checks failed" >&2
    exit 1
fi
echo "test-release.sh: all $ran checks passed"
