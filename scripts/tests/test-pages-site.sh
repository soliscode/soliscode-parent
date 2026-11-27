#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The test of scripts/pages-site.sh, the pages job's work (#41; docs/design/reference/documentation.md, section 3.8):
# the site it lays out (each version, latest/'s two files and its rule, the index and the files publish-javadoc.sh
# reads), its size line, its warning near GitLab's caps and its refusal over them, with the site of the newest alone,
# which must be what a run with that version alone measures; caps that are not digits, no versions, and a measure
# that fails (a find that fails, a file it cannot read, a marker it cannot write). Each run uses the developer's sh
# and tools, with a wget stub that serves a small zip; where Docker runs and the job's image is here already, the
# layout and a refusal run again in it, so that busybox's ash and tools are proved too. scripts/verify.sh runs it.
#
# Usage: scripts/tests/test-pages-site.sh

set -euo pipefail

root=$(git rev-parse --show-toplevel)
script="$root/scripts/pages-site.sh"
image=alpine:3.22.2
work=$(mktemp -d "${TMPDIR:-/tmp}/test-pages-site.XXXXXX")
trap 'chmod -R u+rwX "$work" 2> /dev/null || true; rm -rf "$work"' EXIT

# A version's Javadoc: an index page and a deep link, as small as a zip of one holds.
mkdir -p "$work/javadoc" "$work/bin" "$work/broken-find" "$work/broken-unzip" "$work/broken-mktemp"
printf '<html>a version</html>\n' > "$work/javadoc/index.html"
printf '<html>all classes</html>\n' > "$work/javadoc/allclasses-index.html"
(cd "$work/javadoc" && zip -qr "$work/javadoc.zip" .)
# The stubs are POSIX sh, so that the same ones serve the run in the job's image, which has no Bash. wget copies the
# zip to its -O; the others break one tool each: find prints a few paths and fails, unzip makes a file unreadable,
# and mktemp gives a marker that cannot be written.
wget_stub=(
    '#!/bin/sh'
    'out=""'
    'while [ $# -gt 0 ]; do [ "$1" = -O ] && out=$2; shift; done'
    'cp "$STUB_ZIP" "$out"'
)
printf '%s\n' "${wget_stub[@]}" > "$work/bin/wget"
find_stub=('#!/bin/sh' 'echo public' 'echo public/x' 'exit 1')
printf '%s\n' "${find_stub[@]}" > "$work/broken-find/find"
unzip_stub=('#!/bin/sh' "$(command -v unzip)"' "$@"' 'for d; do :; done' 'chmod 000 "$d/index.html"')
printf '%s\n' "${unzip_stub[@]}" > "$work/broken-unzip/unzip"
mktemp_stub=('#!/bin/sh' 'f=$STUB_WORK/marker.$$' ': > "$f"' 'chmod 444 "$f"' 'echo "$f"')
printf '%s\n' "${mktemp_stub[@]}" > "$work/broken-mktemp/mktemp"
chmod +x "$work/bin/wget" "$work/broken-find/find" "$work/broken-unzip/unzip" "$work/broken-mktemp/mktemp"

failures=0
ran=0
fail() {
    echo "FAIL: $*" >&2
    failures=$((failures + 1))
}

# Runs the script in $work/run with the versions $1, the Pages URL $2, and NAME=value settings after them (an extra
# PATH directory as EXTRA=<dir>); its output in out, its status in status.
site_run() {
    local versions=$1 pages_url=$2 extra=""
    shift 2
    local settings=()
    for setting in "$@"; do
        [[ "$setting" != EXTRA=* ]] && settings+=("$setting") || extra="${setting#EXTRA=}:"
    done
    rm -rf "$work/run"
    mkdir "$work/run"
    status=0
    out=$(cd "$work/run" && env -u PAGES_SITE_CAP -u PAGES_SITE_ENTRY_CAP PATH="$extra$work/bin:$PATH" \
        STUB_ZIP="$work/javadoc.zip" STUB_WORK="$work" VERSIONS="$versions" CI_PAGES_URL="$pages_url" \
        CI_PROJECT_TITLE=example CI_API_V4_URL=https://gitlab.example/api/v4 CI_PROJECT_ID=1 CI_PIPELINE_ID=9 \
        ${settings[@]+"${settings[@]}"} sh "$script" < /dev/null 2>&1) || status=$?
}

# The figures of the size line in out: bytes, the archive's bound, which the byte cap is compared with, and entries.
figures() {
    sed -nE 's/^pages-site\.sh: the site is ([0-9]+) bytes, at most ([0-9]+) as an archive .*, and ([0-9]+) entries .*/\1 \2 \3/p' <<< "$out"
}

# The layout, on the default domain: each version, latest/ with exactly its two files, the rule with the site's
# path, the index, versions.txt and the deployment files, and the size line.
ran=$((ran + 1))
site_run "0.1.12 0.1.13 0.1.14" https://soliscode.gitlab.io/soliscode-library
public="$work/run/public"
latest_files=$(cd "$public/latest" && find . -type f | LC_ALL=C sort | tr '\n' ' ')
if (( status != 0 )) \
    || [[ ! -f "$public/0.1.12/index.html" || ! -f "$public/0.1.14/allclasses-index.html" ]] \
    || [[ "$(cat "$public/0.1.12/soliscode-version.txt")" != 0.1.12 || "$(cat "$public/0.1.14/soliscode-version.txt")" != 0.1.14 ]] \
    || [[ "$latest_files" != "./VERSION ./index.html " ]] \
    || [[ "$(cat "$public/latest/VERSION")" != 0.1.14 ]] \
    || ! grep -qF 'url=../0.1.14/' "$public/latest/index.html" \
    || [[ "$(cat "$public/_redirects")" != "/soliscode-library/latest/* /soliscode-library/0.1.14/:splat 200" ]] \
    || [[ "$(cat "$public/versions.txt")" != $'0.1.12\n0.1.13\n0.1.14' ]] \
    || [[ "$(cat "$public/deployment.txt")" != 9 || ! -f "$public/deployment-9.txt" ]] \
    || ! grep -qF '<li><a href="0.1.12/">0.1.12</a></li>' "$public/index.html" \
    || ! grep -qF '<a href="latest/">latest</a> (0.1.14)' "$public/index.html" \
    || [[ -z "$(figures)" ]]; then
    fail "the site's layout: status $status, latest/ holds '$latest_files', output '$out'"
fi
# The bytes and the entries the line gives are those of every file and every entry under public/, and the archive's
# bound is the bytes, each path twice and 256 bytes for each entry.
ran=$((ran + 1))
site_bytes=$(find "$public" -type f -exec cat {} + | wc -c | tr -d ' ')
site_entries=$(find "$public" | wc -l | tr -d ' ')
site_paths=$(cd "$work/run" && find public | wc -c | tr -d ' ')
want="$site_bytes $((site_bytes + 2 * site_paths + 256 * site_entries)) $site_entries"
[[ "$(figures)" == "$want" ]] || fail "the size line gives '$(figures)', but the site is '$want'"

# With the unique domain on, the rule has no prefix.
ran=$((ran + 1))
site_run "0.1.13 0.1.14" https://soliscode-library-abc123.gitlab.io
[[ "$status" == 0 && "$(cat "$work/run/public/_redirects")" == "/latest/* /0.1.14/:splat 200" ]] \
    || fail "with no path, the rule is '$(cat "$work/run/public/_redirects" 2> /dev/null)', status $status: $out"

# The site of the newest alone, measured where a site is refused, must be what a run with the newest alone measures.
# So the newest's own run gives the caps the cases below are set from: at them a site passes, over them it is refused.
site_run 0.1.14 https://soliscode.gitlab.io/soliscode-library
read -r one_raw one_bytes one_entries <<< "$(figures)"
url=https://soliscode.gitlab.io/soliscode-library
three="0.1.12 0.1.13 0.1.14"
# name|the caps (bytes, entries)|expected status|words the output must hold
refusal_cases=(
    "bytes, the newest alone exactly at the cap|$one_bytes 200000|1|over GitLab.com's Pages cap of $one_bytes bytes; a site of the newest, 0.1.14, alone would be $one_raw bytes, at most $one_bytes as an archive, and $one_entries entries, within the caps"
    "bytes, the newest alone over the cap|$((one_bytes - 1)) 200000|1|alone would be $one_raw bytes, at most $one_bytes as an archive, and $one_entries entries, also over the cap"
    "entries, the newest alone exactly at the cap|1000000000 $one_entries|1|over GitLab.com's Pages cap of $one_entries entries; a site of the newest, 0.1.14, alone would be $one_raw bytes, at most $one_bytes as an archive, and $one_entries entries, within the caps"
    "entries, the newest's directory under the cap but its site over it|1000000000 $((one_entries - 1))|1|also over the cap"
    "both caps|$((one_bytes - 1)) $((one_entries - 1))|1|over GitLab.com's Pages cap of $((one_bytes - 1)) bytes and $((one_entries - 1)) entries;"
    "a site well under the caps|1000000000 200000|0|of the cap of 1000000000), and"
)
for row in "${refusal_cases[@]}"; do
    IFS='|' read -r name caps want_status want <<< "$row"
    read -r cap entry_cap <<< "$caps"
    ran=$((ran + 1))
    site_run "$three" "$url" PAGES_SITE_CAP="$cap" PAGES_SITE_ENTRY_CAP="$entry_cap"
    if [[ "$status" != "$want_status" || "$out" != *"$want"* ]] \
        || { [[ "$want_status" == 1 ]] && ! grep -q '^pages-site.sh: refused: the site of versions 0.1.12 0.1.13 0.1.14 is ' <<< "$out"; }; then
        fail "$name: status $status (expected $want_status), output '$out'"
    fi
done
# A site whose bytes are within the byte cap but whose archive's bound is not is refused: GitLab caps the archive.
ran=$((ran + 1))
site_run 0.1.14 "$url" PAGES_SITE_CAP="$one_raw"
[[ "$status" == 1 && "$out" == *"over GitLab.com's Pages cap of $one_raw bytes;"* ]] \
    || fail "a site of $one_raw bytes, at most $one_bytes as an archive, at a cap of $one_raw: status $status, $out"
# The newest's directory holds fewer entries than the site of it alone: the case above is the edge it names.
ran=$((ran + 1))
site_run "$three" "$url"
(( $(find "$work/run/public/0.1.14" | wc -l) <= one_entries - 1 )) \
    || fail "the newest's directory is not under the site of it alone by the files the site adds"

# The warning: just above 80% of a cap passes, with it; well under, without.
read -r _ three_bytes three_entries <<< "$(figures)"
ran=$((ran + 1))
site_run "$three" "$url" PAGES_SITE_CAP=$((three_bytes * 100 / 81))
[[ "$status" == 0 && "$out" == *"pages-site.sh: warning: the site is near GitLab's cap"* ]] \
    || fail "a site at 81% of the byte cap: status $status, no warning: $out"
ran=$((ran + 1))
site_run "$three" "$url" PAGES_SITE_ENTRY_CAP=$((three_entries * 100 / 81))
[[ "$status" == 0 && "$out" == *"warning: the site is near GitLab's cap"* ]] \
    || fail "a site at 81% of the entry cap: status $status, no warning: $out"
ran=$((ran + 1))
site_run "$three" "$url"
[[ "$status" == 0 && "$out" != *warning* ]] || fail "a small site warned, or failed: status $status, $out"

# What refuses before anything is laid out: caps that are not digits, no versions, no Pages URL.
# name|versions|settings|words of the refusal
early_cases=(
    "a byte cap not digits|$three|PAGES_SITE_CAP=1e9|PAGES_SITE_CAP ('1e9') is not a whole number of bytes"
    "an entry cap not digits|$three|PAGES_SITE_ENTRY_CAP=|PAGES_SITE_ENTRY_CAP ('') is not a whole number of entries"
    "a byte cap of 0|$three|PAGES_SITE_CAP=0|refused: PAGES_SITE_CAP is 0"
    "a byte cap of 000|$three|PAGES_SITE_CAP=000|refused: PAGES_SITE_CAP is 0"
    "an entry cap of 0|$three|PAGES_SITE_ENTRY_CAP=0|refused: PAGES_SITE_ENTRY_CAP is 0"
    "no versions||PAGES_SITE_CAP=1000000000|refused: no versions given"
)
ran=$((ran + 1))
site_run "$three" "" PAGES_SITE_CAP=1000000000
[[ "$status" == 1 && "$out" == *"refused: CI_PAGES_URL is not set"* ]] || fail "no Pages URL: status $status, output '$out'"
# Caps with leading zeros are read as decimal, by the size line and the refusal alike, not as sh's octal.
# name|setting|the size line's cap|the refusal's cap
octal_cases=(
    "a byte cap of 08|PAGES_SITE_CAP=08|of the cap of 8)|over GitLab.com's Pages cap of 8 bytes;"
    "an entry cap of 010|PAGES_SITE_ENTRY_CAP=010|of the cap of 10)|over GitLab.com's Pages cap of 10 entries;"
)
for row in "${octal_cases[@]}"; do
    IFS='|' read -r name setting size want <<< "$row"
    ran=$((ran + 1))
    site_run "$three" "$url" "$setting"
    [[ "$status" == 1 && "$out" == *"$size"* && "$out" == *"$want"* ]] || fail "$name: status $status, output '$out'"
done
for row in "${early_cases[@]}"; do
    IFS='|' read -r name versions setting want <<< "$row"
    ran=$((ran + 1))
    site_run "$versions" "$url" "$setting"
    [[ "$status" == 1 && "$out" == *"$want"* && "$out" != *"the site is"* ]] \
        || fail "$name: status $status, output '$out'"
done

# A measure that fails refuses, before any comparison, and never gives a size line: a find that prints a few paths
# and fails, a file it cannot read, a marker that cannot be written. The last two hold only for a user that is not
# root, who could read and write them anyway, so they are cases of this run alone.
# name|the PATH directory with the broken tool|words of the refusal
measure_cases=(
    "a find that fails|$work/broken-find|refused: the site could not be measured (its bytes)"
)
if (( $(id -u) != 0 )); then
    measure_cases+=(
        "a file that cannot be read|$work/broken-unzip|refused: the site could not be measured (its bytes)"
        "a marker that cannot be written|$work/broken-mktemp|refused: the site could not be measured (its bytes)"
    )
fi
for row in "${measure_cases[@]}"; do
    IFS='|' read -r name dir want <<< "$row"
    ran=$((ran + 1))
    site_run "$three" "$url" EXTRA="$dir"
    [[ "$status" == 1 && "$out" == *"$want"* && "$out" != *"the site is"* ]] \
        || fail "$name: status $status, output '$out'"
done

# In the job's image, where it is here already (never pulled): the inputs go in as a tar on standard input, since
# Docker on a Mac may share only the home directory with its VM, and public/ and the run's output come back as a tar
# on standard output, the script's status as docker run's. There: the layout; a refusal whose site of the newest
# alone is exactly at the cap, which busybox's find -prune must measure as a run of the newest alone does; and, as a
# user that is not root, a file it cannot read among enough files that find runs cat in several batches, of which
# busybox's find reports only the last. $3, many, swaps in an unzip that adds those files.
in_image() {
    local versions=$1 cap=$2 many=${3:-}
    rm -rf "$work/image" "$work/back"
    mkdir -p "$work/image/bin" "$work/back"
    cp "$script" "$work/image/pages-site.sh"
    cp "$work/javadoc.zip" "$work/image/javadoc-stub.zip"
    cp "$work/bin/wget" "$work/image/bin/wget"
    if [[ -n "$many" ]]; then
        local many_unzip=(
            '#!/bin/sh'
            '/usr/bin/unzip "$@"'
            'for d; do :; done'
            'i=0'
            'while [ $i -lt 6000 ]; do echo x > "$d/a-file-with-a-long-name-to-fill-the-argument-list-$i.html"; i=$((i + 1)); done'
            'for f in "$d"/*; do chmod 000 "$f"; break; done'
        )
        printf '%s\n' "${many_unzip[@]}" > "$work/image/bin/unzip"
        chmod +x "$work/image/bin/unzip"
    fi
    status=0
    tar -C "$work/image" -cf - . | docker run -i --rm --network none ${many:+--user 1000:1000} "$image" sh -c '
        mkdir /tmp/w && tar -xf - -C /tmp/w && cd /tmp/w
        s=0
        PATH=/tmp/w/bin:$PATH STUB_ZIP=/tmp/w/javadoc-stub.zip VERSIONS="$1" CI_PAGES_URL=https://soliscode.gitlab.io/lib \
            CI_PROJECT_TITLE=example CI_API_V4_URL=u CI_PROJECT_ID=1 CI_PIPELINE_ID=9 PAGES_SITE_CAP="$2" \
            sh pages-site.sh > out.txt 2>&1 || s=$?
        chmod -R u+r public 2> /dev/null
        tar -cf - public out.txt
        exit $s' image "$versions" "$cap" > "$work/back.tar" || status=$?
    tar -xf "$work/back.tar" -C "$work/back" 2> /dev/null || true
    out=$(cat "$work/back/out.txt" 2> /dev/null || true)
}
if docker image inspect "$image" > /dev/null 2>&1; then
    ran=$((ran + 1))
    in_image "0.1.13 0.1.14" 1000000000
    if [[ "$status" != 0 || "$(cat "$work/back/public/_redirects" 2> /dev/null)" != "/lib/latest/* /lib/0.1.14/:splat 200" ]] \
        || [[ "$(cat "$work/back/public/latest/VERSION" 2> /dev/null)" != 0.1.14 ]] \
        || [[ ! -f "$work/back/public/0.1.13/allclasses-index.html" ]] \
        || [[ "$out" != *"pages-site.sh: the site is "*" entries ("* ]]; then
        fail "in $image: status $status, output '$out'"
    fi
    ran=$((ran + 1))
    in_image "0.1.13 0.1.14" 100
    [[ "$status" == 1 && "$out" == *"refused: the site of versions 0.1.13 0.1.14"*"alone would be"*"also over the cap"* ]] \
        || fail "the refusal in $image: status $status, output '$out'"
    ran=$((ran + 1))
    in_image 0.1.14 1000000000
    read -r image_raw image_archive image_entries <<< "$(figures)"
    in_image "0.1.13 0.1.14" "${image_archive:-0}"
    image_one="$image_raw bytes, at most $image_archive as an archive, and $image_entries entries"
    [[ -n "$image_archive" && "$status" == 1 && "$out" == *"alone would be $image_one, within the caps"* ]] \
        || fail "the site of the newest alone in $image ('$image_one'): status $status, output '$out'"
    ran=$((ran + 1))
    in_image 0.1.14 1000000000 many
    [[ "$status" == 1 && "$out" == *"refused: the site could not be measured (its bytes)"* ]] \
        || fail "an unreadable file in an early batch, in $image: status $status, output '$out'"
    image_cases=4
else
    echo "test-pages-site.sh: skipped the run in $image (Docker is not running, or the image is not here)"
    image_cases=0
fi

expected_count=$(( 2 + 1 + ${#refusal_cases[@]} + 1 + 1 + 3 + 1 + ${#early_cases[@]} + ${#octal_cases[@]} + ${#measure_cases[@]} + image_cases ))
if (( ran != expected_count )); then
    echo "test-pages-site.sh: ran $ran of $expected_count cases" >&2
    exit 1
fi
if (( failures > 0 )); then
    echo "test-pages-site.sh: $failures of $ran failed" >&2
    exit 1
fi
echo "test-pages-site.sh: all $ran cases passed"
