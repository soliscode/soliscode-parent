# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
# shellcheck shell=bash

# Added in #40: which verify a merge needs, from the paths the branch changed (docs/design/reference/build-and-test.md,
# "What a merge's verify runs"). verify.sh uses it; scripts/tests/test-verify-scope.sh tests it. Sourced, not run.

# Whether the path $1 is one no child project or Maven build reads: the plugin, the scripts outside the build and
# their tests, the documents. Only this list is written out: every other path needs the full verify, so a path
# added to the repository later counts as the build until it is put here.
scoped_path() {
    case "$1" in
        # Added in #43: the plugin's timing tool, which the child project timing-report runs in the Maven build
        claude-plugin/scripts/maven_timings.py) return 1 ;;
        claude-plugin/* | .claude-plugin/* | .claude/* | scripts/test-plugin.sh | scripts/lib/check_plugin_validation.py) ;;
        docs/* | doc-templates/*) ;;
        README.md | CLAUDE.md | AGENTS.md | RELEASES.md | CONTRIBUTING.md | CLA.md | CLA-SIGNATURES.md) ;;
        # Added in #52: the script checks' own files that a scoped run, or the hook, reads. osv-scanner.toml,
        # scripts/checks.sh and osv_report.py are not here: only a full run scans for vulnerabilities.
        scripts/checks/osv_report.py) return 1 ;;
        scripts/checks/* | .gitleaks.toml | cspell-words.txt) ;;
        scripts/publish-javadoc.sh | scripts/pages-site.sh | scripts/tests/* | .github/*) ;;
        *) return 1 ;;
    esac
}

# The run that the changed paths on standard input, NUL-separated, need: "scoped", or "full <why>". No path at all
# needs the full run: there is nothing a scoped run would stand for. It reads its input to the end even once it has
# its answer, so that the git diff writing to it never gets SIGPIPE, which pipefail would turn into verify.sh's end.
merge_scope() {
    local path count=0
    while IFS= read -r -d '' path; do
        count=$((count + 1))
        scoped_path "$path" || { echo "full $path needs the build"; cat > /dev/null; return 0; }
    done
    (( count > 0 )) || { echo "full no change from main"; return 0; }
    echo scoped
}

# The paths changed between the merge base of main and HEAD and the tree $1, NUL-separated: each exactly (-z), and
# a rename as both its paths. Fails if there is no merge base.
changed_paths() {
    local base
    base=$(git merge-base main HEAD 2> /dev/null) || return 1
    git diff -z --name-only --no-renames "$base" "$1" --
}

# The run the working copy's tree $1 needs, as merge_scope prints it.
merge_run() {
    # Added in #52: a scoped run has no vulnerability scan, so it must not follow one that found something
    # (docs/design/reference/script-checks.md, section 1).
    if vulnerability_found; then
        echo "full the last vulnerability scan found something: update the dependency, or accept the finding in osv-scanner.toml with the maintainer's approval"
        return 0
    fi
    git merge-base main HEAD > /dev/null 2>&1 || { echo "full no merge base with main"; return 0; }
    changed_paths "$1" | merge_scope
}
