#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The full verify, from clean, and the record of it that release.sh needs
# (docs/design/reference/build-and-test.md, "The record of a green build"). The Claude Code plugin's
# tests run first (scripts/test-plugin.sh), so the record stands for the plugin too. Since #33, a merge's verify
# leaves out the performance gate's own child projects (performance-*), and --release runs them when the
# performance gate's code changed since the last release (docs/design/performance/design.md, section 12.8; records.sh).
#
# Usage: scripts/verify.sh [--release]

set -euo pipefail

die() { echo "verify.sh: $*" >&2; exit 1; }

release=false
if [[ $# -eq 1 && "$1" == "--release" ]]; then
    release=true
elif [[ $# -ne 0 ]]; then
    die "takes no arguments but --release: the record must stand for the full verify. Usage: scripts/verify.sh [--release]"
fi
[[ -z "${MAVEN_ARGS:-}" ]] || die "MAVEN_ARGS is set ('$MAVEN_ARGS'); Maven would add it to the build. Unset it."
for var in MAVEN_OPTS JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS; do
    [[ "${!var:-}" != *-D* ]] || die "$var sets a property ('${!var}'), which the JVM passes to Maven and could change the build. Unset it."
done

root=$(git rev-parse --show-toplevel)
cd "$root"
# shellcheck source=lib/records.sh
source "$root/scripts/lib/records.sh"

records=$(records_dir)
mkdir -p "$records/verified"
log="$records/verify.log"

tree=$(working_tree)
commit=$(git rev-parse HEAD)

# The performance gate's own child projects: left out of a merge's verify; in a release's, run where the
# performance gate's code changed since the last tag (performance_needed in records.sh; release.sh applies it too).
profile=()
if [[ "$release" == false ]]; then
    performance=left-out
    why="a merge's verify"
elif since=$(performance_needed "$tree"); then
    performance=ran
    why="the performance gate's code changed since $since"
    profile=(-P it-performance)
else
    performance=not-needed
    why="no change to the performance gate's code since $since"
fi
echo "verify.sh: the plugin's tests, then mvn -B ${profile[*]+${profile[*]} }clean verify, for tree $tree (HEAD $commit); the performance-* child projects: $performance ($why); log in $log"

if ! "$root/scripts/test-plugin.sh" > "$log" 2>&1; then
    cat "$log" >&2
    die "the plugin's tests failed; nothing recorded. Log: $log"
fi
# The publish script's exposure check (docs/design/reference/documentation.md, section 3.2), before Maven.
if ! "$root/scripts/tests/test-publish-javadoc.sh" >> "$log" 2>&1; then
    cat "$log" >&2
    die "the publish script's tests failed; nothing recorded. Log: $log"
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

# A record that ran the performance-* child projects stays (records.sh, record_replaces): this build proves no more.
if ! record_replaces "$records/verified/$tree" "$performance"; then
    echo "verify.sh: green. Child projects: $projects, all as expected; the performance-* ones: $performance ($why). Kept the record for tree $tree, which ran them too."
    exit 0
fi
cat > "$records/verified/$tree" <<EOF
date=$(date -u +%Y-%m-%dT%H:%M:%SZ)
commit=$commit
tree=$tree
projects=$projects
performance=$performance
performance_reason=$why
EOF
echo "verify.sh: green. Child projects: $projects, all as expected; the performance-* ones: $performance ($why). Recorded for tree $tree."
