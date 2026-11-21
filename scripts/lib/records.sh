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

# Added in #33: whether a green verify's record replaces the one already written for its tree. A record whose
# performance-* child projects ran is the stronger: a later verify of the same tree that left them out (a merge's, or
# --release where they were not needed) keeps it, so that release.sh does not refuse a tree already verified with
# them. Succeeds when the record at the path should be written.
record_replaces() {
    local record=$1 performance=$2
    [[ "$performance" == "ran" || ! -f "$record" ]] || ! grep -qx 'performance=ran' "$record"
}

# Added in #33: whether a release runs the performance gate's own child projects (performance-*), which a merge's
# verify leaves out (docs/design/performance/design.md, section 12.8). Prints the last v0.1.* tag, or that there is
# none, and succeeds when the performance gate's code differs between it and the tree given (a tree or a commit), or
# when there is no tag. Here that code is, by the user's decision on #33, the root pom.xml, the three performance
# modules' main sources and POMs, the performance-* child projects and their shared scripts; a child's release check
# counts main sources alone.
performance_needed() {
    local last
    last=$(git tag --list 'v0.1.*' --sort=-v:refname | grep -E '^v0\.1\.[0-9]+$' | head -1 || true)
    echo "${last:-the start, with no release yet}"
    [[ -n "$last" ]] || return 0
    ! git diff --quiet "$last" "$1" -- pom.xml \
        soliscode-performance-api/src/main soliscode-performance-api/pom.xml \
        soliscode-performance-maven-plugin/src/main soliscode-performance-maven-plugin/pom.xml \
        soliscode-performance-fixtures/src/main soliscode-performance-fixtures/pom.xml \
        ':(glob)soliscode-parent-it/src/it/performance-*/**' ':(glob)soliscode-parent-it/src/it-lib/performance-*'
}
