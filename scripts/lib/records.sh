# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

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
# and counts as merge. A scoped run replaces no record at all, so that verify.sh can write its record with an
# exclusive create, and a full run of the same tree from another worktree that writes first is never overwritten.
# verify.sh holds the tree's lock across this check and the write (with_lock.py, #43). Arguments: the record's path,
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
# counts main sources alone. Changed in #45: the last tag is the last v1.1.*, and before the first, the last v0.1.*,
# so that 1.1.0 compares with 0.1.19; given a tag as $2, the last tag before it, so that deploy.sh, which runs once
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

# Added in #45: the last release tag, v1.1.N, or before the first one, v0.1.N; with a tag given, the last one before
# it in that order. The old v1.0.* tags, of org.soliscode:soliscode-parent, are not counted. Prints nothing if none.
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
    done < <({ git tag --list 'v1.1.*' --sort=-v:refname | grep -E '^v1\.1\.[0-9]+$' || true
               git tag --list 'v0.1.*' --sort=-v:refname | grep -E '^v0\.1\.[0-9]+$' || true; })
    return 0
}
