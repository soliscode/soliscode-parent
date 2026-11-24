#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The test of publish-javadoc.sh's exposure check, exposure_refusal, on a table of a project's settings (each
# refusal and each pass), of pages_audience, who it expects can read the site, of site_build, that the child project
# that shows the site build runs no test builds with it, of branch_refusal and pipeline_body, the branch the
# pipeline runs on (#36), and of runner_lookup, what the runner config holds
# (docs/design/reference/documentation.md, section 3.2). scripts/verify.sh runs it. The tables are arrays, not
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
# no test (#35): its invoker.goals, the one line that sets them.
goals=$(grep -E '^invoker\.goals *=' "$root/soliscode-parent-it/src/it/publish-javadoc-build/invoker.properties" \
    | sed -E 's/^invoker\.goals *= *//; s/ *$//')
ran=$((ran + 1))
if [[ -z "$goals" || "$goals" != "${site_build[*]}" ]]; then
    echo "FAIL: site_build is '${site_build[*]}', but publish-javadoc-build builds with '$goals'" >&2
    failures=$((failures + 1))
fi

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
    '        printf "{\"id\": 42, \"visibility\": \"private\", \"pages_access_level\": \"private\", \"package_registry_access_level\": \"private\", \"repository_access_level\": \"enabled\", \"default_branch\": %s}\n" "$STUB_BRANCH" ;;'
    '    *"projects/42/packages?"*) echo "[{\"name\": \"javadoc\", \"version\": \"0.1.15\"}]" ;;'
    '    *"projects/42/runners?"*) echo "[{\"description\": \"$STUB_RUNNER\"}]" ;;'
    '    *"projects/42/pipelines?status="*) echo "[]" ;;'
    '    "api projects/42/pages") echo "{}" ;;'
    '    *"--method POST projects/42/pipeline "*) cat > "$STUB_DIR/post.json"; exit 1 ;;'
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
git -C "$stubs/repo" remote add origin git@gitlab.com:soliscode/soliscode-market.git
# Runs the script in the scratch repository with GitLab's default_branch $1 (JSON: "release/1.2+docs", or null), and the
# script's arguments after it; its output goes to $stubs/out.
run_stubbed() {
    local branch=$1
    shift
    rm -f "$stubs/post.json"
    (cd "$stubs/repo" && env -u MAVEN_ARGS -u MAVEN_OPTS -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS -u JDK_JAVA_OPTIONS \
        PATH="$stubs/bin:$PATH" HOME="$stubs/home" STUB_DIR="$stubs" STUB_BRANCH="$branch" STUB_RUNNER="$stub_runner" \
        bash "$root/scripts/publish-javadoc.sh" "$@") > "$stubs/out" 2>&1 || true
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

expected_count=$(( ${#refusal_cases[@]} + ${#audience_cases[@]} + 1 + ${#branch_cases[@]} + 1 + ${#lookup_cases[@]} + 3 ))
if (( ran != expected_count || ran == 0 )); then
    echo "test-publish-javadoc.sh: ran $ran of $expected_count cases" >&2
    exit 1
fi
if (( failures > 0 )); then
    echo "test-publish-javadoc.sh: $failures of $ran failed" >&2
    exit 1
fi
echo "test-publish-javadoc.sh: all $ran cases passed"
