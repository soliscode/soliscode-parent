#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# Publishes a release's Javadoc to the project's GitLab Pages site, built on this machine: the release's site is
# built in a worktree of its tag, its aggregate Javadoc is stored in the project's generic package registry, and a
# pipeline whose one job, pages (.gitlab-ci.yml), unpacks every stored version into the site
# (docs/design/reference/documentation.md, section 3). CI builds nothing. A child that publishes has a copy of this
# file, which soliscode:docs installs from the tag of its parent version. It needs glab (logged in), zip, curl and
# python3. --check prints what the project's settings would let it publish, and changes nothing. --store-only
# builds and stores the version, and starts no pipeline (for a project whose main has no .gitlab-ci.yml yet).
#
# Usage: scripts/publish-javadoc.sh [--check | --store-only] <version>

set -euo pipefail

die() { echo "publish-javadoc.sh: $*" >&2; exit 1; }
say() { echo "publish-javadoc.sh: $*"; }

# Why the project's settings refuse publishing, or nothing: a library's Javadoc is never readable more widely than
# its source. Arguments: the project's visibility, pages_access_level, package_registry_access_level and
# repository_access_level. Each of the source, the Pages site and the registry reaches everyone (3), logged-in users
# (2) or members (1); neither the site nor the registry may reach wider than the source, which a public project can
# keep members only (GitLab sets the repository's access apart from the project's visibility).
exposure_refusal() {
    local visibility=$1 pages=$2 registry=$3 repository=$4
    local level='^(disabled|private|enabled|public)$'
    # A value GitLab did not give, or one this check does not know, refuses: the check never passes blind.
    if [[ ! "$visibility" =~ ^(public|internal|private)$ ]]; then
        echo "GitLab gave no known visibility ('$visibility')"
    elif [[ ! "$pages" =~ $level || ! "$registry" =~ $level || ! "$repository" =~ $level ]]; then
        echo "GitLab gave no known Pages, package registry or repository access level" \
            "('$pages', '$registry', '$repository')"
    elif [[ "$repository" == disabled ]]; then
        echo "the repository is disabled for this project: there is no source to publish the Javadoc of"
    elif [[ "$registry" == disabled ]]; then
        echo "the package registry is disabled for this project: enable it, since the Javadoc is stored there"
    elif [[ "$pages" == disabled ]]; then
        echo "Pages is disabled for this project: enable it (Settings > General > Visibility) first"
    else
        local source site store
        source=$(reach "$visibility" "$repository")
        site=$(reach "$visibility" "$pages")
        store=$(reach "$visibility" "$registry")
        if (( site > source )); then
            echo "Pages is readable by $(reach_name "$site"), but the source by $(reach_name "$source")." \
                "Narrow Pages to match"
        elif (( store > source )); then
            echo "the package registry is readable by $(reach_name "$store"), but the source by" \
                "$(reach_name "$source"). Narrow the registry to match"
        fi
    fi
}

# How far a feature's access level reaches on a project of this visibility: 3 everyone, 2 logged-in users,
# 1 members. public is everyone; enabled is as far as the project's visibility; private is members.
reach() {
    case "$2" in
        public) echo 3 ;;
        private) echo 1 ;;
        *) case "$1" in public) echo 3 ;; internal) echo 2 ;; *) echo 1 ;; esac ;;
    esac
}

reach_name() {
    case "$1" in 3) echo everyone ;; 2) echo "logged-in users" ;; *) echo "members only" ;; esac
}

# Who can read the project's Pages site: everyone, or restricted (logged-in users or members, who an anonymous
# request is redirected to sign in for). Arguments: the project's visibility and pages_access_level; enabled means
# everyone only on a public project.
pages_audience() {
    if [[ "$2" == public || "$1" == public && "$2" == enabled ]]; then
        echo everyone
    else
        echo restricted
    fi
}

# The JSON field of standard input's object, read with Python (no jq is assumed).
json_field() {
    python3 -I -c 'import json, sys; v = json.load(sys.stdin).get(sys.argv[1]); print("" if v is None else v)' "$1"
}

# The versions of the generic packages named exactly javadoc, sorted, one per line, from glab's paginated output
# (one JSON array per page, one after the other).
javadoc_versions() {
    python3 -I -c '
import json, re, sys
text, decoder, at, found = sys.stdin.read(), json.JSONDecoder(), 0, set()
while True:
    while at < len(text) and text[at].isspace():
        at += 1
    if at >= len(text):
        break
    page, at = decoder.raw_decode(text, at)
    for package in page:
        if package.get("name") == "javadoc" and re.fullmatch(r"[0-9]+(\.[0-9]+)*", package.get("version", "")):
            found.add(package["version"])
for version in sorted(found, key=lambda v: [int(part) for part in v.split(".")]):
    print(version)
'
}

# The EXIT trap of a build: removes the temporary worktree, its entry under .git/worktrees/, and the work directory.
cleanup_root=""
cleanup_work=""
remove_worktree() {
    [[ -n "$cleanup_work" ]] || return 0
    git -C "$cleanup_root" worktree remove --force "$cleanup_work/src" > /dev/null 2>&1 || true
    git -C "$cleanup_root" worktree prune || true
    rm -rf "$cleanup_work"
}

# The HTTP status of a page, read without credentials and without following a redirect.
http_code() {
    curl -s -o /dev/null -w '%{http_code}' "$1"
}

main() {
    local check=false store_only=false
    case "${1:-}" in
        --check) check=true; shift ;;
        --store-only) store_only=true; shift ;;
    esac
    [[ $# -eq 1 ]] || die "Usage: scripts/publish-javadoc.sh [--check | --store-only] <version>"
    local version=$1
    [[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || die "'$version' is not a release version, such as 0.1.13"

    local root
    root=$(git rev-parse --show-toplevel)
    cd "$root"
    git rev-parse -q --verify "refs/tags/v$version" > /dev/null || die "there is no tag v$version"

    # The project, from the remote: git@gitlab.com:<path>.git or https://gitlab.com/<path>.git.
    local remote path encoded project
    remote=$(git remote get-url origin)
    path=$(sed -E -e 's#^(git@|ssh://git@|https://)gitlab\.com[:/]##' -e 's#\.git$##' <<< "$remote")
    [[ "$path" != "$remote" && "$path" =~ ^[A-Za-z0-9._/-]+$ ]] || die "origin ($remote) is not a gitlab.com project"
    encoded=${path//\//%2F}
    project=$(glab api "projects/$encoded") || die "glab could not read the project $path: is glab logged in?"

    local id visibility pages registry repository refusal
    id=$(json_field id <<< "$project")
    visibility=$(json_field visibility <<< "$project")
    pages=$(json_field pages_access_level <<< "$project")
    registry=$(json_field package_registry_access_level <<< "$project")
    repository=$(json_field repository_access_level <<< "$project")
    refusal=$(exposure_refusal "$visibility" "$pages" "$registry" "$repository")
    say "$path (id $id): visibility $visibility, Pages $pages (readable by $(pages_audience "$visibility" "$pages")),"\
        "package registry $registry, repository $repository: ${refusal:-may publish}"
    [[ -z "$refusal" ]] || die "refused: $refusal"
    [[ "$check" == false ]] || return 0

    [[ -z "${MAVEN_ARGS:-}" ]] || die "MAVEN_ARGS is set ('$MAVEN_ARGS'); Maven would add it to the build. Unset it."
    local var
    for var in MAVEN_OPTS JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS; do
        [[ "${!var:-}" != *-D* ]] || die "$var sets a property ('${!var}'), which the JVM passes to Maven. Unset it."
    done

    local stored
    stored=$(glab api --paginate "projects/$id/packages?package_type=generic&package_name=javadoc&per_page=100" \
        | javadoc_versions)
    if grep -qxF "$version" <<< "$stored"; then
        say "javadoc $version is stored already; deploying the stored versions"
    else
        # Builds share ~/.m2 and a build's target/, so never two at once.
        ! pgrep -f org.codehaus.plexus.classworlds.launcher.Launcher > /dev/null \
            || die "another Maven build is running; wait for it to finish"
        local work
        work=$(mktemp -d "${TMPDIR:-/tmp}/publish-javadoc.XXXXXX")
        local log="${TMPDIR:-/tmp}/publish-javadoc-$version.log"
        # The worktree goes whatever happens; the log stays, outside it, for a failed build. The trap calls a
        # function that reads the paths when it runs, so no path is parsed again as shell text.
        cleanup_root=$root
        cleanup_work=$work
        trap remove_worktree EXIT
        git worktree add -q --detach "$work/src" "v$version"
        say "building the site of v$version in $work/src (log: $log)"
        # package first: in this repository the site unpacks soliscode-build-tools, which a reactor build of it
        # must have packaged (MDEP-98); in a child it only builds the jars.
        (cd "$work/src" && mvn -B -Drevision="$version" package site) > "$log" 2>&1 \
            || { tail -40 "$log" >&2; die "the site build of v$version failed; its log: $log"; }
        local apidocs="$work/src/target/site/en/apidocs"
        [[ -f "$apidocs/index.html" ]] || die "the site has no Javadoc at target/site/en/apidocs"
        (cd "$apidocs" && zip -qr "$work/javadoc.zip" .)
        glab api --method PUT "projects/$id/packages/generic/javadoc/$version/javadoc.zip" \
            --input "$work/javadoc.zip" > /dev/null || die "the upload of javadoc $version failed"
        say "stored javadoc $version ($(du -h "$work/javadoc.zip" | cut -f1))"
        stored=$(printf '%s\n%s\n' "$stored" "$version" | sed '/^$/d' | sort -t. -k1,1n -k2,2n -k3,3n)
    fi
    [[ "$store_only" == false ]] || { say "stored; no pipeline started (--store-only)"; return 0; }
    local versions
    versions=$(tr '\n' ' ' <<< "$stored" | sed 's/ *$//')

    # A deployment with an older list must not finish after one with a newer list (the job's resource_group
    # serialises the jobs; this keeps a stale list from being queued).
    local status busy
    for status in created waiting_for_resource preparing pending running scheduled; do
        busy=$(glab api "projects/$id/pipelines?status=$status&per_page=1")
        [[ "$busy" == "[]" ]] || die "a pipeline of $path is $status; wait for it to finish"
    done

    # The previous deployment's id, whose probe file must be gone once this one is live (step 8).
    local url previous
    url=$(glab api "projects/$id/pages" 2> /dev/null | json_field url || true)
    url=${url%/}
    previous=$([[ -n "$url" ]] && curl -sf "$url/deployment.txt" || true)

    local body pipeline pid state=created waited=0
    body=$(python3 -I -c 'import json, sys; print(json.dumps({"ref": "main", "inputs": {"versions": sys.argv[1]}}))' \
        "$versions")
    pipeline=$(glab api --method POST "projects/$id/pipeline" -H "Content-Type: application/json" \
        --input - <<< "$body") || die "GitLab refused the pipeline"
    pid=$(json_field id <<< "$pipeline")
    say "pipeline $pid deploys javadoc $versions"
    while [[ "$state" =~ ^(created|waiting_for_resource|preparing|pending|running)$ ]]; do
        (( waited < 600 )) || die "pipeline $pid has not finished after ten minutes: $(json_field web_url <<< "$pipeline")"
        sleep 10
        waited=$((waited + 10))
        pipeline=$(glab api "projects/$id/pipelines/$pid")
        state=$(json_field status <<< "$pipeline")
    done
    [[ "$state" == success ]] || die "pipeline $pid ended $state: $(json_field web_url <<< "$pipeline")"

    # A green pipeline alone does not show the site works: read it as a stranger would. The newest version first,
    # retried, since Pages may serve the previous deployment for a while; then latest/, then the older versions,
    # which show that the redeploy kept them.
    local expected newest code page tries=0 deployed now
    url=$(glab api "projects/$id/pages" | json_field url)
    url=${url%/}
    [[ "$(pages_audience "$visibility" "$pages")" == everyone ]] && expected=200 || expected=302
    newest=$(tail -1 <<< "$stored")
    if [[ "$expected" == 200 ]]; then
        until [[ "$(curl -s "$url/deployment.txt")" == "$pid" ]]; do
            (( tries++ < 12 )) || die "$url/ does not serve pipeline $pid's deployment after two minutes"
            sleep 10
        done
    fi
    code=$(http_code "$url/$newest/index.html")
    [[ "$code" == "$expected" ]] || die "$url/$newest/index.html answered $code, not $expected"
    if [[ "$expected" == 200 ]]; then
        [[ "$(curl -s "$url/latest/VERSION")" == "$newest" ]] || die "$url/latest/ does not hold $newest"
    fi
    for page in latest/allclasses-index.html $(sed 's#[^ ]*#&/index.html#g' <<< "$versions"); do
        code=$(http_code "$url/$page")
        [[ "$code" == "$expected" ]] || die "$url/$page answered $code, not $expected"
    done
    if [[ "$expected" == 200 ]]; then
        # The whole site: what the job deployed must be what the registry holds now, so that no list taken
        # before the lock stays deployed; and a deployment replaces the site, so the previous probe is gone.
        deployed=$(curl -s "$url/versions.txt")
        now=$(glab api --paginate "projects/$id/packages?package_type=generic&package_name=javadoc&per_page=100" \
            | javadoc_versions)
        [[ "$deployed" == "$now" ]] \
            || die "the site holds $(tr '\n' ' ' <<< "$deployed")but the registry $(tr '\n' ' ' <<< "$now")(another publish?); run again"
        [[ "$(http_code "$url/deployment-$pid.txt")" == 200 ]] || die "this deployment's probe file is not served"
        if [[ "$previous" =~ ^[0-9]+$ ]]; then
            code=$(http_code "$url/deployment-$previous.txt")
            [[ "$code" == 404 ]] || die "the previous deployment's probe answered $code: the site was not replaced"
        fi
    fi
    say "published: $url/latest/ (versions: $versions; each answered $expected without credentials)"
}

if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
    main "$@"
fi
