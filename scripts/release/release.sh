#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# Makes a release, 1.1.N (0.1.N before #45), of the parent POM, soliscode-build-tools, soliscode-architecture, since #25 the
# performance gate's soliscode-performance-api and soliscode-performance-maven-plugin, and the Claude Code plugin (docs/design/reference/build-and-test.md, "release.sh"; claude-plugin.md,
# "Releases"; RELEASES.md). Installs the Maven artifacts into ~/.m2, writes its entry in RELEASES.md, commits "Release 1.1.N" and tags v1.1.N.
# Since #45 the release is then deployed to Maven Central by hand, by scripts/release/deploy.sh (maven-central.md).
# The plugin's manifests carry the release's version and marketplace name on the tag, and go back to
# main's (no version, soliscode-main) in a second commit. Only the tag is pushed.
# Since #51 the release is built twice, the second time in a worktree, and nothing is tagged unless both give the same
# files; and the second commit moves soliscode.api.baseline, the release the API compatibility gate compares with, to
# the new version (docs/design/reference/api-compatibility-and-releases.md, section 3).
# Since #52 every commit here is scanned for secrets before the build, and what the build resolved for known
# vulnerabilities after it, before anything is tagged (docs/design/reference/script-checks.md).
#
# Usage: scripts/release/release.sh --changes <file> [--trailer <line>]
#   <file> holds the release's changes as Markdown bullets, without a heading.
#   <line> is a trailer for the release commit, such as the Co-Authored-By line of the session
#   that runs the release; given more than once, each is added.

set -euo pipefail

die() { echo "release.sh: $*" >&2; exit 1; }

changes=""
trailers=""   # one paragraph of trailer lines (git commit --trailer needs git 2.32)
while [[ $# -gt 0 ]]; do
    case "$1" in
        --changes) [[ $# -ge 2 ]] || die "--changes needs a file"; changes="$2"; shift 2 ;;
        --trailer) [[ $# -ge 2 && -n "$2" ]] || die "--trailer needs a line"; trailers+="${trailers:+$'\n'}$2"; shift 2 ;;
        *) die "unknown argument '$1'. Usage: release.sh --changes <file> [--trailer <line>]" ;;
    esac
done
[[ -n "$changes" ]] || die "usage: release.sh --changes <file>"
[[ -s "$changes" ]] || die "the changes file '$changes' does not exist or is empty"
if grep -qE '^ {0,3}#' "$changes"; then
    die "the changes file has a heading; it holds the bullets only (the script adds ### Changes)"
fi
changes=$(cd "$(dirname "$changes")" && pwd)/$(basename "$changes")
# As verify.sh: nothing from the environment may change the release build (skip the child projects, say).
[[ -z "${MAVEN_ARGS:-}" ]] || die "MAVEN_ARGS is set ('$MAVEN_ARGS'); Maven would add it to the build. Unset it."
for var in MAVEN_OPTS JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS; do
    [[ "${!var:-}" != *-D* ]] || die "$var sets a property ('${!var}'), which the JVM passes to Maven and could change the build. Unset it."
done

root=$(git rev-parse --show-toplevel)
cd "$root"
# shellcheck source=../lib/records.sh
source "$root/scripts/lib/records.sh"

# 1. On main, with a clean working copy.
[[ "$(git symbolic-ref --short -q HEAD || true)" == "main" ]] || die "not on main"
[[ -z "$(git status --porcelain)" ]] || die "the working copy is not clean (git status)"

# The plugin's manifests as main has them: no version, and the marketplace soliscode-main.
plugin_json=claude-plugin/.claude-plugin/plugin.json
marketplace_json=.claude-plugin/marketplace.json
python3 -I - "$plugin_json" "$marketplace_json" <<'EOF' || die "the plugin's manifests are not as main has them (claude-plugin.md, \"Releases\")"
import json, sys
plugin, marketplace = (json.load(open(p, encoding="utf-8")) for p in sys.argv[1:])
problems = []
if "version" in plugin:
    problems.append(f"{sys.argv[1]} has a version, {plugin['version']}; on main it has none")
if marketplace.get("name") != "soliscode-main":
    problems.append(f"{sys.argv[2]} is named {marketplace.get('name')}; on main it is soliscode-main")
if any("version" in e for e in marketplace.get("plugins") or []):
    problems.append(f"{sys.argv[2]} gives the plugin a version")
if problems:
    sys.exit("release.sh: " + "; ".join(problems))
EOF

# 2. The version: one past the highest v1.1.<digits> tag, or 1.1.0 for the first. Changed in #45: the series on Maven
# Central starts at 1.1.0; the v0.1.* tags before it, and the old v1.0.* tags of org.soliscode:soliscode-parent, are
# not counted (docs/design/reference/maven-central.md, section 5).
last=$(git tag --list 'v1.1.*' --sort=-v:refname | grep -E '^v1\.1\.[0-9]+$' | head -1 || true)
if [[ -z "$last" ]]; then
    n=0
else
    n=$(( ${last#v1.1.} + 1 ))
fi
version="1.1.$n"
tag="v$version"
git rev-parse -q --verify "refs/tags/$tag" > /dev/null && die "the tag $tag exists already"

# 3. A green full verify on record for HEAD's tree.
tree=$(git rev-parse 'HEAD^{tree}')
record="$(records_dir)/verified/$tree"
[[ -f "$record" ]] || die "no green full verify on record for HEAD's tree $tree. Run scripts/verify.sh on main first."
# Added in #40: a scoped run, which ran no Maven, is enough to merge but not to release (records.sh, record_is_full).
record_is_full "$record" || die "the verify on record for HEAD's tree $tree is a scoped one, which ran no Maven; a release needs the full verify. Run scripts/verify.sh --release on main first."
# Added in #43: the pre-release category's record, scripts/verify.sh --release, not a merge's (a record from before
# #43 has no category, and counts as a merge's) (docs/design/reference/categories.md, section 4).
grep -qx 'category=release' "$record" || die "the verify on record for HEAD's tree $tree is a merge's (the pre-merge category); a release needs the pre-release one. Run scripts/verify.sh --release on main first."
projects=$(sed -n 's/^projects=//p' "$record")
recorded=$(sed -n 's/^performance=//p' "$record")   # since #33: ran, not-needed or left-out
# Added in #33: the performance gate's own child projects, which a merge's verify leaves out, run in the release's
# verify and in its build below when the performance gate's code changed since the last tag (performance_needed)
# (docs/design/performance/design.md, section 12.8).
# Since #43 the full suite runs every child project, and -P it-no-performance leaves the performance-* ones out where
# they are not needed; the lighter categories are turned off, whatever the Maven settings turn on.
# Since #48 the mutation gate is left out: the pre-release verify on record for this tree, checked above, ran it in full,
# and it takes too long to run twice (docs/design/reference/mutation-testing.md, section 2).
profile=(-P 'it-no-performance,!soliscode-merge,!soliscode-iterate,!mutation')
if since=$(performance_needed "$tree"); then
    [[ "$recorded" == "ran" ]] || die "the performance gate's code changed since $since, and the verify on record for tree $tree did not run the performance-* child projects (${recorded:-no entry}). Run scripts/verify.sh --release on main first."
    profile=(-P '!soliscode-merge,!soliscode-iterate,!mutation')
fi
commit=$(git rev-parse HEAD)
short=$(git rev-parse --short HEAD)

# Added in #52: no secret in any commit, and the vulnerability scan below able to run.
scripts/checks.sh secrets-history || die "the secrets scan of the history failed (see above); nothing is built"
scripts/checks.sh ready || die "the vulnerability scan could not run (see above); nothing is built"

# 4. Build and install the release. The child projects run again, against this version: the record
# shows them green for this tree, and this run shows the artifacts being installed are the ones tested.
# Since #51 with a fixed timestamp, the commit's, so that the same files can be built again.
timestamp=$(build_timestamp "$commit")
echo "release.sh: building and installing $version from $short, at $timestamp"
mvn -B -Drevision="$version" -Dproject.build.outputTimestamp="$timestamp" ${profile[@]+"${profile[@]}"} clean install "${SBOM_GOAL[@]}"
# The installed POM holds the gate guard's versions as literals (architecture.md, section 5): a marker left before
# a property name means the literal step did not run, and the guard would follow a child's property.
if grep -qE '\\Q\\E\\Q\$\{[A-Za-z]' .flattened-pom.xml; then
    die "the installed POM, .flattened-pom.xml, still holds a gate guard marker (\\Q\\E\\Q\${...}); the literal step did not run"
fi

# Added in #52: known vulnerabilities in what was just built, since one may have been published after the verify on record.
# A finding makes every merge's verify a full one until a build's scan passes (records.sh, note_scan).
status=0
scripts/checks.sh vulnerabilities target/bom.json || status=$?
locked note_scan "$status" "$(git rev-parse "$commit^{tree}")" || die "the vulnerability scan's result (status $status) could not be noted; nothing is tagged"
[[ $status -eq 0 ]] || die "the vulnerability scan failed (see above); $version is installed locally, and nothing is tagged"

# Added in #51: the second build, of the same commit in another directory, compared with the files just installed. It
# makes the files alone: the build above is the one tested, so this one runs no test and stops at package (the user's
# decision on #51).
echo "release.sh: building $version again, to compare its files"
work=$(mktemp -d "${TMPDIR:-/tmp}/soliscode-release.XXXXXX")
# its own worktree alone: git worktree prune would also drop the record of another one that is out of reach for now
trap 'git -C "$root" worktree remove --force "$work/tree" 2> /dev/null || true; rm -rf "$work"' EXIT
git worktree add --detach "$work/tree" "$commit" > /dev/null
(cd "$work/tree" && mvn -B -Drevision="$version" -Dproject.build.outputTimestamp="$timestamp" -DskipTests \
    -P '!soliscode-merge,!soliscode-iterate' -pl '!soliscode-parent-it' -Dcompare.fail=true clean package artifact:compare) \
    || die "the second build of $version failed, or its files differ from the first's (see above); nothing is tagged"

# 5. The entry in RELEASES.md, and the plugin's manifests at the release. From here, a failure restores
# all three from HEAD.
restore() {
    echo "release.sh: failed; restoring RELEASES.md and the plugin's manifests from HEAD" >&2
    git checkout HEAD -- RELEASES.md "$plugin_json" "$marketplace_json"
}
trap restore ERR INT TERM

python3 -I - "$plugin_json" "$marketplace_json" "$version" <<'EOF'
import json, sys
plugin_path, marketplace_path, version = sys.argv[1:]
plugin = json.load(open(plugin_path, encoding="utf-8"))
plugin["version"] = version
open(plugin_path, "w", encoding="utf-8").write(json.dumps(plugin, indent=2, ensure_ascii=False) + "\n")
marketplace = json.load(open(marketplace_path, encoding="utf-8"))
marketplace["name"] = f"soliscode-{version}"
open(marketplace_path, "w", encoding="utf-8").write(json.dumps(marketplace, indent=2, ensure_ascii=False) + "\n")
EOF
# The release's manifests validate with no warning, and test-plugin.sh checks that the marketplace's name
# agrees with the plugin's version. The check below adds the one comparison nothing else makes: the parent
# POM just installed is this version too (plugin.json's is the one written above, compared for clarity).
scripts/test-plugin.sh
installed=$(python3 -I -c 'import sys, xml.etree.ElementTree as ET; r = ET.parse(".flattened-pom.xml").getroot(); print(r.findtext("{http://maven.apache.org/POM/4.0.0}version") or "")')
plugin_version=$(python3 -I -c 'import json, sys; print(json.load(open(sys.argv[1])).get("version", ""))' "$plugin_json")
if [[ "$installed" != "$version" || "$plugin_version" != "$version" ]]; then
    restore
    trap - ERR INT TERM
    die "the versions differ: the release is $version, the installed parent POM $installed, the plugin $plugin_version"
fi

python3 -I - "$root/RELEASES.md" "$changes" "$version" "$(date +%Y-%m-%d)" "$short" "$projects" "${recorded:-}" "$timestamp" <<'EOF'
import re, sys
path, changes_path, version, date, commit, projects, performance, timestamp = sys.argv[1:]
# since #33: whether the verify ran the performance gate's own child projects, as its record says
performance = {"ran": ", the performance-* ones included", "not-needed": ", the performance-* ones not needed",
               "left-out": ", the performance-* ones left out"}.get(performance, "")
text = open(path, encoding="utf-8").read()
changes = open(changes_path, encoding="utf-8").read().strip()
entry = (
    f"## {version} — {date}\n\n"
    f"Commit `{commit}`. Full verify: {projects} child projects, all as expected{performance}. Built twice, with the same files; "
    f"to build them again: the tag, with `-Drevision={version} -Dproject.build.outputTimestamp={timestamp}`.\n\n"
    f"Install coordinates: `com.soliscode:soliscode-parent:{version}` (pom), "
    f"`com.soliscode:soliscode-build-tools:{version}`, "
    f"`com.soliscode:soliscode-architecture:{version}`, "
    f"`com.soliscode:soliscode-performance-api:{version}` and "
    f"`com.soliscode:soliscode-performance-maven-plugin:{version}` (maven-plugin).\n\n"
    f"### Changes\n{changes}\n\n"
)
text = text.replace("No release has been made yet.\n\n", "", 1)
unreleased = re.search(r"^## Unreleased\n.*?(?=^## |\Z)", text, flags=re.M | re.S)
if unreleased:
    # An empty "## Unreleased" stays above the new entry, for the next tasks' changes, so the
    # entries stay newest first.
    text = text[:unreleased.start()] + "## Unreleased\n\n" + entry + text[unreleased.end():]
else:
    newest = re.search(r"^## \d+\.\d+\.\d+ ", text, flags=re.M)
    if newest:
        text = text[:newest.start()] + entry + text[newest.start():]
    else:
        text = text.rstrip("\n") + "\n\n" + entry
open(path, "w", encoding="utf-8").write(text.rstrip("\n") + "\n")
EOF

# 6. Commit and tag, locally.
git add RELEASES.md "$plugin_json" "$marketplace_json"
# Added in #52: the changes come from a file no scan has read, and the pre-push hook reads no push of a tag.
if ! scripts/checks.sh secrets-staged; then
    git reset -q
    restore
    trap - ERR INT TERM
    die "the release's changes did not pass the secrets scan (see above); $version is installed locally, and nothing is committed or tagged"
fi
if [[ -n "$trailers" ]]; then
    git commit -q -m "Release $version" -m "$trailers"
else
    git commit -q -m "Release $version"
fi
trap - ERR INT TERM
release_commit=$(git rev-parse HEAD)
if ! git tag -a "$tag" -m "Release $version" "$release_commit"; then
    die "the release commit is made, but tagging failed. Tag it by hand: git tag -a $tag -m \"Release $version\" $release_commit"
fi

# 7. main goes on as 1.1-SNAPSHOT: the plugin's manifests as they were before the release, and since #51 the release as
# the API baseline of each module that is published and has code, whatever it was before (the fixtures' none stays).
baselines=(soliscode-architecture/pom.xml soliscode-performance-api/pom.xml soliscode-performance-maven-plugin/pom.xml)
git show "$commit:$plugin_json" > "$plugin_json"
git show "$commit:$marketplace_json" > "$marketplace_json"
python3 -I - "$version" "${baselines[@]}" <<'EOF' || die "$tag is made, but soliscode.api.baseline could not be set in ${baselines[*]}. Set it to $version there by hand, and commit these with $plugin_json and $marketplace_json; then push the tag: git push origin refs/tags/$tag"
import re, sys
for path in sys.argv[2:]:
    text = open(path, encoding="utf-8").read()
    text, n = re.subn(r"(<soliscode\.api\.baseline>)[^<]*(</soliscode\.api\.baseline>)", rf"\g<1>{sys.argv[1]}\g<2>", text)
    if n != 1:
        sys.exit(f"release.sh: {path} sets soliscode.api.baseline {n} times, not once")
    open(path, "w", encoding="utf-8").write(text)
EOF
git add "$plugin_json" "$marketplace_json" "${baselines[@]}"
start="Start 1.1-SNAPSHOT after $version"
if ! { if [[ -n "$trailers" ]]; then git commit -q -m "$start" -m "$trailers"; else git commit -q -m "$start"; fi; }; then
    die "$tag is made, but the commit that takes main back to 1.1-SNAPSHOT failed (see above). Its files are staged: once the cause is fixed, run git commit -m \"$start\"; then push the tag: git push origin refs/tags/$tag"
fi

# 8. Push the tag alone, so that a child can fetch the plugin at it. The two commits reach origin with
# the next push of main.
if ! git push origin "refs/tags/$tag"; then
    die "$version is released and main is back at 1.1-SNAPSHOT, but pushing the tag failed. Push it by hand: git push origin refs/tags/$tag"
fi
echo "release.sh: released $version (commit $(git rev-parse --short "$release_commit"), tag $tag, pushed), built from $commit; main is back at 1.1-SNAPSHOT ($(git rev-parse --short HEAD))."
