#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The test of scripts/release/deploy.sh (#45; docs/design/reference/maven-central.md, sections 6 and 7): its refusals
# (the version, a tag missing here or on origin, a tag whose commit changes more than release.sh's files, a dry run of
# a released version, no record, a merge's record, a record that did not run the performance-* child projects where
# they were needed, compared with the tag before the one deployed), the bundle check on bundles it makes, the
# Maven command line, and its cleanup, which leaves another worktree that is out of reach alone (#54), all against a
# scratch repository with a bare origin and stubs of mvn and gpg. Nothing is built or uploaded. scripts/verify.sh runs
# it.
#
# Usage: scripts/tests/test-deploy.sh

set -euo pipefail

root=$(git rev-parse --show-toplevel)
failures=0
ran=0
fail() {
    echo "FAIL: $*" >&2
    failures=$((failures + 1))
}

scratch=$(mktemp -d "${TMPDIR:-/tmp}/test-deploy.XXXXXX")
trap 'rm -rf "$scratch"' EXIT

# --- The stubs: mvn records its arguments and stages the bundle $BUNDLE_KIND names; gpg is only looked for. ---
stubs="$scratch/stubs"
mkdir -p "$stubs"
cat > "$stubs/mvn" <<'EOF'
#!/usr/bin/env bash
printf '%s\n' "$@" > "$MVN_ARGS_FILE"
mkdir -p target/central-publishing
python3 -I "$MAKE_BUNDLE" target/central-publishing/central-bundle.zip "${BUNDLE_VERSION}" "${BUNDLE_KIND:-good}"
exit "${MVN_EXIT:-0}"
EOF
printf '#!/usr/bin/env bash\nexit 0\n' > "$stubs/gpg"
# pgrep finds no Maven build unless PGREP_FINDS is set, so that a build elsewhere on the machine does not fail the test
printf '#!/usr/bin/env bash\n[[ -n "${PGREP_FINDS:-}" ]]\n' > "$stubs/pgrep"
chmod +x "$stubs/mvn" "$stubs/gpg" "$stubs/pgrep"

# Writes a bundle: good, or with one fault.
make_bundle="$scratch/make_bundle.py"
cat > "$make_bundle" <<'EOF'
import io, sys, zipfile
path, version, kind = sys.argv[1:]
if kind == "not-a-zip":   # a damaged bundle, which the checker cannot open
    open(path, "w").write("not a zip")
    sys.exit(0)
def jar(names):
    b = io.BytesIO()
    with zipfile.ZipFile(b, "w") as z:
        for n in names:
            z.writestr(n, "x")
    return b.getvalue()
modules = ["soliscode-parent", "soliscode-build-tools", "soliscode-architecture", "soliscode-performance-api",
           "soliscode-performance-maven-plugin"]
if kind == "extra":
    modules.append("soliscode-performance-fixtures")
with zipfile.ZipFile(path, "w") as z:
    for a in modules:
        base = f"com/soliscode/{a}/{version}/{a}-{version}"
        files = {base + ".pom": b"<project/>"}
        if a == "soliscode-parent" and kind != "no-sbom":
            files[base + "-cyclonedx.json"] = b"{}"
        if a != "soliscode-parent":
            files[base + ".jar"] = jar(["x.class"])
            files[base + "-sources.jar"] = jar(["x.java"])
            empty = a == "soliscode-build-tools" or (kind == "empty-javadoc-" + a)
            files[base + "-javadoc.jar"] = jar(["META-INF/MANIFEST.MF"] + ([] if empty else ["index.html"]))
        else:   # the parent's empty Javadoc jar, which a real bundle holds (the jar execution has no packaging check)
            files[base + "-javadoc.jar"] = jar(["META-INF/MANIFEST.MF"])
        for name, data in files.items():
            z.writestr(name, data)
            if not (kind == "unsigned" and name == base + ".pom" and a == "soliscode-architecture"
                    or kind == "unsigned-sbom" and name.endswith("-cyclonedx.json")):
                z.writestr(name + ".asc", "sig")
            for s in (".md5", ".sha1", ".sha256", ".sha512"):   # the checksums the plugin writes, as a real bundle has
                z.writestr(name + s, "sum")
                z.writestr(name + ".asc" + s, "sum")
    if kind == "other-version":   # a second version of an allowed artifact
        z.writestr("com/soliscode/soliscode-parent/1.0.9/soliscode-parent-1.0.9.pom", b"<project/>")
    if kind == "other-file":      # a file of no artifact's own under an allowed one
        z.writestr(f"com/soliscode/soliscode-build-tools/{version}/notes.txt", "x")
EOF

# --- The scratch repository: the two scripts, a POM, a bare origin, and a 0.1 release before. ---
repo="$scratch/repo"
git init -q -b main "$repo"
git -C "$repo" config user.email test@example.com
git -C "$repo" config user.name test
git -C "$repo" config commit.gpgSign false
git -C "$repo" config tag.gpgSign false
mkdir -p "$repo/scripts/release" "$repo/scripts/lib" "$repo/claude-plugin/.claude-plugin" "$repo/.claude-plugin"
cp "$root/scripts/release/deploy.sh" "$repo/scripts/release/"
cp "$root/scripts/lib/records.sh" "$repo/scripts/lib/"
echo '<project><properties><revision>1.1-SNAPSHOT</revision></properties></project>' > "$repo/pom.xml"
echo '# Releases' > "$repo/RELEASES.md"
echo '{}' > "$repo/claude-plugin/.claude-plugin/plugin.json"
echo '{}' > "$repo/.claude-plugin/marketplace.json"
git -C "$repo" add -A
GIT_COMMITTER_DATE=2026-01-01T00:00:00Z git -C "$repo" commit -q -m one
git -C "$repo" tag v0.1.1
# The performance gate's code (the root POM) changes after v0.1.1.
echo '<project><!-- 2 --><properties><revision>1.1-SNAPSHOT</revision></properties></project>' > "$repo/pom.xml"
GIT_COMMITTER_DATE=2026-01-02T03:04:05+02:00 git -C "$repo" commit -q -am two
git init -q --bare "$scratch/origin.git"
git -C "$repo" remote add origin "$scratch/origin.git"
git -C "$repo" push -q origin main
records="$repo/.git/soliscode/verified"
mkdir -p "$records"

# A record for a tree: its lines.
record() {
    printf '%s\n' "${@:2}" > "$records/$1"
}

# Runs deploy.sh in the scratch repository; prints its output and exit status as the last line.
deploy() {
    local status=0 out
    out=$(cd "$repo" && PATH="$stubs:$PATH" MVN_ARGS_FILE="$scratch/mvn-args" MAKE_BUNDLE="$make_bundle" \
          BUNDLE_VERSION="${BUNDLE_VERSION:-1.1.0}" BUNDLE_KIND="${BUNDLE_KIND:-good}" \
          bash scripts/release/deploy.sh "$@" 2>&1) || status=$?
    printf '%s\nexit=%s\n' "$out" "$status"
}

expect() {   # <name> <expected exit: 0 or fail> <text the output must hold> <output>
    ran=$((ran + 1))
    local name=$1 want=$2 text=$3 out=$4
    if [[ "$want" == 0 ]]; then
        [[ "$out" == *$'\nexit=0' ]] || { fail "$name: expected success, got: $out"; return; }
    else
        [[ "$out" != *$'\nexit=0' ]] || { fail "$name: expected a refusal, got success: $out"; return; }
    fi
    [[ "$out" == *"$text"* ]] || fail "$name: the output lacks '$text': $out"
}

# --- The version. ---
expect "a 0.1 version" fail "from before 1.1.0" "$(deploy 0.1.1)"
expect "an old 1.0 version" fail "from before 1.1.0" "$(deploy 1.0.5)"
expect "no version number" fail "is not X.Y.Z" "$(deploy 1.2)"
expect "a dry run of another series" fail "is not of the series 1.1" "$(deploy --dry-run 1.2.0)"
expect "no version" fail "usage" "$(deploy)"

# --- A real deploy needs the tag, here and on origin. ---
expect "no tag" fail "no tag v1.1.0 here" "$(deploy 1.1.0)"
# release.sh's commit: the release's files alone.
echo '## 1.1.0' >> "$repo/RELEASES.md"
echo '{"version": "1.1.0"}' > "$repo/claude-plugin/.claude-plugin/plugin.json"
git -C "$repo" commit -q -am "Release 1.1.0"
git -C "$repo" tag -a -m 1.1.0 v1.1.0
expect "a tag missing on origin" fail "v1.1.0 is not on origin" "$(deploy 1.1.0)"
git -C "$repo" push -q origin main refs/tags/v1.1.0
verified=$(git -C "$repo" rev-parse 'v1.1.0^^{tree}')

# --- The record, for the tree of the tag's parent. ---
expect "no record" fail "no green verify on record for tree $verified" "$(deploy 1.1.0)"
record "$verified" kind=full projects=5 tree=x category=merge performance=left-out
expect "a merge's record" fail "a merge's" "$(deploy 1.1.0)"
record "$verified" kind=full projects=5 tree=x category=release performance=left-out
# The root POM changed since v0.1.1, the tag before v1.1.0: the tag must not be compared with itself.
expect "performance not run, compared with the tag before" fail "changed since v0.1.1" "$(deploy 1.1.0)"
record "$verified" kind=full projects=5 tree=x category=release performance=ran

# --- Another worktree, out of reach for now, as on a volume that is not mounted (#54): a deploy removes its own worktree
# alone, whether it passes or fails, and Git still knows this one. ---
git -C "$repo" worktree add -q --detach "$scratch/away" HEAD
mv "$scratch/away" "$scratch/unmounted"
worktrees() { git -C "$repo" worktree list --porcelain | grep '^worktree '; }
known=$(worktrees)
own_worktree_gone() {   # <name>
    ran=$((ran + 1))
    [[ "$(worktrees)" == "$known" ]] || fail "$1: the worktrees are '$(worktrees)', not '$known'"
}

# --- A deploy that passes, and its command line. ---
expect "a good deploy" 0 "passed the Portal's validation. Check the deployment 'com.soliscode 1.1.0'" "$(deploy 1.1.0)"
# Since #51 with the timestamp of the commit the release was verified on, the tag's parent, in UTC
timestamp() { TZ=UTC git -C "$repo" log -1 --date=format-local:%Y-%m-%dT%H:%M:%SZ --format=%cd "$1"; }
want=$'-Drevision=1.1.0\n-Dproject.build.outputTimestamp='$(timestamp v1.1.0^)$'\n-B\n-P\nsoliscode-publish,it-no-performance,!soliscode-merge,!soliscode-iterate,!mutation\nclean\ndeploy'
ran=$((ran + 1))
[[ "$(cat "$scratch/mvn-args")" == "$want" ]] || fail "the Maven command line: $(cat "$scratch/mvn-args")"
own_worktree_gone "after a good deploy"
expect "Maven failed" fail "the build or the upload failed" "$(MVN_EXIT=1 deploy 1.1.0)"
own_worktree_gone "after a failed one"

# --- The mutation gate (#48): release.sh leaves it out of its build as deploy.sh does, after it has required the
# pre-release record; verify.sh, which makes that record, never does. ---
ran=$((ran + 1))
release_script="$root/scripts/release/release.sh"
required=$(grep -n "grep -qx 'category=release'" "$release_script" | head -1 | cut -d: -f1)
lines=$(grep -n "profile=(-P" "$release_script")
[[ -n "$required" && "$(grep -c . <<< "$lines")" == 2 ]] || fail "release.sh: the record's check, or its two profile lines, not found"
while IFS= read -r line; do
    [[ "$line" == *",!mutation')"* ]] || fail "release.sh does not leave the mutation gate out: $line"
    (( ${line%%:*} > ${required:-0} )) || fail "release.sh leaves the mutation gate out before it requires the record: $line"
done <<< "$lines"
! grep -q '!mutation' "$root/scripts/verify.sh" || fail "verify.sh leaves the mutation gate out"

# --- The bundle check. ---
expect "an extra module" fail "holds soliscode-performance-fixtures" "$(BUNDLE_KIND=extra deploy 1.1.0)"
expect "no SBOM" fail "the bundle lacks com/soliscode/soliscode-parent/1.1.0/soliscode-parent-1.1.0-cyclonedx.json" "$(BUNDLE_KIND=no-sbom deploy 1.1.0)"
expect "an unsigned SBOM" fail "no signature for com/soliscode/soliscode-parent/1.1.0/soliscode-parent-1.1.0-cyclonedx.json" "$(BUNDLE_KIND=unsigned-sbom deploy 1.1.0)"
expect "a missing signature" fail "no signature for com/soliscode/soliscode-architecture/1.1.0/soliscode-architecture-1.1.0.pom" "$(BUNDLE_KIND=unsigned deploy 1.1.0)"
expect "architecture's empty Javadoc" fail "soliscode-architecture's Javadoc jar has no index.html" "$(BUNDLE_KIND=empty-javadoc-soliscode-architecture deploy 1.1.0)"
expect "performance-api's empty Javadoc" fail "soliscode-performance-api's Javadoc jar has no index.html" "$(BUNDLE_KIND=empty-javadoc-soliscode-performance-api deploy 1.1.0)"
expect "a failed check says Drop" fail "Drop the deployment 'com.soliscode 1.1.0'" "$(BUNDLE_KIND=extra deploy 1.1.0)"
expect "another version of an artifact" fail "the bundle holds com/soliscode/soliscode-parent/1.0.9/soliscode-parent-1.0.9.pom" "$(BUNDLE_KIND=other-version deploy 1.1.0)"
expect "another file under an artifact" fail "the bundle holds com/soliscode/soliscode-build-tools/1.1.0/notes.txt" "$(BUNDLE_KIND=other-file deploy 1.1.0)"
expect "a bundle the checker cannot open" fail "the bundle check could not complete" "$(BUNDLE_KIND=not-a-zip deploy 1.1.0)"

# --- A tag whose commit changes more than the release's files. ---
git -C "$repo" checkout -q main
echo extra > "$repo/other.txt"
git -C "$repo" add other.txt
echo '## 1.1.1' >> "$repo/RELEASES.md"
git -C "$repo" commit -q -am "Release 1.1.1"
git -C "$repo" tag -a -m 1.1.1 v1.1.1
git -C "$repo" push -q origin main refs/tags/v1.1.1
expect "a release commit that changes other files" fail "v1.1.1 changes other.txt" "$(BUNDLE_VERSION=1.1.1 deploy 1.1.1)"

# --- A dry run: HEAD, for an unreleased version only. ---
expect "a dry run of a released version" fail "v1.1.0 exists" "$(deploy --dry-run 1.1.0)"
git -C "$repo" tag -d v1.1.1 > /dev/null
expect "a dry run of a version on origin only" fail "v1.1.1 exists on origin" "$(BUNDLE_VERSION=1.1.1 deploy --dry-run 1.1.1)"
head_tree=$(git -C "$repo" rev-parse 'HEAD^{tree}')
record "$head_tree" kind=full projects=5 tree=x category=release performance=ran
expect "a dry run" 0 "the dry run of 1.1.2 passed the Portal's validation. Drop the deployment" "$(BUNDLE_VERSION=1.1.2 deploy --dry-run 1.1.2)"
ran=$((ran + 1))
grep -qx -- "-Dproject.build.outputTimestamp=$(timestamp HEAD)" "$scratch/mvn-args" || fail "the dry run's timestamp: $(cat "$scratch/mvn-args")"
echo dirty > "$repo/dirty.txt"
expect "a dry run of a dirty working copy" fail "not clean" "$(BUNDLE_VERSION=1.1.2 deploy --dry-run 1.1.2)"
rm "$repo/dirty.txt"

# --- Added in #55: main moves to the next series; an earlier one's tag is still deployed, by its own POM's series, and
# compared with the tag before it. ---
echo '<project><properties><revision>1.2-SNAPSHOT</revision></properties></project>' > "$repo/pom.xml"
git -C "$repo" commit -q -am "series 1.2"
git -C "$repo" tag v1.2.0
record "$verified" kind=full projects=5 tree=x category=release performance=left-out
expect "compared with the tag before it, not the last" fail "changed since v0.1.1" "$(deploy 1.1.0)"
record "$verified" kind=full projects=5 tree=x category=release performance=ran
expect "an earlier series' tag, once main has moved" 0 "com.soliscode 1.1.0'" "$(deploy 1.1.0)"
expect "a dry run of the series before" fail "is not of the series 1.2" "$(BUNDLE_VERSION=1.1.2 deploy --dry-run 1.1.2)"
git -C "$repo" tag -d v1.2.0 > /dev/null

origin_url=$(git -C "$repo" remote get-url origin)
git -C "$repo" remote set-url origin "$scratch/no-such-origin.git"
expect "a dry run with origin unreachable" fail "cannot read the tags on origin" "$(BUNDLE_VERSION=1.1.2 deploy --dry-run 1.1.2)"
git -C "$repo" remote set-url origin "$origin_url"

# --- The environment. ---
expect "MAVEN_OPTS with a property" fail "MAVEN_OPTS sets a property" "$(MAVEN_OPTS=-Dx=y deploy 1.1.0)"
expect "MAVEN_ARGS" fail "MAVEN_ARGS is set" "$(MAVEN_ARGS=-q deploy 1.1.0)"
expect "another Maven build" fail "another Maven build is running" "$(PGREP_FINDS=1 deploy 1.1.0)"

if [[ $failures -gt 0 ]]; then
    echo "test-deploy.sh: $failures of $ran checks failed" >&2
    exit 1
fi
echo "test-deploy.sh: all $ran checks passed"
