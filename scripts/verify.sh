#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The verify, and the record of it that a merge and release.sh need (docs/design/reference/build-and-test.md, "What a
# merge's verify runs" and "The record of a green build"). The Claude Code plugin's tests run first
# (scripts/test-plugin.sh), then every test under scripts/tests/ and the user guide's link check, so the record stands
# for them too. Since #40 a merge's verify is scoped by the paths the branch changed (lib/scope.sh): where none needs
# the build, those tests are the whole run, recorded kind=scoped; otherwise, and always with --full or --release, the
# full verify from clean follows, recorded kind=full, the only kind release.sh accepts. Since #33, a merge's full
# verify leaves out the performance gate's own child projects (performance-*), and --release runs them when the
# performance gate's code changed since the last release (docs/design/performance/design.md, section 12.8; records.sh).
# Since #43 the runs are the categories of docs/design/reference/categories.md: --iterate the iteration category (the
# same tests, then mvn -P soliscode-iterate verify, the child project passing alone or those SOLISCODE_INVOKER_TEST
# names, and no record), a merge's full run the pre-merge one (-P soliscode-merge, recorded category=merge), and
# --release the pre-release one, the full suite (recorded category=release).
#
# Usage: scripts/verify.sh [--iterate | --full | --release]

set -euo pipefail

die() { echo "verify.sh: $*" >&2; exit 1; }

release=false
full=false
iterate=false
if [[ $# -eq 1 && "$1" == "--iterate" ]]; then
    iterate=true
elif [[ $# -eq 1 && "$1" == "--release" ]]; then
    release=true
elif [[ $# -eq 1 && "$1" == "--full" ]]; then
    full=true
elif [[ $# -ne 0 ]]; then
    die "takes one option at most, --iterate, --full or --release: the record must stand for the run. Usage: scripts/verify.sh [--iterate | --full | --release]"
fi
[[ -z "${MAVEN_ARGS:-}" ]] || die "MAVEN_ARGS is set ('$MAVEN_ARGS'); Maven would add it to the build. Unset it."
for var in MAVEN_OPTS JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS; do
    [[ "${!var:-}" != *-D* ]] || die "$var sets a property ('${!var}'), which the JVM passes to Maven and could change the build. Unset it."
done

root=$(git rev-parse --show-toplevel)
cd "$root"
# shellcheck source=lib/records.sh
source "$root/scripts/lib/records.sh"
# shellcheck source=lib/scope.sh
source "$root/scripts/lib/scope.sh"

records=$(records_dir)
mkdir -p "$records/verified"
log="$records/verify.log"

tree=$(working_tree)
commit=$(git rev-parse HEAD)

# The run: from the paths changed between main and this tree, the same snapshot the record is keyed by (#40).
if [[ "$iterate" == true ]]; then
    kind=iterate run_why="--iterate"
elif [[ "$release" == true ]]; then
    kind=full run_why="--release"
elif [[ "$full" == true ]]; then
    kind=full run_why="--full"
else
    choice=$(merge_run "$tree")
    if [[ "$choice" == scoped ]]; then
        kind=scoped run_why="no changed path needs the build"
    else
        kind=full run_why=${choice#full }
    fi
fi

# The performance gate's own child projects: left out of a merge's verify; in a release's, run where the
# performance gate's code changed since the last tag (performance_needed in records.sh; release.sh applies it too).
# Since #43, a merge's full run is the pre-merge category, whose profile soliscode-parent-it leaves them out under too,
# and a release's is the full suite, with every child project, or -P it-no-performance where they are not needed.
# Each turns off the lighter categories it is not, so that a profile the Maven settings turn on cannot run a lighter
# build under this run's record (found by Codex's code review).
if [[ "$release" == false ]]; then
    performance=left-out
    why="a merge's verify"
    category=merge
    profile=(-P 'soliscode-merge,!soliscode-iterate')
elif since=$(performance_needed "$tree"); then
    performance=ran
    why="the performance gate's code changed since $since"
    category=release
    profile=(-P '!soliscode-merge,!soliscode-iterate')
else
    performance=not-needed
    why="no change to the performance gate's code since $since"
    category=release
    profile=(-P 'it-no-performance,!soliscode-merge,!soliscode-iterate')
fi
if [[ "$kind" == iterate ]]; then
    invoker=()
    [[ -z "${SOLISCODE_INVOKER_TEST:-}" ]] || invoker=("-Dinvoker.test=$SOLISCODE_INVOKER_TEST")
    echo "verify.sh: the run: the iteration category (--iterate): the plugin's tests, the scripts' tests, the guide's link check, then mvn -B -P soliscode-iterate ${invoker[*]+${invoker[*]} }verify, for tree $tree (HEAD $commit); nothing is recorded; log in $log"
elif [[ "$kind" == scoped ]]; then
    echo "verify.sh: the run: scoped ($run_why): the plugin's tests, the scripts' tests and the guide's link check, no Maven, for tree $tree (HEAD $commit); log in $log"
else
    echo "verify.sh: the run: full ($run_why): the plugin's tests, the scripts' tests, the guide's link check, then mvn -B ${profile[*]+${profile[*]} }clean verify, for tree $tree (HEAD $commit); the performance-* child projects: $performance ($why); log in $log"
fi

if ! "$root/scripts/test-plugin.sh" > "$log" 2>&1; then
    cat "$log" >&2
    die "the plugin's tests failed; nothing recorded. Log: $log"
fi
# The scripts' own tests (the publish script's since #34, the scope's since #40), before Maven.
for test in "$root"/scripts/tests/test-*.sh; do
    if ! "$test" >> "$log" 2>&1; then
        cat "$log" >&2
        die "$(basename "$test") failed; nothing recorded. Log: $log"
    fi
done
if ! python3 -I "$root/.claude/skills/guide/scripts/check_links.py" "$root/docs/guide" >> "$log" 2>&1; then
    cat "$log" >&2
    die "the user guide has a broken link; nothing recorded. Log: $log"
fi

# Added in #43: the iteration category builds without clean, records nothing, and checks only Maven's status: the
# invoker fails the build on a child project that did not behave as expected.
if [[ "$kind" == iterate ]]; then
    # failIfNoProjects: a SOLISCODE_INVOKER_TEST that names no child project fails, instead of running none
    if ! mvn -B -P soliscode-iterate -Dinvoker.failIfNoProjects=true ${invoker[@]+"${invoker[@]}"} verify >> "$log" 2>&1; then
        grep -E '\[ERROR\]|The build exited|FAILED' "$log" | head -30 >&2 || true
        die "the iteration category failed. Log: $log"
    fi
    echo "verify.sh: green (the iteration category). Nothing recorded: a merge needs scripts/verify.sh, a release scripts/verify.sh --release."
    exit 0
fi

if [[ "$kind" == scoped ]]; then
    after=$(working_tree)
    [[ "$after" == "$tree" ]] || die "the working copy changed while the tests ran ($tree, now $after); nothing recorded"
    paths=$(changed_paths "$tree" | tr -cd '\0' | wc -c | tr -d ' ')
    noun="changed paths"
    [[ "$paths" != 1 ]] || noun="changed path"
    # A scoped run replaces no record (records.sh, record_replaces). It writes its record whole to a file of its own,
    # then links it into place, which is atomic and fails where a record exists: a full run of the same tree from
    # another worktree is never overwritten, and no reader ever sees a record cut short.
    staged="$records/verified/.$tree.$$"
    cat > "$staged" <<EOF
kind=scoped
date=$(date -u +%Y-%m-%dT%H:%M:%SZ)
commit=$commit
tree=$tree
paths=$paths
EOF
    if ! ln "$staged" "$records/verified/$tree" 2> /dev/null; then
        rm -f "$staged"
        [[ -f "$records/verified/$tree" ]] || die "could not write the record for tree $tree in $records/verified"
        echo "verify.sh: green (scoped). Kept the record already there for tree $tree."
        exit 0
    fi
    rm -f "$staged"
    echo "verify.sh: green (scoped: $paths $noun, none needs the build). Recorded for tree $tree."
    exit 0
fi

if ! mvn -B ${profile[@]+"${profile[@]}"} clean verify >> "$log" 2>&1; then
    grep -E '\[ERROR\]|The build exited|FAILED' "$log" | head -30 >&2 || true
    die "the build failed; nothing recorded. Log: $log"
fi

# The installed POM holds the gate guard's versions as literals (architecture.md, section 5): a marker left before
# a property name means the literal step did not run, and the guard would follow a child's property.
if grep -qE '\\Q\\E\\Q\$\{[A-Za-z]' .flattened-pom.xml; then
    die "the installed POM, .flattened-pom.xml, still holds a gate guard marker (\\Q\\E\\Q\${...}); the literal step did not run"
fi

# Every child project under src/it ran (but the performance-* ones where they were left out), and behaved as its
# invoker.properties and verify.groovy require: the invoker writes BUILD-<project>.xml with result="success" for each
# that did.
totals=$(python3 -I - "$root/soliscode-parent-it" "$performance" <<'EOF'
import glob, os, sys, xml.etree.ElementTree as ET
it, performance = sys.argv[1:]
projects = sorted(os.path.basename(os.path.dirname(p)) for p in glob.glob(it + "/src/it/*/pom.xml"))
if performance != "ran":
    projects = [p for p in projects if not p.startswith("performance-")]
results = {}
for p in glob.glob(it + "/target/invoker-reports/BUILD-*.xml"):
    r = ET.parse(p).getroot()
    results[os.path.dirname(r.get("project"))] = r.get("result")
missing = [p for p in projects if p not in results]
failed = [p for p in projects if results.get(p, "success") != "success"]
print(len(projects), " ".join(missing) or "-", " ".join(failed) or "-")
EOF
)
read -r projects missing failed <<< "$totals"
[[ "$projects" -gt 0 ]] || die "there are no child projects under soliscode-parent-it/src/it; nothing recorded"
[[ "$missing" == "-" ]] || die "child projects that did not run: $missing; nothing recorded"
[[ "$failed" == "-" ]] || die "child projects that failed: $failed; nothing recorded"

after=$(working_tree)
[[ "$after" == "$tree" ]] || die "the working copy changed while the build ran ($tree, now $after); nothing recorded"

# A record that ran the performance-* child projects stays, and since #43 a release's against a merge's (records.sh,
# record_replaces): this build proves no more. Since #43 the check and the write are one step, under the tree's lock
# (with_lock.py, which the operating system releases when it ends), and the record is written whole to a file of its
# own first and renamed into place: a merge run and a release run of the same tree in two worktrees cannot both pass
# the check and the merge's be written last.
staged="$records/verified/.$tree.$$"
cat > "$staged" <<EOF
kind=full
date=$(date -u +%Y-%m-%dT%H:%M:%SZ)
commit=$commit
tree=$tree
projects=$projects
category=$category
performance=$performance
performance_reason=$why
EOF
status=0
python3 -I "$root/scripts/lib/with_lock.py" "$records/verified/.$tree.lock" bash -c \
    'source "$1"; if record_replaces "$2" full "$3" "$4"; then mv -f "$5" "$2"; else rm -f "$5"; exit 3; fi' \
    _ "$root/scripts/lib/records.sh" "$records/verified/$tree" "$performance" "$category" "$staged" || status=$?
case $status in
    0) echo "verify.sh: green. Child projects: $projects, all as expected; the performance-* ones: $performance ($why). Recorded for tree $tree ($category)." ;;
    3) echo "verify.sh: green. Child projects: $projects, all as expected; the performance-* ones: $performance ($why). Kept the record for tree $tree, which ran them too, or is a release's." ;;
    75) rm -f "$staged"; die "nothing recorded: another verify of tree $tree holds $records/verified/.$tree.lock" ;;
    *) rm -f "$staged"; die "nothing recorded: the record of tree $tree could not be written (status $status)" ;;
esac
