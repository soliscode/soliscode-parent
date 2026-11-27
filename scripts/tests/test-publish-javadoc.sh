#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The test of publish-javadoc.sh's exposure check, exposure_refusal, on a table of a project's settings (each
# refusal and each pass), of pages_audience, who it expects can read the site, of site_build, that the child project
# that shows the site build runs no test builds with it, of branch_refusal and pipeline_body, the branch the
# pipeline runs on (#36), of runner_lookup, what the runner config holds, and, since #38, of the refusal of a runner
# paused in GitLab and the timeouts on the Pages site's reads, against a small HTTP server of the test's own
# (docs/design/reference/documentation.md, section 3.2), and, since #41, of site_versions, the number of versions the
# site keeps, read from the root POM, and of the publish with it: the newest K deployed, the job's lines from its
# trace, the advice when the job refuses the site, and step 8's reads of latest/ (section 3.8). pages-site.sh, the
# job's own work, has its test, test-pages-site.sh. scripts/verify.sh runs it. The tables are arrays, not
# here-documents or here-strings, which Bash 3.2 writes to a temporary file: a shell that cannot would read no
# case and pass. A row is split by word splitting on |, which needs no file.
#
# Usage: scripts/tests/test-publish-javadoc.sh

set -euo pipefail

root=$(git rev-parse --show-toplevel)
# shellcheck source=../publish-javadoc.sh
source "$root/scripts/publish-javadoc.sh"

# visibility|pages_access_level|package_registry_access_level|repository_access_level|the expected verdict:
# pass, or words of the refusal. An empty field is a value GitLab did not give.
refusal_cases=(
    "public|public|enabled|enabled|pass"
    "public|private|enabled|enabled|pass"
    "public|enabled|public|enabled|pass"
    "public|disabled|enabled|enabled|Pages is disabled"
    "private|private|enabled|enabled|pass"
    "private|enabled|enabled|enabled|pass"
    "private|private|private|enabled|pass"
    "internal|private|enabled|enabled|pass"
    "internal|enabled|enabled|enabled|pass"
    "private|disabled|enabled|enabled|Pages is disabled"
    "private|public|enabled|enabled|Pages is readable by everyone, but the source by members only"
    "internal|public|private|enabled|Pages is readable by everyone, but the source by logged-in users"
    "private|private|disabled|enabled|registry is disabled"
    "public|enabled|disabled|enabled|registry is disabled"
    "private||private|enabled|no known"
    "private|private||enabled|no known"
    "private|private|private||no known"
    "public|enabled|enabled|secret|no known"
    "|private|private|enabled|no known visibility"
    "secret|private|private|enabled|no known visibility"
    "private|private|public|enabled|registry is readable by everyone, but the source by members only"
    "internal|enabled|public|enabled|registry is readable by everyone, but the source by logged-in users"
    "public|enabled|enabled|private|Pages is readable by everyone, but the source by members only"
    "public|private|enabled|private|registry is readable by everyone, but the source by members only"
    "public|private|private|private|pass"
    "internal|enabled|enabled|private|Pages is readable by logged-in users, but the source by members only"
    "public|enabled|enabled|disabled|repository is disabled"
)

# visibility|pages_access_level|who pages_audience says can read the site.
audience_cases=(
    "public|enabled|everyone"
    "public|private|restricted"
    "private|public|everyone"
    "internal|public|everyone"
    "internal|enabled|restricted"
    "private|enabled|restricted"
    "private|private|restricted"
    "public|public|everyone"
    "private|disabled|restricted"
    "internal|disabled|restricted"
    "internal|private|restricted"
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
    visibility=${fields[0]:-} pages=${fields[1]:-} registry=${fields[2]:-} repository=${fields[3]:-}
    expected=${fields[4]:-}
    ran=$((ran + 1))
    refusal=$(exposure_refusal "$visibility" "$pages" "$registry" "$repository")
    if [[ "$expected" == pass && -n "$refusal" ]] || [[ "$expected" != pass && "$refusal" != *"$expected"* ]]; then
        echo "FAIL: exposure_refusal '$visibility' '$pages' '$registry' '$repository': expected $expected," \
            "got '${refusal:-pass}'" >&2
        failures=$((failures + 1))
    fi
done
for row in "${audience_cases[@]}"; do
    split_row "$row"
    visibility=${fields[0]:-} pages=${fields[1]:-} expected=${fields[2]:-}
    ran=$((ran + 1))
    audience=$(pages_audience "$visibility" "$pages")
    if [[ "$audience" != "$expected" ]]; then
        echo "FAIL: pages_audience '$visibility' '$pages': expected $expected, got $audience" >&2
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

# branch_refusal on branch names (#36): any name GitLab gives passes, as it is; only none refuses.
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

# pipeline_body's JSON, parsed: the branch it was given as ref (master, so that a fixed main fails), and the versions.
ran=$((ran + 1))
body=$(pipeline_body master "0.1.12 0.1.15")
if ! python3 -I -c '
import json, sys
body = json.loads(sys.argv[1])
sys.exit(0 if body == {"ref": "master", "inputs": {"versions": "0.1.12 0.1.15"}} else 1)' "$body"; then
    echo "FAIL: pipeline_body master '0.1.12 0.1.15' wrote '$body'" >&2
    failures=$((failures + 1))
fi

# runner_lookup on small config files with fake tokens: what each holds for the runner named r. A file that cannot
# be made fails the test (set -e), unlike a table that reads nothing.
configs=$(mktemp -d "${TMPDIR:-/tmp}/test-publish-javadoc.XXXXXX")
trap 'rm -rf "$configs"' EXIT
printf '[[runners]]\nname = "r"\nurl = "https://gitlab.com"\ntoken = "glrt-fake"\n[runners.docker]\nhost = "unix:///x.sock"\n' \
    > "$configs/host.toml"
printf '[[runners]]\nname = "r"\nurl = "https://gitlab.com"\ntoken = "glrt-fake"\n' > "$configs/plain.toml"
printf '[[runners]]\nname = "r"\nurl = "https://gitlab.com"\ntoken = "a"\n[[runners]]\nname = "r"\nurl = "u"\ntoken = "b"\n' \
    > "$configs/twice.toml"
printf '[[runners]]\nname = "r"\nurl = "https://gitlab.com"\n' > "$configs/notoken.toml"
printf '[[runners]]\nname = "other"\nurl = "u"\ntoken = "t"\n' > "$configs/other.toml"
printf 'not toml [' > "$configs/broken.toml"
cp "$configs/plain.toml" "$configs/locked.toml"
chmod 000 "$configs/locked.toml"
# file|DOCKER_HOST|expected (a prefix of what runner_lookup prints)
lookup_cases=(
    "host.toml||ok unix:///x.sock"
    "plain.toml||ok unix:///var/run/docker.sock"
    "plain.toml|unix:///env.sock|ok unix:///env.sock"
    "host.toml|unix:///env.sock|ok unix:///x.sock"
    "twice.toml||duplicate"
    "notoken.toml||unreadable"
    "other.toml||missing"
    "absent.toml||missing"
    "broken.toml||unreadable"
    "locked.toml||unreadable"
)
for row in "${lookup_cases[@]}"; do
    split_row "$row"
    file=${fields[0]:-} host=${fields[1]:-} expected=${fields[2]:-}
    ran=$((ran + 1))
    if [[ -n "$host" ]]; then
        found=$(DOCKER_HOST=$host runner_lookup r "$configs/$file")
    else
        found=$(unset DOCKER_HOST; runner_lookup r "$configs/$file")
    fi
    if [[ "$found" != "$expected"* || "$found" == *glrt-fake* ]]; then
        echo "FAIL: runner_lookup r $file (DOCKER_HOST '$host'): expected $expected, got '$found'" >&2
        failures=$((failures + 1))
    fi
done

# The script itself, run against stubs of glab, gitlab-runner and docker in a scratch repository whose origin is a
# project whose default branch is release/1.2+docs (#36): the branch GitLab gives reaches the pipeline's POST, --check prints it, and a project with
# none is refused before any POST. The version is stored already, so no build runs; the stub refuses the POST, so the
# script stops there. Each stub is written line by line, not from a here-document.
stubs=$(mktemp -d "${TMPDIR:-/tmp}/test-publish-javadoc-stubs.XXXXXX")
trap 'rm -rf "$configs" "$stubs"' EXIT
mkdir -p "$stubs/bin" "$stubs/home/.gitlab-runner" "$stubs/repo" "$stubs/no-hooks"
glab_stub=(
    '#!/usr/bin/env bash'
    'case "$*" in'
    '    "api projects/soliscode%2Fsoliscode-market")'
    '        if [[ -n "$STUB_PUBLIC" ]]; then visibility=public pages=enabled registry=enabled; else visibility=private pages=private registry=private; fi'
    '        printf "{\"id\": 42, \"visibility\": \"%s\", \"pages_access_level\": \"%s\", \"package_registry_access_level\": \"%s\", \"repository_access_level\": \"enabled\", \"default_branch\": %s}\n" "$visibility" "$pages" "$registry" "$STUB_BRANCH" ;;'
    '    *"projects/42/packages?"*) sep=""; printf "["; for v in ${STUB_STORED:-0.1.15}; do printf "%s{\"name\": \"javadoc\", \"version\": \"%s\"}" "$sep" "$v"; sep=", "; done; echo "]" ;;'
    '    *"projects/42/runners?"*)'
    '        case "$STUB_PAUSED" in'
    '            paused) echo "[{\"description\": \"$STUB_RUNNER\", \"paused\": true, \"active\": false}]" ;;'
    '            mixed) echo "[{\"description\": \"$STUB_RUNNER\", \"paused\": false}]"'
    '                echo "[{\"description\": \"$STUB_RUNNER\", \"paused\": true}]" ;;'
    '            *) echo "[{\"description\": \"$STUB_RUNNER\"}]" ;;'
    '        esac ;;'
    '    *"--method POST user/runners"*) touch "$STUB_DIR/runner-created"; exit 1 ;;'
    '    *"projects/42/pipelines?status="*) echo "[]" ;;'
    '    "api projects/42/pages") [[ -n "$STUB_PAGES" ]] && echo "{\"url\": \"$STUB_PAGES\"}" || echo "{}" ;;'
    '    *"--method POST projects/42/pipeline "*) cat > "$STUB_DIR/post.json"'
    '        [[ -n "$STUB_PAGES" ]] || exit 1'
    '        echo "{\"id\": 7, \"web_url\": \"stub\"}" ;;'
    '    "api projects/42/pipelines/7/jobs") echo "[{\"id\": 70, \"name\": \"pages\", \"status\": \"${STUB_STATE:-success}\"}]" ;;'
    '    "api projects/42/pipelines/7") echo "{\"status\": \"${STUB_STATE:-success}\", \"web_url\": \"stub\"}" ;;'
    '    "api projects/42/jobs/70/trace") [[ -f "$STUB_DIR/trace" ]] && cat "$STUB_DIR/trace" || exit 1 ;;'
    '    *) echo "glab stub: unexpected $*" >&2; exit 1 ;;'
    'esac'
)
printf '%s\n' "${glab_stub[@]}" > "$stubs/bin/glab"
printf '%s\n' '#!/usr/bin/env bash' 'exit 0' > "$stubs/bin/docker"
cp "$stubs/bin/docker" "$stubs/bin/gitlab-runner"
chmod +x "$stubs/bin/glab" "$stubs/bin/docker" "$stubs/bin/gitlab-runner"
stub_runner=$(runner_name soliscode-market 42)
printf '[[runners]]\nname = "%s"\nurl = "https://gitlab.com"\ntoken = "glrt-fake"\n' "$stub_runner" \
    > "$stubs/home/.gitlab-runner/config.toml"
# The scratch repository is on trunk, a branch GitLab's answer does not name, so that the branch the POST carries can
# only come from GitLab's default_branch, not from the local checkout.
git -C "$stubs/repo" init -q
git -C "$stubs/repo" symbolic-ref HEAD refs/heads/trunk
# The developer's own git hooks (a global core.hooksPath) and signing stay out of it.
git -C "$stubs/repo" -c user.name=test -c user.email=test@example.com -c commit.gpgsign=false \
    -c core.hooksPath="$stubs/no-hooks" commit -q --allow-empty -m test
git -C "$stubs/repo" -c tag.gpgSign=false tag v0.1.15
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
git -C "$stubs/repo" remote add origin git@gitlab.com:soliscode/soliscode-market.git
# Runs the script in the scratch repository with GitLab's default_branch $1 (JSON: "release/1.2+docs", or null), and the
# script's arguments after it; its output goes to $stubs/out. STUB_PAUSED (paused, mixed) is how GitLab lists the
# runner, STUB_PUBLIC (any value) makes the project public, its site readable by everyone, and STUB_PAGES the Pages URL
# GitLab gives: with one, the stub takes the pipeline's POST and answers the job
# and the pipeline as a success, so the publish goes on to read the site (#38). The script is sourced and main called
# with the site's timeouts and the pipeline's wait cut to seconds, which no environment variable sets. A run that
# has not ended after 60 seconds (a wait with no limit) is killed, and says so in the output, so that it fails its
# case instead of hanging the test.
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
    rm -f "$stubs/post.json" "$stubs/runner-created"
    (cd "$stubs/repo" && "${stub_limit[@]}" env -u MAVEN_ARGS -u MAVEN_OPTS -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS -u JDK_JAVA_OPTIONS \
        PATH="$stubs/bin:$PATH" HOME="$stubs/home" STUB_DIR="$stubs" STUB_BRANCH="$branch" STUB_RUNNER="$stub_runner" \
        STUB_PAUSED="${STUB_PAUSED:-}" STUB_PAGES="${STUB_PAGES:-}" STUB_PUBLIC="${STUB_PUBLIC:-}" \
        STUB_STORED="${STUB_STORED:-}" STUB_STATE="${STUB_STATE:-}" bash -c 'source "$1"; shift
            site_connect_timeout=1 site_max_time=2 site_poll_limit=4 site_poll_interval=1 pipeline_poll_interval=1
            main "$@"' publish-javadoc "$root/scripts/publish-javadoc.sh" "$@") > "$stubs/out" 2>&1 || true
}
ran=$((ran + 1))
run_stubbed '"release/1.2+docs"' 0.1.15
if [[ ! -f "$stubs/post.json" ]] || ! python3 -I -c '
import json, sys
body = json.load(open(sys.argv[1]))
sys.exit(0 if body == {"ref": "release/1.2+docs", "inputs": {"versions": "0.1.15"}} else 1)' "$stubs/post.json"; then
    echo "FAIL: a publish on release/1.2+docs did not POST that ref: $(cat "$stubs/post.json" 2> /dev/null)" \
        "$(tail -3 "$stubs/out")" >&2
    failures=$((failures + 1))
fi
ran=$((ran + 1))
run_stubbed '"release/1.2+docs"' --check 0.1.15
if ! grep -qxF 'publish-javadoc.sh: pipeline branch: release/1.2+docs' "$stubs/out" || [[ -f "$stubs/post.json" ]]; then
    echo "FAIL: --check on release/1.2+docs did not print the branch, or started a pipeline: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
ran=$((ran + 1))
run_stubbed null 0.1.15
if ! grep -q 'refused: GitLab gave no default branch' "$stubs/out" || [[ -f "$stubs/post.json" ]]; then
    echo "FAIL: a project with no default branch was not refused before the POST: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi

# The runner paused in GitLab (#38): --check prints the refusal, a publish is refused before any POST, and
# --register-runner refuses it and creates no runner; listed twice, on two pages, paused and not, it is refused too.
ran=$((ran + 1))
STUB_PAUSED=paused run_stubbed '"main"' --check 0.1.15
if ! grep -q "runner $stub_runner: GitLab lists runner $stub_runner as paused.*resume it" "$stubs/out"; then
    echo "FAIL: --check called a paused runner ready: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
ran=$((ran + 1))
STUB_PAUSED=paused run_stubbed '"main"' 0.1.15
if ! grep -q 'refused: GitLab lists runner .* as paused' "$stubs/out" || [[ -f "$stubs/post.json" ]]; then
    echo "FAIL: a publish with a paused runner was not refused before the POST: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
ran=$((ran + 1))
STUB_PAUSED=paused run_stubbed '"main"' --register-runner
if ! grep -q 'not registering: GitLab lists runner .* as paused.*resume it' "$stubs/out" \
    || [[ -f "$stubs/runner-created" ]]; then
    echo "FAIL: --register-runner did not refuse a paused runner, or created one: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
ran=$((ran + 1))
STUB_PAUSED=mixed run_stubbed '"main"' --check 0.1.15
if ! grep -q "runner $stub_runner: GitLab lists runner $stub_runner as paused" "$stubs/out"; then
    echo "FAIL: --check called a runner ready with a paused duplicate: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
ran=$((ran + 1))
run_stubbed '"main"' --check 0.1.15
if ! grep -qxF "publish-javadoc.sh: runner $stub_runner: ready" "$stubs/out"; then
    echo "FAIL: --check did not call a runner that is not paused ready: $(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi

# The site's reads (#38), against a threaded HTTP server of the test's own on a free local port. The first part of
# a path picks how it answers: ok serves $stubs/site/ok/, empty has no files, bad holds a deployment.txt with no id,
# error answers 503, redirect 302, stall and stallwait stall every request, twice stalls the first two requests to
# each of its paths, late every request after the first, post stalls on index.html, version on latest/VERSION and
# list on versions.txt; flip answers its first deployment.txt with 6, a previous deployment's id, and 7 after it.
# A directory is served as Pages serves one (#41): without its slash, a 301 to it; with it, its index.html. A stall
# lasts 15 seconds, well above the cut timeouts, then answers a body
# no assertion takes, so a timeout removed fails the test instead of hanging it. /count/<path> answers how many
# requests <path> saw. Written line by line, not from a here-document.
server_py=(
    'import http.server, os, sys, threading, time'
    'root, portfile = sys.argv[1], sys.argv[2]'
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
    '        with lock:'
    '            seen[self.path] = count = seen.get(self.path, 0) + 1'
    '        base, _, rest = self.path[1:].partition("/")'
    '        stalls = {"post": rest.endswith("index.html"), "version": rest == "latest/VERSION", "list": rest == "versions.txt"}'
    '        stalls["twice"], stalls["late"] = count <= 2, count > 1'
    '        if base in ("stall", "stallwait") or stalls.get(base, False):'
    '            time.sleep(15)'
    '            return self.answer(200, b"stalled")'
    '        if base == "error":'
    '            return self.answer(503, b"unavailable")'
    '        if base == "redirect":'
    '            return self.answer(302, b"", "https://gitlab.com/users/sign_in")'
    '        if base.startswith("flip") and rest == "deployment.txt" and count == 1:'
    '            return self.answer(200, b"6\n")'
    '        path = os.path.join(root, base, rest)'
    '        if base == "flip-noslash" and rest == "latest":'
    '            return self.answer(200, b"no redirect")'
    '        if os.path.isdir(path) and not self.path.endswith("/"):'
    '            return self.answer(301, b"", self.path + "/")'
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
mkdir -p "$stubs/site/empty" "$stubs/site/bad"
for base in ok twice post late version list; do
    mkdir -p "$stubs/site/$base/0.1.15" "$stubs/site/$base/latest"
    printf '7\n' > "$stubs/site/$base/deployment.txt"
    printf '<html></html>\n' > "$stubs/site/$base/0.1.15/index.html"
    printf '<html></html>\n' > "$stubs/site/$base/latest/allclasses-index.html"
    printf '<html></html>\n' > "$stubs/site/$base/0.1.15/allclasses-index.html"
    printf '<a href="../0.1.15/">0.1.15</a>\n' > "$stubs/site/$base/latest/index.html"
    printf '0.1.15\n' > "$stubs/site/$base/latest/VERSION"
    printf '0.1.15\n' > "$stubs/site/$base/latest/soliscode-version.txt"
done
# Whole sites a publish passes or fails on, after the POST (#41), each with flip's previous deployment and this one's
# probe: <base>|the versions it serves|what latest/ is (page, copy, wrong, whose deep link is not the newest's, or
# elsewhere, a page that sends the reader to another version, or stale, whose deep link is the same in both versions
# but whose marker under latest/ is the older's, or unmarked, the job's page with no marker anywhere). flip-noslash answers latest, with no slash, itself. Each but the copy
# has each version's soliscode-version.txt, and latest/'s, as the job and the rewrite serve them.
whole_sites=(
    "flip-two|0.1.14 0.1.15|page"
    "flip-three|0.1.13 0.1.14 0.1.15|page"
    "flip-copy|0.1.14 0.1.15|copy"
    "flip-wrong|0.1.14 0.1.15|wrong"
    "flip-elsewhere|0.1.14 0.1.15|elsewhere"
    "flip-noslash|0.1.14 0.1.15|page"
    "flip-stale|0.1.14 0.1.15|stale"
    "flip-unmarked|0.1.14 0.1.15|unmarked"
)
for row in "${whole_sites[@]}"; do
    IFS='|' read -r base served latest_kind <<< "$row"
    mkdir -p "$stubs/site/$base/latest"
    : > "$stubs/site/$base/deployment-7.txt"
    printf '7\n' > "$stubs/site/$base/deployment.txt"
    for v in $served; do
        mkdir -p "$stubs/site/$base/$v"
        printf '<html>%s</html>\n' "$v" > "$stubs/site/$base/$v/index.html"
        printf '<html>classes of %s</html>\n' "$v" > "$stubs/site/$base/$v/allclasses-index.html"
        [[ "$latest_kind" =~ ^(copy|unmarked)$ ]] || printf '%s\n' "$v" > "$stubs/site/$base/$v/soliscode-version.txt"
    done
    tr ' ' '\n' <<< "$served" > "$stubs/site/$base/versions.txt"
    printf '0.1.15\n' > "$stubs/site/$base/latest/VERSION"
    case $latest_kind in
        page | stale | unmarked) printf '<meta http-equiv="refresh" content="0; url=../0.1.15/">\n' > "$stubs/site/$base/latest/index.html" ;;
        elsewhere) printf '<meta http-equiv="refresh" content="0; url=../0.1.14/">\n' > "$stubs/site/$base/latest/index.html" ;;
        *) cp "$stubs/site/$base/0.1.15/index.html" "$stubs/site/$base/latest/index.html" ;;
    esac
    [[ "$latest_kind" == wrong ]] && src=0.1.14 || src=0.1.15
    cp "$stubs/site/$base/$src/allclasses-index.html" "$stubs/site/$base/latest/allclasses-index.html"
    case $latest_kind in
        copy | unmarked) ;;
        stale) printf '0.1.14\n' > "$stubs/site/$base/latest/soliscode-version.txt" ;;
        *) printf '%s\n' "$src" > "$stubs/site/$base/latest/soliscode-version.txt" ;;
    esac
done
printf 'oops\n' > "$stubs/site/bad/deployment.txt"
python3 -I "$stubs/server.py" "$stubs/site" "$stubs/port" &
server_pid=$!
# Out of the job table, so that its end at the test's exit prints nothing.
disown "$server_pid"
trap 'kill "$server_pid" 2> /dev/null || true; rm -rf "$configs" "$stubs"' EXIT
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
    "previous none|previous_deployment  everyone|0|"
    "previous served|previous_deployment $site/ok everyone|0|7"
    "previous 404|previous_deployment $site/empty everyone|0|"
    "previous no id|previous_deployment $site/bad everyone|fail|$site/bad/deployment.txt answered 200"
    "previous 503|previous_deployment $site/error everyone|fail|$site/error/deployment.txt answered 503"
    "previous redirect restricted|previous_deployment $site/redirect restricted|0|"
    "previous redirect everyone|previous_deployment $site/redirect everyone|fail|$site/redirect/deployment.txt answered 302"
    "previous stalled|previous_deployment $site/stall everyone|fail|$site/stall/deployment.txt did not answer: it timed out"
    "await served|await_deployment $site/ok 7|0|"
    "await stalled twice|await_deployment $site/twice 7|0|"
)
for row in "${site_cases[@]}"; do
    split_row "$row"
    name=${fields[0]:-} expected=${fields[2]:-} want=${fields[3]:-}
    # shellcheck disable=SC2206 # the command's words, split on spaces; an empty one (no URL) is kept by the table
    call=(${fields[1]:-})
    [[ "$name" != "previous none" ]] || call=(previous_deployment "" everyone)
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
if [[ "$status" == 0 || "$out" != *"$site/stallwait/deployment.txt does not hold pipeline 7's deployment"*"timed out"* ]] \
    || (( reads < 2 )) || ! python3 -I -c 'import sys; sys.exit(0 if float(sys.argv[1]) <= 10 else 1)' "$took"; then
    echo "FAIL: await_deployment on a stalled site: status $status, $reads reads, ${took}s, '$out'" >&2
    failures=$((failures + 1))
fi

# The publish itself uses them: with a site that stalls everywhere it fails on the previous deployment.txt before
# the POST; with one that stalls on the newest version's index.html, after the POST, naming that URL.
ran=$((ran + 1))
STUB_PAGES="$site/stall" run_stubbed '"main"' 0.1.15
if ! grep -qF "$site/stall/deployment.txt did not answer: it timed out" "$stubs/out" || [[ -f "$stubs/post.json" ]]; then
    echo "FAIL: a publish to a stalled site did not stop on the previous deployment.txt before the POST:" \
        "$(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
ran=$((ran + 1))
STUB_PAGES="$site/post" run_stubbed '"main"' 0.1.15
if ! grep -qF "$site/post/0.1.15/index.html did not answer: it timed out" "$stubs/out" || [[ ! -f "$stubs/post.json" ]]; then
    echo "FAIL: a publish whose site stalls after the deployment did not fail on it after the POST:" \
        "$(cat "$stubs/out")" >&2
    failures=$((failures + 1))
fi
# On a site readable by everyone, the command's own wait for the deployment and its reads of latest/VERSION and
# versions.txt: each stalls in turn after the POST, and the publish must fail on it, naming it. late answers the read
# before the POST and stalls on every one after it, so the wait times out on each try.
publish_cases=(
    "late|$site/late/deployment.txt does not hold pipeline 7's deployment after 4 seconds (the last read timed out)"
    "version|$site/version/latest/VERSION did not answer: it timed out"
    "list|$site/list/versions.txt did not answer: it timed out"
)
for row in "${publish_cases[@]}"; do
    split_row "$row"
    base=${fields[0]:-} want=${fields[1]:-}
    ran=$((ran + 1))
    STUB_PUBLIC=yes STUB_PAGES="$site/$base" run_stubbed '"main"' 0.1.15
    if ! grep -qF "$want" "$stubs/out" || [[ ! -f "$stubs/post.json" ]]; then
        echo "FAIL: a publish to a public site stalling at $base did not fail on it after the POST: $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done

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
    printf '%s\n' "$pom" > "$configs/pom.xml"
    ran=$((ran + 1))
    got=$(site_versions "$configs/pom.xml")
    [[ "$got" == *"$expected"* ]] || { echo "FAIL: site_versions, $name: expected '$expected', got '$got'" >&2; failures=$((failures + 1)); }
done
# The script's default is the parent's own value.
ran=$((ran + 1))
if [[ "$(site_versions "$root/pom.xml")" != "$site_versions_default pom" ]]; then
    echo "FAIL: the parent's pom.xml gives '$(site_versions "$root/pom.xml")', the script's default is $site_versions_default" >&2
    failures=$((failures + 1))
fi

# sort_versions sorts as javadoc_versions does, every part as a number, so that the version just stored takes its
# place by the same order the registry's list is read in after the deployment (#41).
ran=$((ran + 1))
got=$(printf '%s\n' 0.1.13.10 0.1.12 "" 0.1.13.2 0.1.12 0.1.9 | sort_versions | tr '\n' ' ')
if [[ "$got" != "0.1.9 0.1.12 0.1.13.2 0.1.13.10 " ]]; then
    echo "FAIL: sort_versions gave '$got'" >&2
    failures=$((failures + 1))
fi

# The posted list (#41): the newest K of the stored versions. The stub refuses the POST without STUB_PAGES, so the
# publish stops there. name|K in the root POM|the version published|the list the POST must carry|words the output holds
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
    if [[ ! -f "$stubs/post.json" ]] || ! grep -qF "$want" "$stubs/out" || ! python3 -I -c '
import json, sys
sys.exit(0 if json.load(open(sys.argv[1]))["inputs"]["versions"] == sys.argv[2] else 1)' "$stubs/post.json" "$want_list"; then
        echo "FAIL: retention, $name: wanted '$want_list' and '$want': $(cat "$stubs/post.json" 2> /dev/null) $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done
# A bad K refuses before any POST, --store-only and --check included.
for mode in "" --store-only --check; do
    stub_keep two
    ran=$((ran + 1))
    # shellcheck disable=SC2086 # an empty mode is no argument
    STUB_STORED=$stored_five run_stubbed '"main"' $mode 0.1.15
    if [[ -f "$stubs/post.json" ]] || ! grep -qF "refused: soliscode.javadoc.site.versions in the root POM is 'two'" "$stubs/out"; then
        echo "FAIL: a bad K ${mode:-in a publish} was not refused before the POST: $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done

# Whole publishes to a site readable by everyone, past step 8 (#41). The trace holds the job's lines among what a raw
# trace has around them (a timestamp, ANSI escapes, \r, the command's echo), and only the cleaned lines are printed.
# name|K|the site|expected: published, or words of the failure
printf '%s\r\n' $'section_start:1:step_script\r\e[0K\e[32;1m$ sh scripts/pages-site.sh\e[0;m' \
    $'2026-11-26T10:00:00.000000Z 01O \e[0;mpages-site.sh: the site is 900 bytes (0% of the cap of 1000000000) and 20 entries (0% of the cap of 200000)\e[0;m' \
    > "$stubs/trace-pass"
whole_cases=(
    "two versions served for K at 2|2|flip-two|published:"
    "three versions served for K at 2|2|flip-three|the site holds 0.1.13 0.1.14 0.1.15 but the registry 0.1.14 0.1.15"
    "an old job's copy at latest/|2|flip-copy|published:"
    "a rewrite to the wrong version|2|flip-wrong|latest/allclasses-index.html is not 0.1.15's"
    "latest/ sending the reader to another version|2|flip-elsewhere|latest/ neither sends the reader to ../0.1.15/ nor is 0.1.15's index page"
    "latest without its slash not redirected|2|flip-noslash|latest answered 200 with no redirect, not a redirect to latest/"
    "a rewrite to an older version whose deep link is the same|2|flip-stale|latest/soliscode-version.txt holds '0.1.14', not 0.1.15"
    "the job's latest/ page with no marker served|2|flip-unmarked|latest/soliscode-version.txt answered 404"
)
for row in "${whole_cases[@]}"; do
    IFS='|' read -r name keep base want <<< "$row"
    stub_keep "$keep"
    cp "$stubs/trace-pass" "$stubs/trace"
    ran=$((ran + 1))
    STUB_PUBLIC=yes STUB_STORED=$stored_five STUB_PAGES="$site/$base" run_stubbed '"main"' 0.1.15
    if ! grep -qF "$want" "$stubs/out" \
        || ! grep -qxF 'pages-site.sh: the site is 900 bytes (0% of the cap of 1000000000) and 20 entries (0% of the cap of 200000)' "$stubs/out" \
        || grep -qF 'sh scripts/pages-site.sh' "$stubs/out"; then
        echo "FAIL: $name: wanted '$want' and the cleaned size line alone: $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done
rm -f "$stubs/trace"

# The job refused the site: the publish ends with the job's line and the advice, which names K, and says a smaller
# one helps only where the site of the newest alone is within the caps and K is above 1.
# name|K|the versions stored|the refusal's end|the advice
refused_cases=(
    "a smaller K helps|3|$stored_five|within the caps|lower soliscode.javadoc.site.versions (now 3, soliscode.javadoc.site.versions in pom.xml) in the root pom.xml, below the 3 versions deployed"
    "the newest alone over|3|$stored_five|also over the cap|no smaller soliscode.javadoc.site.versions helps (now 3"
    "K at 1 already|1|$stored_five|within the caps|no smaller soliscode.javadoc.site.versions helps (now 1"
    "one version stored, K at 3|3|0.1.15|within the caps|no smaller soliscode.javadoc.site.versions helps (now 3"
)
for row in "${refused_cases[@]}"; do
    IFS='|' read -r name keep stored_list fits want <<< "$row"
    stub_keep "$keep"
    printf '%s\r\n' "$ sh scripts/pages-site.sh" \
        "2026-11-26T10:00:00Z 01O pages-site.sh: refused: the site of versions 0.1.15 is 9 bytes and 9 entries, over GitLab.com's Pages cap of 5 bytes; a site of the newest, 0.1.15, alone would be 9 bytes and 9 entries, $fits" \
        > "$stubs/trace"
    ran=$((ran + 1))
    STUB_STATE=failed STUB_STORED=$stored_list STUB_PAGES="$site/ok" run_stubbed '"main"' 0.1.15
    if ! grep -qF "$want" "$stubs/out" || ! grep -qF 'from the next release on' "$stubs/out" \
        || ! grep -q '^pages-site.sh: refused: the site of versions 0.1.15 ' "$stubs/out" || grep -qF 'published:' "$stubs/out"; then
        echo "FAIL: the refusal, $name: wanted '$want': $(cat "$stubs/out")" >&2
        failures=$((failures + 1))
    fi
done
rm -f "$stubs/trace"
stub_keep ""

expected_count=$(( ${#refusal_cases[@]} + ${#audience_cases[@]} + 2 + ${#branch_cases[@]} + 1 + ${#lookup_cases[@]} + 3 \
    + 5 + ${#site_cases[@]} + 2 + 2 + ${#publish_cases[@]} \
    + ${#keep_cases[@]} + 1 + 1 + ${#retention_cases[@]} + 3 + ${#whole_cases[@]} + ${#refused_cases[@]} ))
if (( ran != expected_count || ran == 0 )); then
    echo "test-publish-javadoc.sh: ran $ran of $expected_count cases" >&2
    exit 1
fi
if (( failures > 0 )); then
    echo "test-publish-javadoc.sh: $failures of $ran failed" >&2
    exit 1
fi
echo "test-publish-javadoc.sh: all $ran cases passed"
