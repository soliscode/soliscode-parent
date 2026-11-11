#!/usr/bin/env bash
# Copyright 2026 Evan Bergstrom
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

# The full verify, from clean, and the record of it that release.sh needs
# (docs/design/reference/build-and-test.md, "The record of a green build"). The Claude Code plugin's
# tests run first (scripts/test-plugin.sh), so the record stands for the plugin too.
#
# Usage: scripts/verify.sh        (no arguments)

set -euo pipefail

die() { echo "verify.sh: $*" >&2; exit 1; }

[[ $# -eq 0 ]] || die "takes no arguments: the record must stand for the full verify"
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
echo "verify.sh: the plugin's tests, then mvn -B clean verify, for tree $tree (HEAD $commit); log in $log"

if ! "$root/scripts/test-plugin.sh" > "$log" 2>&1; then
    cat "$log" >&2
    die "the plugin's tests failed; nothing recorded. Log: $log"
fi

if ! mvn -B clean verify >> "$log" 2>&1; then
    grep -E '\[ERROR\]|The build exited|FAILED' "$log" | head -30 >&2 || true
    die "the build failed; nothing recorded. Log: $log"
fi

# The installed POM holds the gate guard's versions as literals (architecture.md, section 5): a marker left before
# a property name means the literal step did not run, and the guard would follow a child's property.
if grep -qE '\\Q\\E\\Q\$\{[A-Za-z]' .flattened-pom.xml; then
    die "the installed POM, .flattened-pom.xml, still holds a gate guard marker (\\Q\\E\\Q\${...}); the literal step did not run"
fi

# Every child project under src/it ran, and behaved as its invoker.properties and verify.groovy
# require: the invoker writes BUILD-<project>.xml with result="success" for each that did.
totals=$(python3 -I - "$root/soliscode-parent-it" <<'EOF'
import glob, os, sys, xml.etree.ElementTree as ET
it = sys.argv[1]
projects = sorted(os.path.basename(os.path.dirname(p)) for p in glob.glob(it + "/src/it/*/pom.xml"))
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

cat > "$records/verified/$tree" <<EOF
date=$(date -u +%Y-%m-%dT%H:%M:%SZ)
commit=$commit
tree=$tree
projects=$projects
EOF
echo "verify.sh: green. Child projects: $projects, all as expected. Recorded for tree $tree."
