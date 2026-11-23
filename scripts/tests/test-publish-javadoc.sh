#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The test of publish-javadoc.sh's exposure check, exposure_refusal, on a table of a project's settings (each
# refusal and each pass), of pages_audience, who it expects can read the site, of site_build, that the child project
# that shows the site build runs no test builds with it, and of runner_lookup, what the runner config holds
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

expected_count=$(( ${#refusal_cases[@]} + ${#audience_cases[@]} + 1 + ${#lookup_cases[@]} ))
if (( ran != expected_count || ran == 0 )); then
    echo "test-publish-javadoc.sh: ran $ran of $expected_count cases" >&2
    exit 1
fi
if (( failures > 0 )); then
    echo "test-publish-javadoc.sh: $failures of $ran failed" >&2
    exit 1
fi
echo "test-publish-javadoc.sh: all $ran cases passed"
