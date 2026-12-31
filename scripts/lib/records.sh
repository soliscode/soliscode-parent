# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
# shellcheck shell=bash

# Shared by verify.sh, release.sh and the git hooks: where the build records live, and how a
# working copy's tree is named (docs/design/reference/build-and-test.md, "Releases" and "Git hooks").
# Sourced, not run.

# The directory that holds the records: inside .git, shared by the clone's worktrees.
records_dir() {
    local common
    common=$(git rev-parse --git-common-dir)
    echo "$(cd "$common" && pwd)/soliscode"
}

# The tree of the working copy: every tracked file, and every untracked file .gitignore does not
# exclude. Built in a temporary index, so the real index is not touched.
working_tree() {
    local tmp tree
    tmp=$(mktemp -d)
    GIT_INDEX_FILE="$tmp/index" git read-tree HEAD
    GIT_INDEX_FILE="$tmp/index" git add -A
    tree=$(GIT_INDEX_FILE="$tmp/index" git write-tree)
    rm -rf "$tmp"
    echo "$tree"
}

# Added in #40: whether the record $1 is a full verify's, the only kind release.sh accepts: kind=full, or a record
# from before #40, when every verify ran Maven before it recorded, which has no kind= but the projects= and tree= every
# full record has. A file with neither (empty, or cut short) is no full record.
record_is_full() {
    [[ -f "$1" ]] || return 1
    grep -qx 'kind=full' "$1" && return 0
    ! grep -q '^kind=' "$1" && grep -q '^projects=[0-9]' "$1" && grep -q '^tree=' "$1"
}

# Added in #33: whether a green verify's record replaces the one already written for its tree. The order, highest
# first: a full record whose performance-* child projects ran, since #43 a full record of the pre-release category
# (category=release), any other full record, and since #40 a scoped one. A run never replaces a record above it: a
# later verify of the same tree that left the performance-* projects out (a merge's, or --release where they were not
# needed) keeps one that ran them, and since #43 a merge's run keeps a release's (release.sh needs category=release),
# so that release.sh does not refuse a tree already verified for it. A full record from before #43 has no category=
# and counts as merge. A scoped run replaces no record at all, so that a full run
# of the same tree from another worktree that writes first is never overwritten. verify.sh holds the records' lock
# across this check and the write (with_lock.py, #43; publish_record, #52). Arguments: the record's path,
# the run's kind (full or scoped) and, for a full run, its performance= value and its category (merge or release).
# Succeeds when the record should be written.
record_replaces() {
    local record=$1 kind=$2 performance=${3:-} category=${4:-merge}
    [[ -f "$record" ]] || return 0
    [[ "$kind" == full ]] || return 1
    [[ "$performance" == "ran" ]] || ! grep -qx 'performance=ran' "$record" || return 1
    [[ "$category" == "release" ]] || ! grep -qx 'category=release' "$record"
}

# Added in #33: whether a release runs the performance gate's own child projects (performance-*), which a merge's
# verify leaves out (docs/design/performance/design.md, section 12.8). Prints the last release tag, or that there is
# none, and succeeds when the performance gate's code differs between it and the tree given (a tree or a commit), or
# when there is no tag. Here that code is, by the user's decision on #33, the root pom.xml, the three performance
# modules' main sources and POMs, the performance-* child projects and their shared scripts; a child's release check
# counts main sources alone. Changed in #45: the last tag is last_release_tag's, below, so that 1.1.0 compares with
# 0.1.19, and since #55 1.2.0 with 1.1.0; given a tag as $2, the last tag before it, so that deploy.sh, which runs once
# the tag exists, does not compare the tag with itself (docs/design/reference/maven-central.md, section 6).
# Changed in #51: in the two POMs where release.sh moves soliscode.api.baseline after each release, a line that holds
# that element alone is not counted; anything else is (docs/design/reference/api-compatibility-and-releases.md, section 3; git 2.30 or later).
performance_needed() {
    local last
    last=$(last_release_tag "${2:-}")
    echo "${last:-the start, with no release yet}"
    [[ -n "$last" ]] || return 0
    ! git diff --quiet -I'^[[:space:]]*<soliscode\.api\.baseline>[^<]*</soliscode\.api\.baseline>[[:space:]]*$' "$last" "$1" -- \
        soliscode-performance-api/pom.xml soliscode-performance-maven-plugin/pom.xml || \
    ! git diff --quiet "$last" "$1" -- pom.xml \
        soliscode-performance-api/src/main soliscode-performance-maven-plugin/src/main \
        soliscode-performance-fixtures/src/main soliscode-performance-fixtures/pom.xml \
        ':(glob)soliscode-parent-it/src/it/performance-*/**' ':(glob)soliscode-parent-it/src/it-lib/performance-*'
}

# Added in #51: the timestamp a release and its deploy build with, project.build.outputTimestamp: the commit time, in UTC,
# of the commit given, the one the release was verified on (docs/design/reference/api-compatibility-and-releases.md,
# section 3).
build_timestamp() {
    TZ=UTC git log -1 --date=format-local:%Y-%m-%dT%H:%M:%SZ --format=%cd "$1"
}

# Added in #45: the last release tag, the highest version of any series (since #55; docs/design/reference/maven-central.md,
# section 5); with a tag given, the last one before it in that order. The old v1.0.* tags, of
# org.soliscode:soliscode-parent, are not counted. Prints nothing if none.
last_release_tag() {
    local before=${1:-} tag seen=""
    [[ -n "$before" ]] || seen=yes
    while IFS= read -r tag; do
        if [[ -z "$seen" ]]; then
            [[ "$tag" == "$before" ]] && seen=yes
            continue
        fi
        echo "$tag"
        return 0
    done < <(git tag --list 'v*' --sort=-v:refname | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | grep -vE '^v1\.0\.' || true)
    return 0
}

# Added in #55: the series, X.Y, of the commit given: its root POM's revision, X.Y-SNAPSHOT, the one place it is written
# (docs/design/reference/maven-central.md, section 5). Fails, saying why, if the POM has no such revision, or two.
release_series() {
    local pom found
    pom=$(git show "$1:pom.xml") || return 1
    # the POM's own project/properties/revision, as Maven reads it: a comment or another element does not count
    found=$(python3 -I -c '
import sys, xml.etree.ElementTree as ET
ns = "{http://maven.apache.org/POM/4.0.0}"
root = ET.fromstring(sys.stdin.buffer.read())
found = [r for n in (ns, "") for p in root.findall(n + "properties") for r in p.findall(n + "revision")]
print(" and ".join((r.text or "").strip() for r in found))' <<< "$pom") || return 1
    if [[ ! "$found" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)-SNAPSHOT$ ]]; then
        echo "the root POM of $1 has the revision '$found', not one X.Y-SNAPSHOT, which names the series" >&2
        return 1
    fi
    echo "${found%-SNAPSHOT}"
}

# Added in #55: the version the next release of the commit given has, HEAD's by default: one past its series' last tag, or
# X.Y.0. After a last release X.Y.Z it is X.Y.(Z+1), X.(Y+1).0 or (X+1).0.0; fails on any other, a revision set back or
# one that skips a number. release.sh makes this version, and the release skill checks it against the changes.
next_version() {
    local series last n version x y z
    series=$(release_series "${1:-HEAD}") || return 1
    n=$(git tag --list "v$series.*" --sort=-v:refname | sed -n "s/^v${series//./\\.}\.\([0-9][0-9]*\)\$/\1/p" | head -1)
    version="$series.$(( ${n:--1} + 1 ))"
    last=$(last_release_tag)
    if [[ -n "$last" ]]; then
        IFS=. read -r x y z <<< "${last#v}"
        case "$version" in
            "$x.$y.$((z + 1))" | "$x.$((y + 1)).0" | "$((x + 1)).0.0") ;;
            *) echo "the root POM's series $series would make $version, which does not follow the last release, $last" >&2
               return 1 ;;
        esac
    fi
    echo "$version"
}

# Added in #52: what verify.sh and release.sh add to their Maven run, last, after its phases: the SBOM of every resolved
# dependency, tests' too, target/bom.json, for scripts/checks.sh vulnerabilities. In the same run, so that a module's
# dependency on another module resolves from this build (docs/design/reference/script-checks.md, section 2).
# shellcheck disable=SC2034 # used by the scripts that source this file
SBOM_GOAL=(-Dcyclonedx.skipNotDeployed=false -Dcyclonedx.skipAttach=true -DincludeTestScope=true
    -DoutputReactorProjects=false org.cyclonedx:cyclonedx-maven-plugin:makeAggregateBom)

# Added in #52: whether the last vulnerability scan of a build of this project found something. A merge's verify is then
# a full one, whatever changed (scope.sh, merge_run).
vulnerability_found() { [[ -e "$(records_dir)/vulnerability-found" ]]; }

# Runs <function of this file> <arguments> under the one lock every record is written, and the marker is made, under, so
# that a scan's finding in one worktree and a record's write in another come one after the other. Exits 75 if another
# process keeps the lock for a minute.
locked() {
    local lib
    lib=$(git rev-parse --show-toplevel)/scripts/lib
    mkdir -p "$(records_dir)/verified"
    # shellcheck disable=SC2016 # the inner shell expands them
    python3 -I "$lib/with_lock.py" "$(records_dir)/verified/.lock" bash -c 'source "$1"; shift; "$@"' _ "$lib/records.sh" "$@"
}

# What a build's scan leaves, run by `locked`: $1 is the scan's status, $2 the tree built. A finding (3) leaves the marker
# and takes back the green record of that tree; a passing scan (0) removes the marker; one that could not finish says
# nothing. verify.sh and release.sh call it for the SBOM of their own build, and nothing else does.
note_scan() {
    case $1 in
        0) rm -f "$(records_dir)/vulnerability-found" ;;
        3) echo "$2" > "$(records_dir)/vulnerability-found" && rm -f "$(records_dir)/verified/$2" ;;
    esac
}

# Moves the record written at $1 into place for the tree $2, run by `locked`; $3 to $5 are record_replaces' kind,
# performance and category. Exits 3 if the record already there stays, 4 if a scan has found something meanwhile.
publish_record() {
    local staged=$1 record status=0
    record="$(records_dir)/verified/$2"
    if vulnerability_found; then status=4; elif ! record_replaces "$record" "${@:3}"; then status=3; fi
    if [[ $status -eq 0 ]]; then mv -f "$staged" "$record"; else rm -f "$staged"; fi || return 1
    return "$status"
}
