#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The test of publish-javadoc.sh (docs/design/reference/documentation.md, section 3; github.md, section 2.7): its
# exposure check, exposure_refusal, on a table of a repository's settings (each refusal and the one pass); site_build,
# that the child projects that show the site build run no test build with it (#35); branch_refusal, the branch the
# workflow runs on (#36); javadoc_versions, which releases hold a stored version; site_versions, the number of
# versions the site keeps, read from the root POM (#41); and the script itself, against a stub of
# gh in a scratch repository: the workflow's start (gh workflow run given the default branch from the API and K), the
# lookup of its run by the publish's token, two publishes at the same time (#47), their runs in either order, each run
# made by the run: steps of .github/workflows/pages.yml itself, the limit on the run,
# the job's lines from its log and the advice when the job refuses the site, and step 8's reads of the site, against
# a small HTTP server of the test's own serving sites pages-site.sh lays out, with their timeouts (#38), each read with
# a query string of its own, and the probes: this deployment's must answer 200 and the previous one's 404.
# A build's cleanup leaves another worktree that is out of reach alone (#54).
# pages-site.sh has its own test, test-pages-site.sh. scripts/verify.sh runs it. The tables are arrays, not
# here-documents or here-strings, which Bash 3.2 writes to a temporary file: a shell that cannot would read no case
# and pass. A row is split by word splitting on |, which needs no file.
#
# Usage: scripts/tests/test-publish-javadoc.sh

set -euo pipefail

root=$(git rev-parse --show-toplevel)
# shellcheck source=../publish-javadoc.sh
source "$root/scripts/publish-javadoc.sh"

# visibility|Pages build type (none: Pages not set up)|the expected verdict: pass, or words of the refusal. An empty
# field is a value GitHub did not give.
refusal_cases=(
    "public|workflow|pass"
    "private|workflow|the repository is private"
    "internal|workflow|the repository is internal"
    "private|legacy|the repository is private"
    "public|none|Pages is not set up"
    "public|legacy|Pages is built from a branch"
    "public||no known Pages build type"
    "public|other|no known Pages build type ('other')"
    "|workflow|no known visibility"
    "secret|workflow|no known visibility ('secret')"
)

# The fields of a row, into the array fields; an empty field stays, and a missing last one reads as empty.
split_row() {
    local IFS='|'
    set -f
    # shellcheck disable=SC2206 # splitting on | is the point
    fields=($1)
    set +f
}

failures=0
ran=0
for row in "${refusal_cases[@]}"; do
    split_row "$row"
    visibility=${fields[0]:-} build=${fields[1]:-} expected=${fields[2]:-}
    ran=$((ran + 1))
    refusal=$(exposure_refusal "$visibility" "$build")
    if [[ "$expected" == pass && -n "$refusal" ]] || [[ "$expected" != pass && "$refusal" != *"$expected"* ]]; then
        echo "FAIL: exposure_refusal '$visibility' '$build': expected $expected, got '${refusal:-pass}'" >&2
        failures=$((failures + 1))
    fi
done

# The site build's line, site_build, is the one the child project publish-javadoc-build builds with and checks runs
# no test (#35): its invoker.goals, the one line that sets them; and since #37 the first build of
# publish-javadoc-exclusions, which checks what the published Javadoc leaves out.
for project_goals in "publish-javadoc-build|invoker.goals" "publish-javadoc-exclusions|invoker.goals.1"; do
    project=${project_goals%%|*} key=${project_goals#*|}
    goals=$(grep -E "^${key//./\\.} *=" "$root/soliscode-parent-it/src/it/$project/invoker.properties" \
        | sed -E 's/^[^=]*= *//; s/ *$//')
    ran=$((ran + 1))
    if [[ -z "$goals" || "$goals" != "${site_build[*]}" ]]; then
        echo "FAIL: site_build is '${site_build[*]}', but $project builds with '$goals'" >&2
        failures=$((failures + 1))
    fi
done

# branch_refusal on branch names (#36): any name GitHub gives passes, as it is; only none refuses.
branch_cases=(
    "main|pass"
    "master|pass"
    "release/1.2+docs|pass"
    "|no default branch"
)
for row in "${branch_cases[@]}"; do
    split_row "$row"
    name=${fields[0]:-} expected=${fields[1]:-}
    ran=$((ran + 1))
    refusal=$(branch_refusal "$name")
    if [[ "$expected" == pass && -n "$refusal" ]] || [[ "$expected" != pass && "$refusal" != *"$expected"* ]]; then
        echo "FAIL: branch_refusal '$name': expected $expected, got '${refusal:-pass}'" >&2
        failures=$((failures + 1))
    fi
done

# javadoc_versions on two pages of releases: a release counts only with an uploaded asset named for its own tag,
# and not as a draft.
ran=$((ran + 1))
pages_json='[{"tag_name": "v0.1.9", "assets": [{"name": "javadoc-0.1.9.zip", "state": "uploaded"}]},'
pages_json+=' {"tag_name": "v0.1.10", "assets": [{"name": "javadoc-0.1.10.zip", "state": "uploaded"}]},'
pages_json+=' {"tag_name": "v0.1.11", "assets": [{"name": "javadoc-0.1.10.zip", "state": "uploaded"}]},'
pages_json+=' {"tag_name": "v0.1.12", "draft": true, "assets": [{"name": "javadoc-0.1.12.zip", "state": "uploaded"}]}]'
pages_json+=$'\n[{"tag_name": "v0.1.13", "assets": [{"name": "javadoc-0.1.13.zip", "state": "starter"}]},'
pages_json+=' {"tag_name": "v0.1.14", "assets": [{"name": "javadoc-0.1.14.zip.bak"}]},'
pages_json+=' {"tag_name": "0.1.15", "assets": [{"name": "javadoc-0.1.15.zip"}]},'
pages_json+=' {"tag_name": "v0.1.16", "assets": null}, {"tag_name": "v1.0.0", "assets": [{"name": "javadoc-1.0.0.zip"}]}]'
got=$(javadoc_versions <<< "$pages_json" | tr '\n' ' ')
if [[ "$got" != "0.1.9 0.1.10 1.0.0 " ]]; then
    echo "FAIL: javadoc_versions gave '$got'" >&2
    failures=$((failures + 1))
fi

# Versions equal as numbers come in one order, that of their text, not in a set's, which changes from run to run (#47).
ran=$((ran + 1))
pages_json=$(for v in 1.1 1.001 1.00001 1.01 1.0001; do
    printf '[{"tag_name": "v%s", "assets": [{"name": "javadoc-%s.zip"}]}]\n' "$v" "$v"
done)
got=$(javadoc_versions <<< "$pages_json" | tr '\n' ' ')
if [[ "$got" != "1.00001 1.0001 1.001 1.01 1.1 " ]]; then
    echo "FAIL: javadoc_versions on versions equal as numbers gave '$got'" >&2
    failures=$((failures + 1))
fi

# The script itself, run against a stub of gh in a scratch repository whose origin is a GitHub repository whose
# default branch is release/1.2+docs (#36): the branch GitHub gives reaches gh workflow run, --check prints it, and
# a repository with none is refused before any run. The version is stored already, so no build runs; without a
# Pages URL the stub refuses to start the workflow, so the script stops there. The stub is written line by line,
# not from a here-document. What it is given: STUB_BRANCH (JSON), STUB_VISIBILITY, STUB_HAS_PAGES, STUB_BUILD,
# STUB_PAGES (the site's URL), STUB_STORED (the versions on releases), STUB_LATER (the versions on them from the
# workflow's start on), STUB_RUN (this publish's run id, 7 if not set), STUB_RACE (the runs GitHub makes at the
# workflow's start, in order, each <dispatch file>:<run id>, "mine" for this publish's; none where it is not set),
# STUB_LOOKUP (other: only another publish's run is listed), STUB_WATCH (hang: the run never ends) and STUB_STATE
# (the run's conclusion). It records gh workflow run's arguments in dispatch and a cancel in cancelled.
stubs=$(mktemp -d "${TMPDIR:-/tmp}/test-publish-javadoc-stubs.XXXXXX")
trap 'rm -rf "$stubs"' EXIT
mkdir -p "$stubs/bin" "$stubs/repo" "$stubs/no-hooks"
gh_stub=(
    '#!/usr/bin/env bash'
    'repo=soliscode/soliscode-market run=${STUB_RUN:-7}'
    'case "$*" in'
    '    "api repos/$repo")'
    '        printf "{\"visibility\": \"%s\", \"has_pages\": %s, \"default_branch\": %s}\n" "${STUB_VISIBILITY:-public}" "${STUB_HAS_PAGES:-true}" "$STUB_BRANCH" ;;'
    '    "api repos/$repo/pages") printf "{\"build_type\": \"%s\", \"html_url\": \"%s/\"}\n" "${STUB_BUILD:-workflow}" "$STUB_PAGES" ;;'
    '    "api repos/$repo/commits/v"*" --jq .sha") [[ -n "$STUB_TAG_SHA" ]] && echo "$STUB_TAG_SHA" || exit 1 ;;'
    '    "release view v"*" --repo $repo") ;;'
    '    "release upload v"*" --repo $repo") touch "$STUB_DIR/uploaded" ;;'
    '    "api --paginate repos/$repo/releases?per_page=100")'
    '        list=${STUB_STORED:-0.1.15}; [[ ! -f "$STUB_DIR/later" ]] || list=$(cat "$STUB_DIR/later"); [[ ! -f "$STUB_DIR/uploaded" ]] || list=$STUB_STORED_AFTER'
    '        sep=""; printf "["; for v in $list; do printf "%s{\"tag_name\": \"v%s\", \"assets\": [{\"name\": \"javadoc-%s.zip\", \"state\": \"uploaded\"}]}" "$sep" "$v" "$v"; sep=", "; done; echo "]" ;;'
    '    "workflow run pages.yml --repo $repo "*) printf "%s\n" "$@" > "$STUB_DIR/dispatch"; [[ -n "$STUB_PAGES" ]] || exit 1'
    '        [[ -z "$STUB_LATER" ]] || echo "$STUB_LATER" > "$STUB_DIR/later"'
    '        for job in $STUB_RACE; do'
    '            file=${job%%:*}; [[ "$file" != mine ]] || file=$STUB_DIR/dispatch'
    '            python3 -I "$STUB_DIR/job.py" "$STUB_DIR" "$STUB_WORKFLOW" "$file" "${job#*:}" "${STUB_PAGES##*/}" || exit 1'
    '        done ;;'
    '    "release download v"*" --repo $repo --pattern javadoc-"*".zip --dir "*) cp "$STUB_DIR/zips/$7" "$9/" ;;'
    '    "run list --repo $repo --workflow pages.yml --event workflow_dispatch --json databaseId,displayTitle --limit 50")'
    '        token=$(sed -n "s/^token=//p" "$STUB_DIR/dispatch")'
    '        if [[ "$STUB_LOOKUP" == other ]]; then echo "[{\"databaseId\": 5, \"displayTitle\": \"pages 0123456789abcdef\"}]"'
    '        else echo "[{\"databaseId\": 5, \"displayTitle\": \"pages 0123456789abcdef\"}, {\"databaseId\": $run, \"displayTitle\": \"pages $token\"}]"; fi ;;'
    '    "run watch $run --repo $repo --exit-status --interval "*)'
    '        [[ "$STUB_WATCH" != hang ]] || exec sleep 30'
    '        [[ "${STUB_STATE:-success}" == success ]] ;;'
    '    "run view $run --repo $repo --json status,conclusion,url") echo "{\"status\": \"completed\", \"conclusion\": \"${STUB_STATE:-success}\", \"url\": \"stub\"}" ;;'
    '    "run view $run --repo $repo --json status --jq .status") [[ "$STUB_WATCH" == hang ]] && echo in_progress || echo completed ;;'
    '    "run view $run --repo $repo --log") [[ -f "$STUB_DIR/log" ]] && cat "$STUB_DIR/log" || exit 1 ;;'
    '    "run cancel $run --repo $repo") touch "$STUB_DIR/cancelled" ;;'
    '    *) echo "gh stub: unexpected $*" >&2; exit 1 ;;'
    'esac'
)
printf '%s\n' "${gh_stub[@]}" > "$stubs/bin/gh"
printf '#!/usr/bin/env bash\nmkdir -p target/site/en/apidocs && echo "<html/>" > target/site/en/apidocs/index.html\nexit "${STUB_MVN_EXIT:-0}"\n' \
    > "$stubs/bin/mvn"
printf '#!/usr/bin/env bash\nexit 1\n' > "$stubs/bin/pgrep"
chmod +x "$stubs/bin/gh" "$stubs/bin/mvn" "$stubs/bin/pgrep"
# A run of the workflow (#47), as GitHub makes it: job.py <stubs> <pages.yml> <dispatch> <run id> <site> runs the run:
# steps of the workflow file, each in a bash of its own as GitHub starts one, in a fresh checkout with this
# repository's scripts, with the env: values that are an input (from the dispatch) or the token, and puts the site
# they lay out in place of $stubs/site/<site>. With --steps <pages.yml> it prints the steps' names instead, and with
# --step <pages.yml> <name> it runs that one alone, in the environment it is given. The stub of gh calls it at the
# workflow's start. Written line by line, not from a here-document.
workflow_file=$root/.github/workflows/pages.yml
job_py=(
    'import os, re, shutil, subprocess, sys, tempfile'
    'def steps(path):'
    '    found, name, block, indent = [], None, None, 0'
    '    for line in open(path).read().split("\n"):'
    '        if block is not None:'
    '            if not line.strip() or len(line) - len(line.lstrip()) > indent:'
    '                block.append(line)'
    '                continue'
    '            block = None'
    '        if re.match(r"      - ", line):'
    '            name = None'
    '        match = re.match(r"      - name: (.*)", line)'
    '        if match:'
    '            name = match.group(1)'
    '        match = re.match(r"( +)run: (.*)", line)'
    '        if match:'
    '            indent = len(match.group(1))'
    '            block = [] if match.group(2) == "|" else [match.group(2)]'
    '            found.append((name, block))'
    '    return [(name, "\n".join(lines)) for name, lines in found]'
    'def bash(text, **options):'
    '    return subprocess.run(["bash", "--noprofile", "--norc", "-eo", "pipefail", "-c", text], **options).returncode'
    'if sys.argv[1] == "--steps":'
    '    print("|".join(str(name) for name, _ in steps(sys.argv[2])))'
    '    sys.exit(0)'
    'if sys.argv[1] == "--step":'
    '    sys.exit(bash(dict(steps(sys.argv[2]))[sys.argv[3]]))'
    'stubs, workflow, dispatch, run, site = sys.argv[1:]'
    'inputs = dict(line.split("=", 1) for line in open(dispatch).read().split("\n") if "=" in line)'
    'work = tempfile.mkdtemp(dir=stubs)'
    'os.symlink(os.path.join(stubs, "scripts"), os.path.join(work, "scripts"))'
    'env = dict(os.environ, GITHUB_REPOSITORY="soliscode/soliscode-market", GITHUB_RUN_ID=run, RUNNER_TEMP=os.path.join(work, "temp"))'
    'os.mkdir(env["RUNNER_TEMP"])'
    'for name, value in re.findall(r"^ +([A-Z_]+): \$\{\{ inputs\.(\w+) \}\}$", open(workflow).read(), re.M):'
    '    env[name] = inputs[value]'
    'for name, text in steps(workflow):'
    '    if bash(text, cwd=work, env=env, stdout=subprocess.DEVNULL) != 0:'
    '        sys.exit("job.py: the step %s of run %s failed" % (name, run))'
    'target = os.path.join(stubs, "site", site)'
    'shutil.rmtree(target, ignore_errors=True)'
    'os.rename(os.path.join(work, "public"), target)'
)
printf '%s\n' "${job_py[@]}" > "$stubs/job.py"
ln -s "$root/scripts" "$stubs/scripts"
# The scratch repository is on trunk, a branch GitHub's answer does not name, so that the branch the run is started on
# can only come from GitHub's default_branch, not from the local checkout.
git -C "$stubs/repo" init -q
git -C "$stubs/repo" symbolic-ref HEAD refs/heads/trunk
# The developer's own git hooks (a global core.hooksPath) and signing stay out of it.
git -C "$stubs/repo" -c user.name=test -c user.email=test@example.com -c commit.gpgsign=false \
    -c core.hooksPath="$stubs/no-hooks" commit -q --allow-empty -m test
git -C "$stubs/repo" -c tag.gpgSign=false tag v0.1.15
git -C "$stubs/repo" -c tag.gpgSign=false tag v0.1.14
git -C "$stubs/repo" -c tag.gpgSign=false tag v0.1.12
# The scratch repository's root POM, which site_versions reads from the working copy (#41): K is set by stub_keep.
stub_keep() {
    if [[ -n "$1" ]]; then
        printf '<project xmlns="http://maven.apache.org/POM/4.0.0"><properties><soliscode.javadoc.site.versions>%s</soliscode.javadoc.site.versions></properties></project>\n' "$1"
    else
        printf '<project xmlns="http://maven.apache.org/POM/4.0.0"><properties/></project>\n'
    fi > "$stubs/repo/pom.xml"
}
stub_keep ""
git -C "$stubs/repo" remote add origin git@github.com:soliscode/soliscode-market.git
# Runs the script in the scratch repository with GitHub's default_branch $1 (JSON: "release/1.2+docs", or null), and
# the script's arguments after it; its output goes to $stubs/out. The script is sourced and main called with the
# site's timeouts, the run's lookup and its limit cut to seconds, which no environment variable sets. A run that has
# not ended after 60 seconds (a wait with no limit) is killed, and says so in the output, so that it fails its case
# instead of hanging the test.
stub_limit=(python3 -I -c '
import subprocess, sys
try:
    sys.exit(subprocess.run(sys.argv[2:], timeout=float(sys.argv[1])).returncode)
except subprocess.TimeoutExpired:
    print("test-publish-javadoc.sh: the run did not end in %s seconds and was killed" % sys.argv[1])
    sys.exit(1)' 60)
run_stubbed() {
    local branch=$1
    shift
    rm -f "$stubs/dispatch" "$stubs/cancelled" "$stubs/uploaded" "$stubs/later"
    (cd "$stubs/repo" && "${stub_limit[@]}" env -u MAVEN_ARGS -u MAVEN_OPTS -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS -u JDK_JAVA_OPTIONS \
        PATH="$stubs/bin:$PATH" STUB_DIR="$stubs" STUB_BRANCH="$branch" STUB_VISIBILITY="${STUB_VISIBILITY:-}" \
        STUB_HAS_PAGES="${STUB_HAS_PAGES:-}" STUB_BUILD="${STUB_BUILD:-}" STUB_PAGES="${STUB_PAGES:-}" \
        STUB_STORED="${STUB_STORED:-}" STUB_STORED_AFTER="${STUB_STORED_AFTER:-}" STUB_TAG_SHA="${STUB_TAG_SHA:-}" \
        STUB_LATER="${STUB_LATER:-}" STUB_RUN="${STUB_RUN:-}" STUB_RACE="${STUB_RACE:-}" STUB_WORKFLOW="$workflow_file" \
        STUB_LOOKUP="${STUB_LOOKUP:-}" \
        STUB_WATCH="${STUB_WATCH:-}" STUB_STATE="${STUB_STATE:-}" STUB_RUN_LIMIT="${STUB_RUN_LIMIT:-20}" \
        bash -c 'source "$1"; shift
            site_connect_timeout=1 site_max_time=2 site_poll_limit=4 site_poll_interval=1
            run_poll_interval=0 run_lookup_tries=3 run_limit=$STUB_RUN_LIMIT
            main "$@"' publish-javadoc "$root/scripts/publish-javadoc.sh" "$@") > "$stubs/out" 2>&1 || true
}
# Whether gh workflow run was given --ref $1 and K, $2, no list of versions (#47), and a token of 16 hex digits.
dispatched() {
    [[ -f "$stubs/dispatch" ]] && python3 -I -c '
import re, sys
args = open(sys.argv[1]).read().split("\n")[:-1]
ok = args[args.index("--ref") + 1] == sys.argv[2] and "keep=" + sys.argv[3] in args and not any(a.startswith("versions=") for a in args)
ok = ok and any(re.fullmatch(r"token=[0-9a-f]{16}", a) for a in args)
sys.exit(0 if ok else 1)' "$stubs/dispatch" "$1" "$2"
}
ran=$((ran + 1))
run_stubbed '"release/1.2+docs"' 0.1.15
if ! dispatched "release/1.2+docs" 3; then
    echo "FAIL: a publish on release/1.2+docs did not start the workflow there with K, 3:" \
        "$(cat "$stubs/dispatch" 2> /dev/null) $(tail -3 "$stubs/out")" >&2
    failures=$((failures + 1))
fi
ran=$((ran + 1))
run_stubbed '"release/1.2+docs"' --check 0.1.15
if ! grep -qxF 'publish-javadoc.sh: workflow branch: release/1.2+docs' "$stubs/out" \
    || ! grep -qF 'soliscode/soliscode-market: visibility public, Pages workflow' "$stubs/out" || [[ -f "$stubs/dispatch" ]]; then
    echo "FAIL: --check on release/1.2+docs did not print the branch, or started a run: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
ran=$((ran + 1))
run_stubbed null 0.1.15
if ! grep -q 'refused: GitHub gave no default branch' "$stubs/out" || [[ -f "$stubs/dispatch" ]]; then
    echo "FAIL: a repository with no default branch was not refused before the run: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
# The settings the script reads reach exposure_refusal: Pages not set up, built from a branch, a private repository.
# name|settings|words of the refusal
settings_cases=(
    "no Pages|STUB_HAS_PAGES=false|refused: Pages is not set up"
    "Pages from a branch|STUB_BUILD=legacy|refused: Pages is built from a branch"
    "a private repository|STUB_VISIBILITY=private|refused: the repository is private"
)
for row in "${settings_cases[@]}"; do
    split_row "$row"
    name=${fields[0]:-} setting=${fields[1]:-} want=${fields[2]:-}
    for mode in --check ""; do
        ran=$((ran + 1))
        export "${setting?}"
        # shellcheck disable=SC2086 # an empty mode is no argument
        run_stubbed '"main"' $mode 0.1.15
        unset "${setting%%=*}"
        if ! grep -qF "$want" "$stubs/out" || [[ -f "$stubs/dispatch" ]]; then
            echo "FAIL: $name ${mode:-in a publish}: wanted '$want' and no run: $(cat "$stubs/out")" >&2
            failures=$((failures + 1))
        fi
    done
done

# The sites the reads run against, laid out by pages-site.sh itself under the local sh, with run id 7, from small
# zips of each version (an index page and a deep link, each naming its version), so that step 8 is shown to accept
# what the job deploys. A variant changes one thing in a copy.
mkdir -p "$stubs/zips"
for v in 0.1.13 0.1.14 0.1.15; do
    mkdir -p "$stubs/javadoc-$v"
    printf '<html>%s</html>\n' "$v" > "$stubs/javadoc-$v/index.html"
    printf '<html>classes of %s</html>\n' "$v" > "$stubs/javadoc-$v/allclasses-index.html"
    (cd "$stubs/javadoc-$v" && zip -qr "$stubs/zips/javadoc-$v.zip" .)
done
# Lays out the site of the versions $2... as $stubs/site/$1, deployed by run LAYOUT_RUN, 7 if it is not set.
lay_out() {
    local base=$1
    shift
    rm -rf "$stubs/layout"
    mkdir -p "$stubs/layout" "$stubs/site"
    (cd "$stubs/layout" && GITHUB_RUN_ID=${LAYOUT_RUN:-7} GITHUB_REPOSITORY=soliscode/soliscode-market \
        sh "$root/scripts/pages-site.sh" "$stubs/zips" "$@" > /dev/null) \
        || { echo "test-publish-javadoc.sh: pages-site.sh could not lay out $base" >&2; exit 1; }
    mv "$stubs/layout/public" "$stubs/site/$base"
}
for base in ok twice post late version list; do lay_out "$base" 0.1.15; done
lay_out flip-two 0.1.14 0.1.15
lay_out flip-three 0.1.13 0.1.14 0.1.15
lay_out flip-short 0.1.15
# Another publish's sites (#47): one deployed by run 8 that misses 0.1.15, and the two that swap serves.
LAYOUT_RUN=8 lay_out flip-behind 0.1.13 0.1.14
LAYOUT_RUN=6 lay_out unreplaced 0.1.14 0.1.15
lay_out swap 0.1.13 0.1.14
LAYOUT_RUN=8 lay_out swap-after 0.1.14 0.1.15
for variant in wrong elsewhere version noprobe oldprobe late; do cp -R "$stubs/site/flip-two" "$stubs/site/flip-$variant"; done
sed 's#\.\./0\.1\.15/#../0.1.14/#g' "$stubs/site/flip-two/latest/allclasses-index.html" > "$stubs/site/flip-wrong/latest/allclasses-index.html"
sed 's#\.\./0\.1\.15/#../0.1.14/#g' "$stubs/site/flip-two/latest/index.html" > "$stubs/site/flip-elsewhere/latest/index.html"
printf '0.1.14\n' > "$stubs/site/flip-version/latest/VERSION"
rm "$stubs/site/flip-noprobe/deployment-7.txt"
: > "$stubs/site/flip-oldprobe/deployment-6.txt"
mkdir -p "$stubs/site/empty" "$stubs/site/bad"
printf 'oops\n' > "$stubs/site/bad/deployment.txt"

# The site's reads (#38), against a threaded HTTP server of the test's own on a free local port. The first part of
# a path picks how it answers: ok serves $stubs/site/ok/, empty has no files, bad holds a deployment.txt with no id,
# error answers 503, redirect 302, stall and stallwait stall every request, twice stalls the first two requests to
# each of its paths, late every request after the first, post stalls on index.html, version on latest/VERSION and
# list on versions.txt; flip-* answers its first deployment.txt with 6, a previous deployment's id, and 7 after it.
# swap does so too, and serves swap-after from the first request for its latest/VERSION on, as when another publish's
# deployment replaces the site while it is read (#47).
# A directory is served as Pages serves one: without its slash, a 301 to it; with it, its index.html. A stall lasts
# 15 seconds, well above the cut timeouts, then answers a body no assertion takes, so a timeout removed fails the
# test instead of hanging it. The query string is not part of the path; every request but /count/ is logged, with
# it, in $stubs/requests. /count/<path> answers how many requests <path> saw. Written line by line, not from a
# here-document.
server_py=(
    'import http.server, os, sys, threading, time'
    'root, portfile, logfile = sys.argv[1], sys.argv[2], sys.argv[3]'
    'seen, lock = {}, threading.Lock()'
    'class Handler(http.server.BaseHTTPRequestHandler):'
    '    def log_message(self, *args):'
    '        pass'
    '    def answer(self, code, body, location=None):'
    '        try:'
    '            self.send_response(code)'
    '            if location:'
    '                self.send_header("Location", location)'
    '            self.send_header("Content-Length", str(len(body)))'
    '            self.end_headers()'
    '            self.wfile.write(body)'
    '        except OSError:'
    '            pass'
    '    def do_GET(self):'
    '        if self.path.startswith("/count/"):'
    '            with lock:'
    '                return self.answer(200, str(seen.get(self.path[6:], 0)).encode())'
    '        path_only = self.path.partition("?")[0]'
    '        with lock:'
    '            seen[path_only] = count = seen.get(path_only, 0) + 1'
    '            with open(logfile, "a") as f:'
    '                f.write(self.path + "\n")'
    '        base, _, rest = path_only[1:].partition("/")'
    '        stalls = {"post": rest.endswith("index.html"), "version": rest == "latest/VERSION", "list": rest == "versions.txt"}'
    '        stalls["twice"], stalls["late"] = count <= 2, count > 1'
    '        if base in ("stall", "stallwait") or stalls.get(base, False):'
    '            time.sleep(15)'
    '            return self.answer(200, b"stalled")'
    '        if base == "error":'
    '            return self.answer(503, b"unavailable")'
    '        if base == "redirect":'
    '            return self.answer(302, b"", "https://github.com/login")'
    '        if base == "swap" and rest != "latest/VERSION" and not seen.get("/swap/latest/VERSION"):'
    '            pass'
    '        elif base == "swap":'
    '            base = "swap-after"'
    '        if base.startswith(("flip", "swap")) and path_only.startswith(("/flip", "/swap/")) and rest == "deployment.txt" and count == 1:'
    '            return self.answer(200, b"6\n")'
    '        path = os.path.join(root, base, rest)'
    '        if os.path.isdir(path) and not path_only.endswith("/"):'
    '            return self.answer(301, b"", path_only + "/")'
    '        if os.path.isdir(path):'
    '            path = os.path.join(path, "index.html")'
    '        if os.path.isfile(path):'
    '            with open(path, "rb") as f:'
    '                return self.answer(200, f.read())'
    '        self.answer(404, b"not found")'
    'server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Handler)'
    'server.daemon_threads = True'
    'with open(portfile + ".tmp", "w") as f:'
    '    f.write(str(server.server_address[1]))'
    'os.rename(portfile + ".tmp", portfile)'
    'server.serve_forever()'
)
printf '%s\n' "${server_py[@]}" > "$stubs/server.py"
python3 -I "$stubs/server.py" "$stubs/site" "$stubs/port" "$stubs/requests" &
server_pid=$!
# Out of the job table, so that its end at the test's exit prints nothing.
disown "$server_pid"
trap 'kill "$server_pid" 2> /dev/null || true; rm -rf "$stubs"' EXIT
for _ in $(seq 50); do
    [[ -f "$stubs/port" ]] && break
    sleep 0.1
done
[[ -f "$stubs/port" ]] || { echo "test-publish-javadoc.sh: the test's HTTP server did not start" >&2; exit 1; }
site="http://127.0.0.1:$(cat "$stubs/port")"
# The server is on loopback: a proxy of the developer's environment must not take the test's requests.
export NO_PROXY="127.0.0.1,localhost${NO_PROXY:+,$NO_PROXY}" no_proxy="127.0.0.1,localhost${no_proxy:+,$no_proxy}"
now() { python3 -I -c 'import time; print(time.monotonic())'; }

# A helper's call, in a subshell with the timeouts cut: its standard output in out, its error in err, its status in
# status. The arguments are the command.
# The limits are read_limits (connect, total, the wait's limit and interval), and the call runs in a bash of its own
# under the same 60-second limit as a stubbed run, so that a wait whose deadline is lost fails instead of hanging.
read_limits="1 2 10 1"
read_site() {
    status=0
    # shellcheck disable=SC2086 # read_limits is four words
    out=$("${stub_limit[@]}" bash -c 'source "$1"
        site_connect_timeout=$2 site_max_time=$3 site_poll_limit=$4 site_poll_interval=$5
        shift 5
        "$@"' read-site "$root/scripts/publish-javadoc.sh" $read_limits "$@" 2> "$stubs/err") || status=$?
    err=$(cat "$stubs/err")
}
# name|the command|expected status: 0 or fail|expected output (0), or words of the error (fail)
site_cases=(
    "http_code served|http_code $site/ok/0.1.15/index.html|0|200"
    "http_code missing|http_code $site/ok/none.html|0|404"
    "http_code stalled|http_code $site/stall/0.1.15/index.html|fail|$site/stall/0.1.15/index.html did not answer: it timed out"
    "site_text served|site_text $site/ok/deployment.txt|0|7"
    "site_text stalled|site_text $site/stall/versions.txt|fail|$site/stall/versions.txt did not answer: it timed out"
    "previous none|previous_deployment|0|"
    "previous served|previous_deployment $site/ok|0|7"
    "previous 404|previous_deployment $site/empty|0|"
    "previous no id|previous_deployment $site/bad|fail|$site/bad/deployment.txt answered 200"
    "previous 503|previous_deployment $site/error|fail|$site/error/deployment.txt answered 503"
    "previous redirect|previous_deployment $site/redirect|fail|$site/redirect/deployment.txt answered 302"
    "previous stalled|previous_deployment $site/stall|fail|$site/stall/deployment.txt did not answer: it timed out"
    "await served|await_deployment $site/ok 7|0|7"
    "await stalled twice|await_deployment $site/twice 7|0|7"
)
for row in "${site_cases[@]}"; do
    split_row "$row"
    name=${fields[0]:-} expected=${fields[2]:-} want=${fields[3]:-}
    # shellcheck disable=SC2206 # the command's words, split on spaces
    call=(${fields[1]:-})
    [[ "$name" != "previous none" ]] || call=(previous_deployment "")
    ran=$((ran + 1))
    read_site "${call[@]}"
    if [[ "$expected" == 0 && ( "$status" != 0 || "$out" != "$want" ) ]] \
        || [[ "$expected" == fail && ( "$status" == 0 || "$err" != *"$want"* ) ]]; then
        echo "FAIL: $name: expected $expected '$want', got status $status, output '$out', error '$err'" >&2
        failures=$((failures + 1))
    fi
done
# The path that stalls twice was read a third time: only a wait that counts a timed-out read as a try gets there.
ran=$((ran + 1))
if [[ "$(curl -s "$site/count/twice/deployment.txt")" -lt 3 ]]; then
    echo "FAIL: await_deployment on $site/twice did not read it again after it timed out" >&2
    failures=$((failures + 1))
fi
# The wait on a site that always stalls fails, naming it, after two reads or more, within its limit and a 2-second
# margin. Its path, stallwait, is read by no other case, so the count is the wait's own. It runs with a .curlrc that
# retries every failure, which the script's reads must ignore: a retry would start each try's timeout again. The
# read's timeout, 5 seconds, is above the margin, and the second read starts with 2 seconds left: a wait that did
# not cut the read to the time left would end 3 seconds late.
ran=$((ran + 1))
started=$(now)
mkdir -p "$stubs/curl-home"
printf '%s\n' '--retry 3' '--retry-all-errors' '--retry-delay 0' > "$stubs/curl-home/.curlrc"
CURL_HOME="$stubs/curl-home" HOME="$stubs/curl-home" read_limits="1 5 8 1" read_site await_deployment "$site/stallwait" 7
out="$out$err"
took=$(python3 -I -c 'import sys, time; print(time.monotonic() - float(sys.argv[1]))' "$started")
reads=$(curl -s "$site/count/stallwait/deployment.txt")
if [[ "$status" == 0 || "$out" != *"$site/stallwait/deployment.txt does not hold run 7's deployment"*"timed out"* ]] \
    || (( reads < 2 )) || ! python3 -I -c 'import sys; sys.exit(0 if float(sys.argv[1]) <= 10 else 1)' "$took"; then
    echo "FAIL: await_deployment on a stalled site: status $status, $reads reads, ${took}s, '$out'" >&2
    failures=$((failures + 1))
fi

# The publish itself uses them: with a site that stalls everywhere it fails on the previous deployment.txt before
# the run; with one that stalls on the newest version's index.html, after the run, naming that URL.
ran=$((ran + 1))
STUB_PAGES="$site/stall" run_stubbed '"main"' 0.1.15
if ! grep -qF "$site/stall/deployment.txt did not answer: it timed out" "$stubs/out" || [[ -f "$stubs/dispatch" ]]; then
    echo "FAIL: a publish to a stalled site did not stop on the previous deployment.txt before the run:" \
        "$(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
# The command's own wait for the deployment and its reads of the newest's page, latest/VERSION and versions.txt: each
# stalls in turn after the run, and the publish must fail on it, naming it. late answers the read before the run and
# stalls on every one after it, so the wait times out on each try.
publish_cases=(
    "post|$site/post/0.1.15/index.html did not answer: it timed out"
    "late|$site/late/deployment.txt does not hold run 7's deployment after 4 seconds (the last read timed out)"
    "version|$site/version/latest/VERSION did not answer: it timed out"
    "list|$site/list/versions.txt did not answer: it timed out"
)
for row in "${publish_cases[@]}"; do
    split_row "$row"
    base=${fields[0]:-} want=${fields[1]:-}
    ran=$((ran + 1))
    STUB_PAGES="$site/$base" run_stubbed '"main"' 0.1.15
    if ! grep -qF "$want" "$stubs/out" || [[ ! -f "$stubs/dispatch" ]]; then
        echo "FAIL: a publish to a site stalling at $base did not fail on it after the run: $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done

# The run (documentation.md, section 3.2, step 7): not found where only another publish's run is listed (its token
# differs), and never taken for it; and cancelled on the script's limit.
ran=$((ran + 1))
STUB_LOOKUP=other STUB_PAGES="$site/ok" run_stubbed '"main"' 0.1.15
if ! grep -qF "the run of pages.yml named 'pages " "$stubs/out" || ! grep -qF "did not appear" "$stubs/out" \
    || grep -qF "run 5" "$stubs/out" || [[ ! -f "$stubs/dispatch" || -f "$stubs/cancelled" ]]; then
    echo "FAIL: a publish whose run is not listed took another, or did not say so: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
ran=$((ran + 1))
STUB_WATCH=hang STUB_RUN_LIMIT=2 STUB_PAGES="$site/ok" run_stubbed '"main"' 0.1.15
if ! grep -qF "run 7 has not finished after 2 seconds; it is cancelled" "$stubs/out" || [[ ! -f "$stubs/cancelled" ]]; then
    echo "FAIL: a run past the limit was not cancelled: $(cat "$stubs/out") $(ls "$stubs")" >&2
    failures=$((failures + 1))
fi

# site_versions on root POMs (#41): the property absent gives the default, set gives its value (whitespace removed,
# in any namespace or none), and anything else refuses, as does the property set outside the root POM's own
# <properties>. name|the POM's text|expected: "<K> pom", "3 default", or words of the refusal
ns='xmlns="http://maven.apache.org/POM/4.0.0"'
keep_cases=(
    "absent|<project $ns><properties/></project>|3 default"
    "no properties|<project $ns/>|3 default"
    "five|<project $ns><properties><soliscode.javadoc.site.versions>5</soliscode.javadoc.site.versions></properties></project>|5 pom"
    "whitespace|<project $ns><properties><soliscode.javadoc.site.versions> 5 </soliscode.javadoc.site.versions></properties></project>|5 pom"
    "no namespace|<project><properties><soliscode.javadoc.site.versions>5</soliscode.javadoc.site.versions></properties></project>|5 pom"
    "zero|<project $ns><properties><soliscode.javadoc.site.versions>0</soliscode.javadoc.site.versions></properties></project>|refused soliscode.javadoc.site.versions in the root POM is '0'"
    "too large|<project $ns><properties><soliscode.javadoc.site.versions>100000000000000000000</soliscode.javadoc.site.versions></properties></project>|is '100000000000000000000', not a whole number from 1 to 10000"
    "the bound|<project $ns><properties><soliscode.javadoc.site.versions>10000</soliscode.javadoc.site.versions></properties></project>|10000 pom"
    "words|<project $ns><properties><soliscode.javadoc.site.versions>two</soliscode.javadoc.site.versions></properties></project>|is 'two', not a whole number from 1 to 10000"
    "expression|<project $ns><properties><soliscode.javadoc.site.versions>\${x}</soliscode.javadoc.site.versions></properties></project>|is '\${x}', not a whole number"
    "profile only|<project $ns><profiles><profile><properties><soliscode.javadoc.site.versions>5</soliscode.javadoc.site.versions></properties></profile></profiles></project>|refused soliscode.javadoc.site.versions is set in the root POM outside its <properties>"
    "a comment names it|<project $ns><!-- soliscode.javadoc.site.versions --><properties/></project>|3 default"
    "not XML|<project|refused the root POM"
)
for row in "${keep_cases[@]}"; do
    IFS='|' read -r name pom expected <<< "$row"
    printf '%s\n' "$pom" > "$stubs/pom.xml"
    ran=$((ran + 1))
    got=$(site_versions "$stubs/pom.xml")
    [[ "$got" == *"$expected"* ]] || { echo "FAIL: site_versions, $name: expected '$expected', got '$got'" >&2; failures=$((failures + 1)); }
done
# The script's default is the parent's own value.
ran=$((ran + 1))
if [[ "$(site_versions "$root/pom.xml")" != "$site_versions_default pom" ]]; then
    echo "FAIL: the parent's pom.xml gives '$(site_versions "$root/pom.xml")', the script's default is $site_versions_default" >&2
    failures=$((failures + 1))
fi

# A version not stored yet is built and uploaded (Codex's review of #45): only from a tag GitHub has at the same
# commit, refused before the build otherwise; and it counts as stored only when GitHub's list, read again after the
# upload, has it, which a draft release's never does. The stub of mvn makes the site's Javadoc; without STUB_PAGES the
# publish stops at the workflow's start. name|the tag on GitHub (here: the local tag's commit)|the list after the
# upload|the words wanted|whether the upload and the workflow's start come
tag_sha=$(git -C "$stubs/repo" rev-parse 'v0.1.12^{commit}')
build_cases=(
    "a tag missing on GitHub|||the tag v0.1.12 is not on GitHub|none"
    "a tag at another commit on GitHub|0123456789abcdef0123456789abcdef01234567||the tag v0.1.12 names $tag_sha here and 0123456789abcdef0123456789abcdef01234567 on GitHub|none"
    "a draft release|here|0.1.15|GitHub does not list it as stored: the release v0.1.12 is a draft|uploaded"
    "a build stored and deployed|here|0.1.12 0.1.15|stored javadoc 0.1.12|dispatched"
)
stub_keep ""
for row in "${build_cases[@]}"; do
    IFS='|' read -r name sha after want comes <<< "$row"
    [[ "$sha" != here ]] || sha=$tag_sha
    ran=$((ran + 1))
    STUB_STORED=0.1.15 STUB_STORED_AFTER=$after STUB_TAG_SHA=$sha run_stubbed '"main"' 0.1.12
    ok=true
    grep -qF "$want" "$stubs/out" || ok=false
    case "$comes" in
        none) [[ ! -f "$stubs/uploaded" && ! -f "$stubs/dispatch" ]] || ok=false ;;
        uploaded) [[ -f "$stubs/uploaded" && ! -f "$stubs/dispatch" ]] || ok=false ;;
        dispatched) dispatched main 3 || ok=false ;;
    esac
    if [[ "$ok" != true ]]; then
        echo "FAIL: the build path, $name: wanted '$want' ($comes): $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done

# Another worktree, out of reach for now, as on a volume that is not mounted (#54): a build removes its own worktree
# alone, whether it passes or fails, and Git still knows this one. name|Maven's exit|words the output holds
git -C "$stubs/repo" worktree add -q --detach "$stubs/away" HEAD
mv "$stubs/away" "$stubs/unmounted"
worktrees() { git -C "$stubs/repo" worktree list --porcelain | grep '^worktree '; }
known=$(worktrees)
worktree_cases=(
    "a build that passes|0|stored; no workflow started (--store-only)"
    "a build that fails|1|the site build of v0.1.12 failed"
)
for row in "${worktree_cases[@]}"; do
    IFS='|' read -r name status want <<< "$row"
    ran=$((ran + 1))
    STUB_MVN_EXIT=$status STUB_STORED=0.1.15 STUB_STORED_AFTER="0.1.12 0.1.15" STUB_TAG_SHA=$tag_sha \
        run_stubbed '"main"' --store-only 0.1.12
    if ! grep -qF "$want" "$stubs/out" || [[ "$(worktrees)" != "$known" ]]; then
        echo "FAIL: another worktree out of reach, $name: wanted '$want' and '$known', got '$(worktrees)': $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done

# K, which the run is given, and the list the run then reads by it (#41, #47): the newest K of the stored versions. The
# stub refuses to start the workflow without STUB_PAGES, so the publish stops there; job.py then makes the run from
# its dispatch. name|K in the root POM|the version published|the list the run must deploy|words the output holds
stored_five="0.1.11 0.1.12 0.1.13 0.1.14 0.1.15"
retention_cases=(
    "the default, 3||0.1.15|0.1.13 0.1.14 0.1.15|site versions: 3 (the default)"
    "K at 2|2|0.1.15|0.1.14 0.1.15|site versions: 2 (soliscode.javadoc.site.versions in pom.xml)"
    "an older version published|3|0.1.12|0.1.13 0.1.14 0.1.15|javadoc 0.1.12 is stored, but is not among the newest 3 (0.1.13 0.1.14 0.1.15)"
)
for row in "${retention_cases[@]}"; do
    IFS='|' read -r name keep version want_list want <<< "$row"
    stub_keep "$keep"
    ran=$((ran + 1))
    STUB_STORED=$stored_five run_stubbed '"main"' "$version"
    rm -rf "$stubs/site/kept"
    PATH="$stubs/bin:$PATH" STUB_DIR="$stubs" STUB_BRANCH='""' STUB_STORED=$stored_five \
        python3 -I "$stubs/job.py" "$stubs" "$workflow_file" "$stubs/dispatch" 9 kept >> "$stubs/out" 2>&1 || true
    if ! dispatched main "${keep:-3}" || ! grep -qF "$want" "$stubs/out" \
        || [[ "$(tr '\n' ' ' < "$stubs/site/kept/versions.txt")" != "$want_list " ]]; then
        echo "FAIL: retention, $name: wanted '$want_list' and '$want': $(cat "$stubs/dispatch" 2> /dev/null) $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done
# A bad K refuses before any run, --store-only and --check included.
for mode in "" --store-only --check; do
    stub_keep two
    ran=$((ran + 1))
    # shellcheck disable=SC2086 # an empty mode is no argument
    STUB_STORED=$stored_five run_stubbed '"main"' $mode 0.1.15
    if [[ -f "$stubs/dispatch" ]] || ! grep -qF "refused: soliscode.javadoc.site.versions in the root POM is 'two'" "$stubs/out"; then
        echo "FAIL: a bad K ${mode:-in a publish} was not refused before the run: $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done

# Whole publishes, past step 8 (#41), each against a site pages-site.sh laid out, or a variant of one. The log holds
# the job's lines among what gh run view --log gives around them (the job, the step, a timestamp, ANSI escapes, \r,
# the step's echo), and only the cleaned lines are printed. name|K|the site|expected: published, or words of the
# failure
printf '%s\r\n' $'\xef\xbb\xbfpages\tLay out the site\t2026-11-26T10:00:00.0000000Z ##[group]Run sh scripts/pages-site.sh "$RUNNER_TEMP/javadoc" $VERSIONS' \
    $'pages\tLay out the site\t2026-11-26T10:00:01.0000000Z \e[0;mpages-site.sh: the site is 900 bytes (0% of the cap of 1000000000)\e[0;m' \
    > "$stubs/log-pass"
whole_cases=(
    "two versions served for K at 2|2|flip-two|published: $site/flip-two/latest/"
    "three versions served for K at 2|2|flip-three|it holds 0.1.13 0.1.14 0.1.15, not 0.1.14 0.1.15, the newest 2 stored"
    "one version served for K at 2|2|flip-short|it holds 0.1.15, not 0.1.14 0.1.15, the newest 2 stored"
    "another publish's site that misses this version|2|flip-behind|does not hold run 7's deployment after 4 seconds (the last read held '8', another run's: it holds 0.1.13 0.1.14, not 0.1.14 0.1.15, the newest 2 stored)"
    "a deep link under latest/ to the wrong version|2|flip-wrong|latest/allclasses-index.html does not send the reader to ../0.1.15/allclasses-index.html"
    "latest/ sending the reader to another version|2|flip-elsewhere|latest/ does not send the reader to ../0.1.15/index.html"
    "latest/VERSION naming another version|2|flip-version|latest/VERSION holds '0.1.14', not 0.1.15"
    "this deployment's probe not served|2|flip-noprobe|this deployment's probe file, deployment-7.txt, answered 404, not 200"
    "the previous deployment's probe still served|2|flip-oldprobe|the previous deployment's probe answered 200"
)
for row in "${whole_cases[@]}"; do
    IFS='|' read -r name keep base want <<< "$row"
    stub_keep "$keep"
    cp "$stubs/log-pass" "$stubs/log"
    ran=$((ran + 1))
    STUB_STORED=$stored_five STUB_PAGES="$site/$base" run_stubbed '"main"' 0.1.15
    if ! grep -qF "$want" "$stubs/out" \
        || ! grep -qxF 'pages-site.sh: the site is 900 bytes (0% of the cap of 1000000000)' "$stubs/out" \
        || grep -qF 'sh scripts/pages-site.sh' "$stubs/out" || [[ -f "$stubs/cancelled" ]]; then
        echo "FAIL: $name: wanted '$want' and the cleaned size line alone: $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done
rm -f "$stubs/log"

# Two publishers at the same time (#47): A stores 0.1.14 and reads the stored versions, B stores 0.1.15 before A's run
# starts, and GitHub makes their runs, A's 7 and B's 8, in either order. Each publisher's own publish is run in full,
# the other's workflow start being one the script itself made, with what was stored when the other read it. Whichever
# goes last, the site must hold both versions with latest/ at the newest, and the publish must pass.
# name|the version published|its run|stored when it reads|the runs in order
stub_keep 3
race_a="0.1.13 0.1.14" race_all="0.1.13 0.1.14 0.1.15"
STUB_STORED=$race_a run_stubbed '"main"' 0.1.14
mv "$stubs/dispatch" "$stubs/dispatch-a"
STUB_STORED=$race_all run_stubbed '"main"' 0.1.15
mv "$stubs/dispatch" "$stubs/dispatch-b"
race_cases=(
    "A's publish, B's run then A's|0.1.14|7|$race_a|$stubs/dispatch-b:8 mine:7"
    "A's publish, A's run then B's|0.1.14|7|$race_a|mine:7 $stubs/dispatch-b:8"
    "B's publish, B's run then A's|0.1.15|8|$race_all|mine:8 $stubs/dispatch-a:7"
    "B's publish, A's run then B's|0.1.15|8|$race_all|$stubs/dispatch-a:7 mine:8"
)
for row in "${race_cases[@]}"; do
    IFS='|' read -r name version run before order <<< "$row"
    ran=$((ran + 1))
    # A site of the case's own, so that every read of the test is of a URL of its own.
    base=race-$ran
    LAYOUT_RUN=6 lay_out "$base" 0.1.13
    STUB_STORED=$before STUB_LATER=$race_all STUB_RUN=$run STUB_RACE=$order STUB_PAGES="$site/$base" \
        run_stubbed '"main"' "$version"
    if [[ "$(tr '\n' ' ' < "$stubs/site/$base/versions.txt")" != "$race_all " \
        || "$(cat "$stubs/site/$base/latest/VERSION")" != 0.1.15 ]] \
        || ! grep -qF "published: $site/$base/latest/ (versions: $race_all;" "$stubs/out"; then
        echo "FAIL: two publishers, $name: the site holds $(tr '\n' ' ' < "$stubs/site/$base/versions.txt")and" \
            "latest/ $(cat "$stubs/site/$base/latest/VERSION"): $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done
# Another publish's deployment replaces the site between two reads: the checks start again on it, and pass, with the
# first failure's message held.
stub_keep 2
ran=$((ran + 1))
STUB_STORED=$race_a STUB_LATER=$race_all STUB_PAGES="$site/swap" run_stubbed '"main"' 0.1.14
if ! grep -qF "run 8's deployment replaced run 7's while the site was read; checking it again" "$stubs/out" \
    || ! grep -qF "published: $site/swap/latest/ (versions: 0.1.14 0.1.15;" "$stubs/out" \
    || grep -qF "latest/VERSION holds" "$stubs/out"; then
    echo "FAIL: a site replaced while it was read was not checked again: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
# Pages serves the previous deployment, 6, throughout: its list is complete, and still it is never taken for a
# deployment that came after this publish's run.
ran=$((ran + 1))
STUB_STORED="0.1.14 0.1.15" STUB_PAGES="$site/unreplaced" run_stubbed '"main"' 0.1.15
if ! grep -qF "does not hold run 7's deployment after 4 seconds (the last read held '6')" "$stubs/out" \
    || grep -qF "published:" "$stubs/out"; then
    echo "FAIL: the previous deployment, served still, was taken for a new one: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
# A version stored after the run read the list, by a publish whose own run is still to come, is said and fails nothing.
ran=$((ran + 1))
STUB_STORED="0.1.14 0.1.15" STUB_LATER="0.1.14 0.1.15 0.1.16" STUB_PAGES="$site/flip-late" run_stubbed '"main"' 0.1.15
if ! grep -qF "on the site after the next run: 0.1.16" "$stubs/out" || ! grep -qF "published: " "$stubs/out"; then
    echo "FAIL: a version stored after the run read the list was not said, or failed the publish: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
# A run that ended cancelled: the queue is named, since GitHub cancels a pending run when another is queued.
ran=$((ran + 1))
STUB_STATE=cancelled STUB_PAGES="$site/ok" run_stubbed '"main"' 0.1.15
if ! grep -qF "run 7 was cancelled: stub. If nobody cancelled it, GitHub dropped it from the queue" "$stubs/out" \
    || grep -qF "published:" "$stubs/out"; then
    echo "FAIL: a run dropped from the queue was not said to be: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi

# list_problem. name|the site's list|stored before the run|stored now|K|expected: none, or words of the problem
list_cases=(
    "the newest K|2 3|1 2 3|1 2 3|2|none"
    "fewer stored than K|1 2|1 2|1 2|3|none"
    "a version stored before is missed|1 2|1 2 3|1 2 3|2|it holds 1 2, not 2 3, the newest 2 stored"
    "another publisher's version is there|2 3|1 2|1 2 3|2|none"
    "another publisher's version is not there yet|1 2|1 2|1 2 3|2|none"
    "a version deleted before the run read|2 3|1 2 3|2 3|3|none"
    "a version deleted since|1 2 3|1 2 3|2 3|3|it holds 1, which is not stored now"
    "more than K|1 2 3|1 2 3|1 2 3|2|it holds 1 2 3, not 2 3, the newest 2 stored"
    "sorted as numbers|1.9 1.10|1.9 1.10|1.9 1.10|2|none"
    "equal as numbers|1.00001 1.0001 1.001 1.01 1.1|1.00001 1.0001 1.001 1.01 1.1|1.00001 1.0001 1.001 1.01 1.1|5|none"
    "out of order|1.10 1.9|1.9 1.10|1.9 1.10|2|not 1.9 1.10"
    "no list||1|1|2|holds no list of versions"
    "not a list|not found|1|1|2|holds no list of versions"
)
for row in "${list_cases[@]}"; do
    split_row "$row"
    name=${fields[0]} want=${fields[5]}
    ran=$((ran + 1))
    got=$(list_problem "${fields[1]// /$'\n'}" "${fields[2]// /$'\n'}" "${fields[3]// /$'\n'}" "${fields[4]}")
    if [[ "$want" == none && -n "$got" ]] || [[ "$want" != none && "$got" != *"$want"* ]]; then
        echo "FAIL: list_problem, $name: expected '$want', got '$got'" >&2
        failures=$((failures + 1))
    fi
done

# The workflow file (#47): job.py found the run: steps there are, so that none is skipped in silence; the concurrency
# group that the guarantee rests on, which no stub shows; and the check of K, the script's own bound.
ran=$((ran + 1))
got=$(python3 -I "$stubs/job.py" --steps "$workflow_file")
if [[ "$got" != "Check K|Read and download the stored versions|Lay out the site" ]] \
    || [[ "$(grep -cE '^ +run:' "$workflow_file")" != 3 ]]; then
    echo "FAIL: the workflow's run: steps are not the three expected: '$got'" >&2
    failures=$((failures + 1))
fi
ran=$((ran + 1))
if [[ "$(grep -A 2 '^concurrency:' "$workflow_file")" != $'concurrency:\n  group: pages\n  cancel-in-progress: false' ]]; then
    echo "FAIL: the workflow has not the concurrency group pages with cancel-in-progress: false" >&2
    failures=$((failures + 1))
fi
# K|pass or refuse
k_cases=("1|pass" "3|pass" "10000|pass" "0|refuse" "03|refuse" "10001|refuse" "99999|refuse" "|refuse" "two|refuse" "3 4|refuse" '$(id)|refuse')
for row in "${k_cases[@]}"; do
    split_row "$row"
    ran=$((ran + 1))
    got=pass
    KEEP=${fields[0]:-} python3 -I "$stubs/job.py" --step "$workflow_file" "Check K" > "$stubs/out" 2>&1 || got=refuse
    if [[ "$got" != "${fields[1]}" ]] \
        || { [[ "$got" == refuse ]] && ! grep -qF "pages: refused: the keep input" "$stubs/out"; }; then
        echo "FAIL: the workflow's check of K '${fields[0]:-}': expected ${fields[1]}, got $got: $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done

# The job refused the site: the publish ends with the job's line and the advice, which names K, and says a smaller
# one helps only where the site of the newest alone is within the cap and K is above 1.
# The versions are counted in the refusal, since the run read the list, not the script (#47).
# name|K|the versions stored|the versions refused|the refusal's end|the advice
refused_cases=(
    "a smaller K helps|3|$stored_five|0.1.13 0.1.14 0.1.15|within the cap|lower soliscode.javadoc.site.versions (now 3, soliscode.javadoc.site.versions in pom.xml) in the root pom.xml, below the 3 versions it had"
    "a smaller K helps, a version stored since|3|0.1.15|0.1.15 0.1.16|within the cap|lower soliscode.javadoc.site.versions (now 3, soliscode.javadoc.site.versions in pom.xml) in the root pom.xml, below the 2 versions it had"
    "the newest alone over|3|$stored_five|0.1.13 0.1.14 0.1.15|also over the cap|no smaller soliscode.javadoc.site.versions helps (now 3"
    "K at 1 already|1|$stored_five|0.1.15|within the cap|no smaller soliscode.javadoc.site.versions helps (now 1"
    "one version stored, K at 3|3|0.1.15|0.1.15|within the cap|no smaller soliscode.javadoc.site.versions helps (now 3"
)
for row in "${refused_cases[@]}"; do
    IFS='|' read -r name keep stored_list refused_list fits want <<< "$row"
    stub_keep "$keep"
    printf '%s\r\n' $'pages\tLay out the site\t2026-11-26T10:00:00Z ##[group]Run sh scripts/pages-site.sh "$RUNNER_TEMP/javadoc" $VERSIONS' \
        $'pages\tLay out the site\t2026-11-26T10:00:01Z pages-site.sh: refused: the site of versions '"$refused_list"$' is 9 bytes, over GitHub Pages\' cap of 5 bytes; a site of the newest, 0.1.15, alone would be 9 bytes, '"$fits" \
        > "$stubs/log"
    ran=$((ran + 1))
    STUB_STATE=failure STUB_STORED=$stored_list STUB_PAGES="$site/ok" run_stubbed '"main"' 0.1.15
    if ! grep -qF "$want" "$stubs/out" || ! grep -qF 'from the next release on' "$stubs/out" \
        || ! grep -q "^pages-site.sh: refused: the site of versions $refused_list is " "$stubs/out" || grep -qF 'published:' "$stubs/out"; then
        echo "FAIL: the refusal, $name: wanted '$want': $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done
rm -f "$stubs/log"
stub_keep ""

# Every read of the site carried a query string of its own, so that the CDN in front of Pages never answers one from
# its cache (github.md, section 2.3, step 8).
ran=$((ran + 1))
if ! python3 -I -c '
import collections, re, sys
lines = open(sys.argv[1]).read().split("\n")[:-1]
bare = [l for l in lines if not re.search(r"\?r=[0-9a-f]+-[0-9]+$", l)]
twice = [l for l, n in collections.Counter(lines).items() if n > 1]
if bare or twice or len(lines) < 50:
    print("%d reads; without a query string: %s; twice: %s" % (len(lines), bare[:3], twice[:3]))
    sys.exit(1)' "$stubs/requests"; then
    echo "FAIL: the site's reads did not each carry a query string of their own" >&2
    failures=$((failures + 1))
fi

expected_count=$(( ${#refusal_cases[@]} + 2 + ${#branch_cases[@]} + 2 + 3 + 2 * ${#settings_cases[@]} \
    + ${#site_cases[@]} + 2 + 1 + ${#publish_cases[@]} + 2 \
    + ${#keep_cases[@]} + 1 + ${#build_cases[@]} + ${#worktree_cases[@]} + ${#retention_cases[@]} + 3 + ${#whole_cases[@]} \
    + ${#race_cases[@]} + 4 + ${#list_cases[@]} + 2 + ${#k_cases[@]} + ${#refused_cases[@]} + 1 ))
if (( ran != expected_count || ran == 0 )); then
    echo "test-publish-javadoc.sh: ran $ran of $expected_count cases" >&2
    exit 1
fi
if (( failures > 0 )); then
    echo "test-publish-javadoc.sh: $failures of $ran failed" >&2
    exit 1
fi
echo "test-publish-javadoc.sh: all $ran cases passed"
