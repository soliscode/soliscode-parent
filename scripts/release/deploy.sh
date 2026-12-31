#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# Deploys a release, X.Y.Z, of the parent POM, soliscode-build-tools, soliscode-architecture,
# soliscode-performance-api and soliscode-performance-maven-plugin to Maven Central, by hand
# (docs/design/reference/maven-central.md, section 6). It builds the release's tag with the profile soliscode-publish,
# which signs the artifacts and uploads them to the Central Portal, where the upload stops at the Portal's validation:
# nothing is published until the maintainer clicks Publish in the Portal. A Central release can never be changed or
# deleted. --dry-run builds HEAD instead, for a version not released yet, and its deployment is dropped.
#
# Usage: scripts/release/deploy.sh [--dry-run] <version>

set -euo pipefail

die() { echo "deploy.sh: $*" >&2; exit 1; }
root=""
work=""
usage="usage: deploy.sh [--dry-run] <version>"

# The five artifacts on Central (maven-central.md, section 1), and the jar components with Java sources, whose
# Javadoc jar must hold the gate's output (soliscode-build-tools has none, and its Javadoc jar is empty).
published=(soliscode-parent soliscode-build-tools soliscode-architecture soliscode-performance-api
           soliscode-performance-maven-plugin)
documented=(soliscode-architecture soliscode-performance-api soliscode-performance-maven-plugin)
# What the tag's commit may change from the tree the pre-release verify saw: release.sh's own commit.
release_files=(RELEASES.md claude-plugin/.claude-plugin/plugin.json .claude-plugin/marketplace.json)

# The Maven command line after -Drevision: the publishing profile, the performance-* child projects left out (the
# record shows them run where needed), and the lighter categories off, as release.sh and verify.sh do. Since #48 the
# mutation gate off too, as in release.sh: the pre-release verify on record, which step 2 requires, ran it in full.
deploy_build=(-B -P 'soliscode-publish,it-no-performance,!soliscode-merge,!soliscode-iterate,!mutation' clean deploy)

# Prints why the version cannot be deployed, or nothing. The 0.* releases were never deployed, and the v1.0.* tags are the
# old org.soliscode:soliscode-parent's (maven-central.md, section 5).
version_refusal() {
    if [[ ! "$1" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
        echo "the version '$1' is not X.Y.Z"
    elif [[ "$1" =~ ^(0|1\.0)\. ]]; then
        echo "$1 is from before 1.1.0, the first release on Maven Central"
    fi
}

# Prints the commit a tag names on origin, or nothing. git ls-remote gives an annotated tag's peeled commit as <tag>^{}.
remote_tag_commit() {
    local out
    out=$(git ls-remote --tags origin "refs/tags/$1" "refs/tags/$1^{}") || die "cannot read the tags on origin"
    { grep -F "refs/tags/$1^{}" <<< "$out" || grep -F "refs/tags/$1" <<< "$out" || true; } | head -1 | cut -f1
}

# Checks the bundle the plugin staged (step 4): the five artifacts and nothing else, each with its POM and
# signatures, since #51 the SBOM on the parent, each jar with its sources and Javadoc jars, and an index.html in the documented ones' Javadoc. Prints
# each problem; succeeds when there is none.
bundle_problems() {
    python3 -I - "$1" "$2" "${published[*]}" "${documented[*]}" <<'EOF'
import sys, zipfile, io
bundle, version, published, documented = sys.argv[1], sys.argv[2], sys.argv[3].split(), sys.argv[4].split()
problems = []
with zipfile.ZipFile(bundle) as z:
    names = set(z.namelist())
    artifacts = {n.split("/")[2] for n in names if n.startswith("com/soliscode/") and n.count("/") >= 3}
    others = {n for n in names if not n.startswith("com/soliscode/")}
    for extra in sorted(artifacts - set(published)):
        problems.append(f"the bundle holds {extra}, which is never deployed")
    for other in sorted(others):
        problems.append(f"the bundle holds {other}, outside com/soliscode/")
    for a in published:
        base = f"com/soliscode/{a}/{version}/{a}-{version}"
        files = [base + ".pom"]
        if a == "soliscode-parent":
            files.append(base + "-cyclonedx.json")   # since #51, the SBOM of all five
        else:
            files += [base + ".jar", base + "-sources.jar", base + "-javadoc.jar"]
        for f in files:
            if f not in names:
                problems.append(f"the bundle lacks {f}")
            elif f + ".asc" not in names:
                problems.append(f"the bundle has no signature for {f}")
        # Nothing else under the artifact: no other version, no other file (Codex's review of #45). Each file may
        # come with its signature and the checksums the plugin writes, of the file and of the signature.
        sums = ("", ".md5", ".sha1", ".sha256", ".sha512")
        # The parent's Javadoc jar, empty, is allowed but not required: the profile's jar execution has no
        # packaging check, so a pom module attaches one too (maven-central.md, section 3).
        optional = [base + "-javadoc.jar"] if a == "soliscode-parent" else []
        allowed = {f + sig + s for f in files + optional for sig in ("", ".asc") for s in sums}
        for n in sorted(n for n in names if n.startswith(f"com/soliscode/{a}/") and not n.endswith("/")):
            if n not in allowed:
                problems.append(f"the bundle holds {n}, which is not one of {a} {version}'s files")
        if a in documented and base + "-javadoc.jar" in names:
            with zipfile.ZipFile(io.BytesIO(z.read(base + "-javadoc.jar"))) as j:
                if "index.html" not in j.namelist():
                    problems.append(f"{a}'s Javadoc jar has no index.html: the Javadoc gate's output was not packaged")
for p in problems:
    print(p)
sys.exit(1 if problems else 0)
EOF
}

main() {
    local dry_run="" version=""
    while [[ $# -gt 0 ]]; do
        case "$1" in
            --dry-run) dry_run=yes; shift ;;
            -*) die "unknown option '$1'. $usage" ;;
            *) [[ -z "$version" ]] || die "$usage"; version=$1; shift ;;
        esac
    done
    [[ -n "$version" ]] || die "$usage"
    local why
    why=$(version_refusal "$version")
    [[ -z "$why" ]] || die "$why"

    # 1. Nothing from the environment may change the build, no other build runs, and gpg is there to sign.
    [[ -z "${MAVEN_ARGS:-}" ]] || die "MAVEN_ARGS is set ('$MAVEN_ARGS'); Maven would add it to the build. Unset it."
    local var
    for var in MAVEN_OPTS JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS; do
        [[ "${!var:-}" != *-D* ]] || die "$var sets a property ('${!var}'), which the JVM passes to Maven and could change the build. Unset it."
    done
    if pgrep -f org.codehaus.plexus.classworlds.launcher.Launcher > /dev/null; then
        die "another Maven build is running; builds share the local repository. Wait for it."
    fi
    command -v gpg > /dev/null || die "gpg is not on the PATH; the profile soliscode-publish signs with it"

    local tag commit verified verified_tree before=""
    root=$(git rev-parse --show-toplevel)
    cd "$root"
    # shellcheck source=../lib/records.sh
    source "$root/scripts/lib/records.sh"
    tag="v$version"
    if [[ -n "$dry_run" ]]; then
        [[ -z "$(git status --porcelain)" ]] || die "the working copy is not clean (git status); a dry run builds HEAD"
        ! git rev-parse -q --verify "refs/tags/$tag" > /dev/null \
            || die "$tag exists: a dry run is for the next, unreleased version, so that it never installs a branch's build under a released one"
        # The lookup is its own assignment, so that a failed git ls-remote stops the script here: a die inside a
        # substitution in [[ ]] would exit only the substitution (Codex's review of #45)
        local on_origin
        on_origin=$(remote_tag_commit "$tag")
        [[ -z "$on_origin" ]] || die "$tag exists on origin: a dry run is for the next, unreleased version"
        commit=$(git rev-parse HEAD)
        verified=$commit
        verified_tree=$(git rev-parse 'HEAD^{tree}')
    else
        commit=$(git rev-parse -q --verify "refs/tags/$tag^{commit}") || die "no tag $tag here; release.sh makes it"
        local remote
        remote=$(remote_tag_commit "$tag")
        [[ -n "$remote" ]] || die "$tag is not on origin; release.sh pushes it (git push origin refs/tags/$tag)"
        [[ "$remote" == "$commit" ]] || die "$tag on origin names $remote, here $commit"
        # 2. The verify saw the release commit's parent; the release commit changes the release's files alone.
        verified=$(git rev-parse "$tag^")
        verified_tree=$(git rev-parse "$tag^^{tree}")
        local changed f allowed
        changed=$(git diff --name-only "$tag^" "$tag")
        while IFS= read -r f; do
            [[ -n "$f" ]] || continue
            allowed=""
            for a in "${release_files[@]}"; do [[ "$f" == "$a" ]] && allowed=yes; done
            [[ -n "$allowed" ]] || die "$tag changes $f from its parent; a release's commit changes only ${release_files[*]}"
        done <<< "$changed"
        before=$tag
    fi
    # Added in #55: the version is of the series the commit's own POM names, so that a tag of an earlier series can be
    # deployed again once main has moved on.
    local series
    series=$(release_series "$commit") || die "$version cannot be deployed (see above)"
    [[ "${version%.*}" == "$series" ]] || die "$version is not of the series $series, which the root POM of $(git rev-parse --short "$commit") names"

    # 2. A green pre-release verify on record for that tree.
    local record recorded since
    record="$(records_dir)/verified/$verified_tree"
    [[ -f "$record" ]] || die "no green verify on record for tree $verified_tree. Run scripts/verify.sh --release first."
    record_is_full "$record" || die "the verify on record for tree $verified_tree is a scoped one; run scripts/verify.sh --release"
    grep -qx 'category=release' "$record" || die "the verify on record for tree $verified_tree is a merge's; a deploy needs the pre-release one, scripts/verify.sh --release"
    recorded=$(sed -n 's/^performance=//p' "$record")
    if since=$(performance_needed "$verified_tree" "$before"); then
        [[ "$recorded" == "ran" ]] || die "the performance gate's code changed since $since, and the verify on record for tree $verified_tree did not run the performance-* child projects (${recorded:-no entry}). Run scripts/verify.sh --release."
    fi

    # 3. Build and upload, from a temporary worktree of the commit.
    # root and work are globals: the EXIT trap runs after main has returned
    work=$(mktemp -d "${TMPDIR:-/tmp}/soliscode-deploy.XXXXXX")
    # its own worktree alone: git worktree prune would also drop the record of another one that is out of reach for now (#54)
    trap 'git -C "$root" worktree remove --force "$work/tree" 2> /dev/null || true; rm -rf "$work"' EXIT
    git worktree add --detach "$work/tree" "$commit" > /dev/null
    echo "deploy.sh: building $version from $(git rev-parse --short "$commit")${dry_run:+ (a dry run)}, and uploading it to the Central Portal"
    # Since #51 with the timestamp release.sh built with, so that the files are the ones it compared.
    local status=0 timestamp
    timestamp=$(build_timestamp "$verified")
    (cd "$work/tree" && mvn -Drevision="$version" -Dproject.build.outputTimestamp="$timestamp" "${deploy_build[@]}") || status=$?

    # 4. The bundle, whether or not the Portal accepted it.
    local bundle="$work/tree/target/central-publishing/central-bundle.zip" problems=""
    if [[ -f "$bundle" ]]; then
        # A checker that fails without naming a problem (a damaged zip, a traceback on standard error) is a failed
        # check, never an empty list (Codex's review of #45)
        problems=$(bundle_problems "$bundle" "$version") \
            || problems=${problems:-"the bundle check could not complete (see its error above)"}
    else
        problems="no bundle was staged"
    fi
    local portal="https://central.sonatype.com/publishing/deployments"
    if [[ -n "$problems" ]]; then
        echo "deploy.sh: the bundle is wrong:" >&2
        echo "  ${problems//$'\n'/$'\n'  }" >&2
        die "if it was uploaded, Drop the deployment 'com.soliscode $version' at $portal; never publish it"
    fi
    [[ "$status" -eq 0 ]] || die "the build or the upload failed (Maven's exit $status); see its output. If a deployment was made, Drop it at $portal."

    # 5. Validated: the maintainer decides in the Portal.
    if [[ -n "$dry_run" ]]; then
        echo "deploy.sh: the dry run of $version passed the Portal's validation. Drop the deployment 'com.soliscode $version' at $portal."
    else
        echo "deploy.sh: $version passed the Portal's validation. Check the deployment 'com.soliscode $version' at $portal (its five components, the signatures, the POMs), then Publish it, or Drop it. A published release can never be changed or deleted."
    fi
}

# Sourced by its test for the helpers; run, it deploys.
if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
    main "$@"
fi
