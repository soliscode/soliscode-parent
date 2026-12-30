#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The test of scripts/pages-site.sh, the pages workflow's work (docs/design/reference/documentation.md, section 3;
# github.md, section 2.7), run under the local sh on zips it makes: the site it lays out (each version, the index,
# versions.txt, deployment.txt and the probe, latest/VERSION, and a stub under latest/ for each page of the newest, at
# its depth, whose script, refresh and links resolve to the newest's same page, the script keeping location.hash,
# and none for a file that is not a page), its size line, its warning near the cap and its refusal over it, with the
# site of the newest alone, which must be what a run with that version alone measures; a cap that is not digits, no
# versions, no run id, a bad version, a missing zip, and a measure that fails (a find that fails, a file it cannot
# read, a marker it cannot write). scripts/verify.sh runs it.
#
# Usage: scripts/tests/test-pages-site.sh

set -euo pipefail

root=$(git rev-parse --show-toplevel)
script="$root/scripts/pages-site.sh"
work=$(mktemp -d "${TMPDIR:-/tmp}/test-pages-site.XXXXXX")
trap 'chmod -R u+rwX "$work" 2> /dev/null || true; rm -rf "$work"' EXIT

# Each version's Javadoc, zipped as publish-javadoc.sh stores it: an index page and a deep link at the top, a page
# nested two levels deep, and a file that is not a page; each names its version.
mkdir -p "$work/zips" "$work/broken-find" "$work/broken-unzip" "$work/broken-mktemp"
for v in 0.1.12 0.1.13 0.1.14; do
    d="$work/javadoc-$v"
    mkdir -p "$d/com/example"
    printf '<html>%s</html>\n' "$v" > "$d/index.html"
    printf '<html>all classes of %s</html>\n' "$v" > "$d/allclasses-index.html"
    printf '<html>Thing of %s</html>\n' "$v" > "$d/com/example/Thing.html"
    printf 'var v = "%s";\n' "$v" > "$d/script.js"
    (cd "$d" && zip -qr "$work/zips/javadoc-$v.zip" .)
done
# Stubs that break one tool each: find, when it walks public/ (the measure), prints a few paths and fails; unzip
# makes a file unreadable; mktemp, called for a file (the measure's marker), gives one that cannot be written.
find_stub=('#!/bin/sh' "[ \"\$1\" = public ] || exec $(command -v find)"' "$@"' 'echo public' 'echo public/x' 'exit 1')
printf '%s\n' "${find_stub[@]}" > "$work/broken-find/find"
unzip_stub=('#!/bin/sh' "$(command -v unzip)"' "$@"' 'for d; do :; done' 'chmod 000 "$d/index.html"')
printf '%s\n' "${unzip_stub[@]}" > "$work/broken-unzip/unzip"
mktemp_stub=('#!/bin/sh' "[ \$# -eq 0 ] || exec $(command -v mktemp)"' "$@"' 'f=$STUB_WORK/marker.$$' ': > "$f"' 'chmod 444 "$f"' 'echo "$f"')
printf '%s\n' "${mktemp_stub[@]}" > "$work/broken-mktemp/mktemp"
chmod +x "$work/broken-find/find" "$work/broken-unzip/unzip" "$work/broken-mktemp/mktemp"

failures=0
ran=0
fail() {
    echo "FAIL: $*" >&2
    failures=$((failures + 1))
}

# Runs the script in $work/run with the versions $1 (one argument each, unquoted), and NAME=value settings after them
# (an extra PATH directory as EXTRA=<dir>, the zip directory as ZIPS=<dir>, an unset run id as GITHUB_RUN_ID=); its
# output in out, its status in status.
site_run() {
    local versions=$1 extra="" zips="$work/zips"
    shift
    local settings=(GITHUB_RUN_ID=9)
    for setting in "$@"; do
        case $setting in
            EXTRA=*) extra="${setting#EXTRA=}:" ;;
            ZIPS=*) zips=${setting#ZIPS=} ;;
            *) settings+=("$setting") ;;
        esac
    done
    rm -rf "${work:?}/run"
    mkdir "$work/run"
    status=0
    # shellcheck disable=SC2086 # one argument per version
    out=$(cd "$work/run" && env -u PAGES_SITE_CAP -u GITHUB_RUN_ID PATH="$extra$PATH" STUB_WORK="$work" \
        GITHUB_REPOSITORY=soliscode/example "${settings[@]}" sh "$script" "$zips" $versions < /dev/null 2>&1) \
        || status=$?
}

# The bytes the size line gives.
figure() {
    sed -nE 's/^pages-site\.sh: the site is ([0-9]+) bytes \(.*/\1/p' <<< "$out"
}

# The layout: each version, the index, versions.txt, the deployment files, latest/VERSION, and the size line.
ran=$((ran + 1))
site_run "0.1.12 0.1.13 0.1.14"
public="$work/run/public"
if (( status != 0 )) \
    || [[ "$(cat "$public/0.1.12/index.html")" != "<html>0.1.12</html>" ]] \
    || [[ ! -f "$public/0.1.13/com/example/Thing.html" || ! -f "$public/0.1.14/script.js" ]] \
    || [[ "$(cat "$public/latest/VERSION")" != 0.1.14 ]] \
    || [[ "$(cat "$public/versions.txt")" != $'0.1.12\n0.1.13\n0.1.14' ]] \
    || [[ "$(cat "$public/deployment.txt")" != 9 || ! -f "$public/deployment-9.txt" || -s "$public/deployment-9.txt" ]] \
    || ! grep -qF '<li><a href="0.1.12/">0.1.12</a></li>' "$public/index.html" \
    || ! grep -qF '<a href="latest/">latest</a> (0.1.14)' "$public/index.html" \
    || ! grep -qF '<title>example API reference</title>' "$public/index.html" \
    || [[ -z "$(figure)" ]]; then
    fail "the site's layout: status $status, output '$out'"
fi
# latest/ holds VERSION and a stub for each page of the newest, at the same path, and nothing else: no stub for the
# file that is not a page.
ran=$((ran + 1))
latest_files=$(cd "$public/latest" && find . -type f | LC_ALL=C sort | tr '\n' ' ')
want_files="./VERSION ./allclasses-index.html ./com/example/Thing.html ./index.html "
[[ "$latest_files" == "$want_files" ]] || fail "latest/ holds '$latest_files', not '$want_files'"
# Each stub's script, refresh, canonical link and plain link resolve, from the stub's own directory, to the newest's
# same page, which exists; the script keeps location.hash; and the stub carries none of the page itself.
ran=$((ran + 1))
if ! python3 -I -c '
import os, re, sys
public, newest = sys.argv[1], sys.argv[2]
bad = []
for page in ("index.html", "allclasses-index.html", "com/example/Thing.html"):
    stub = os.path.join("latest", page)
    text = open(os.path.join(public, stub)).read()
    found = {
        "script": re.findall(r"<script>location\.replace\(\"([^\"]+)\" \+ location\.hash\)</script>", text),
        "refresh": re.findall(r"<meta http-equiv=\"refresh\" content=\"0; url=([^\"]+)\">", text),
        "canonical": re.findall(r"<link rel=\"canonical\" href=\"([^\"]+)\">", text),
        "link": re.findall(r"<a href=\"([^\"]+)\">", text),
    }
    want = os.path.join(newest, page)
    for kind, targets in found.items():
        resolved = [os.path.normpath(os.path.join(os.path.dirname(stub), t)) for t in targets]
        if resolved != [want] or not os.path.isfile(os.path.join(public, want)):
            bad.append("%s %s: %s" % (stub, kind, targets))
    if text.index("<script>") > text.index("http-equiv") or "<html>" + newest in text:
        bad.append("%s: the script is not ahead of the refresh, or the stub holds the page" % stub)
if bad:
    print("; ".join(bad))
    sys.exit(1)' "$public" 0.1.14; then
    fail "latest/'s stubs do not send the reader to the newest's same page"
fi
# The bytes the line gives are those of every file under public/.
ran=$((ran + 1))
site_bytes=$(find "$public" -type f -exec cat {} + | wc -c | tr -d ' ')
[[ "$(figure)" == "$site_bytes" ]] || fail "the size line gives '$(figure)', but the site is $site_bytes bytes"

# The site of the newest alone, measured where a site is refused, must be what a run with the newest alone measures.
# So the newest's own run gives the cap the cases below are set from: at it a site passes, over it it is refused.
site_run 0.1.14
one_bytes=$(figure)
three="0.1.12 0.1.13 0.1.14"
# name|the cap|expected status|words the output must hold
refusal_cases=(
    "the newest alone exactly at the cap|$one_bytes|1|over GitHub Pages' cap of $one_bytes bytes; a site of the newest, 0.1.14, alone would be $one_bytes bytes, within the cap"
    "the newest alone over the cap|$((one_bytes - 1))|1|alone would be $one_bytes bytes, also over the cap"
    "a site well under the cap|1000000000|0|of the cap of 1000000000)"
)
for row in "${refusal_cases[@]}"; do
    IFS='|' read -r name cap want_status want <<< "$row"
    ran=$((ran + 1))
    site_run "$three" PAGES_SITE_CAP="$cap"
    if [[ "$status" != "$want_status" || "$out" != *"$want"* ]] \
        || { [[ "$want_status" == 1 ]] && ! grep -q '^pages-site.sh: refused: the site of versions 0.1.12 0.1.13 0.1.14 is ' <<< "$out"; }; then
        fail "$name: status $status (expected $want_status), output '$out'"
    fi
done
# A site exactly at the cap passes.
ran=$((ran + 1))
site_run 0.1.14 PAGES_SITE_CAP="$one_bytes"
[[ "$status" == 0 ]] || fail "a site exactly at the cap: status $status, output '$out'"

# The warning: just above 80% of the cap passes, with it; well under, without.
site_run "$three"
three_bytes=$(figure)
ran=$((ran + 1))
site_run "$three" PAGES_SITE_CAP=$((three_bytes * 100 / 81))
[[ "$status" == 0 && "$out" == *"pages-site.sh: warning: the site is near GitHub Pages' cap"* ]] \
    || fail "a site at 81% of the cap: status $status, no warning: $out"
ran=$((ran + 1))
site_run "$three"
[[ "$status" == 0 && "$out" != *warning* ]] || fail "a small site warned, or failed: status $status, $out"

# What refuses before anything is measured. name|versions|setting|words of the refusal
early_cases=(
    "a cap not digits|$three|PAGES_SITE_CAP=1e9|PAGES_SITE_CAP ('1e9') is not a whole number of bytes"
    "an empty cap|$three|PAGES_SITE_CAP=|PAGES_SITE_CAP ('') is not a whole number of bytes"
    "a cap of 0|$three|PAGES_SITE_CAP=0|refused: PAGES_SITE_CAP is 0"
    "a cap of 000|$three|PAGES_SITE_CAP=000|refused: PAGES_SITE_CAP is 0"
    "no versions||PAGES_SITE_CAP=1000000000|refused: no versions given"
    "no run id|$three|GITHUB_RUN_ID=|refused: GITHUB_RUN_ID ('') is not a run id"
    "a run id not digits|$three|GITHUB_RUN_ID=9x|refused: GITHUB_RUN_ID ('9x') is not a run id"
    "a version not digits|0.1.12 v0.1.13|PAGES_SITE_CAP=1000000000|refused: 'v0.1.13' is not a version"
    "a version that is a pattern|0.1.12 *|PAGES_SITE_CAP=1000000000|refused: '*' is not a version"
    "a version given twice|0.1.12 0.1.12|PAGES_SITE_CAP=1000000000|refused: version 0.1.12 is given twice"
    "a version with no zip|0.1.12 0.1.99|PAGES_SITE_CAP=1000000000|refused: no $work/zips/javadoc-0.1.99.zip"
    "no zip directory|$three|ZIPS=$work/none|refused: no directory of zips at $work/none"
)
for row in "${early_cases[@]}"; do
    IFS='|' read -r name versions setting want <<< "$row"
    ran=$((ran + 1))
    set -f
    site_run "$versions" "$setting"
    set +f
    [[ "$status" == 1 && "$out" == *"$want"* && "$out" != *"the site is"* ]] \
        || fail "$name: status $status, output '$out'"
done
# A cap with leading zeros is read as decimal, by the size line and the refusal alike, not as sh's octal.
ran=$((ran + 1))
site_run "$three" PAGES_SITE_CAP=08
[[ "$status" == 1 && "$out" == *"of the cap of 8)"* && "$out" == *"over GitHub Pages' cap of 8 bytes;"* ]] \
    || fail "a cap of 08: status $status, output '$out'"

# A measure that fails refuses, before any comparison, and never gives a size line: a find that prints a few paths
# and fails, a file it cannot read, a marker that cannot be written. The last two hold only for a user that is not
# root, who could read and write them anyway, so they are cases of such a run alone.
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
    site_run "$three" EXTRA="$dir"
    [[ "$status" == 1 && "$out" == *"$want"* && "$out" != *"the site is"* ]] \
        || fail "$name: status $status, output '$out'"
done

expected_count=$(( 4 + ${#refusal_cases[@]} + 1 + 2 + ${#early_cases[@]} + 1 + ${#measure_cases[@]} ))
if (( ran != expected_count )); then
    echo "test-pages-site.sh: ran $ran of $expected_count cases" >&2
    exit 1
fi
if (( failures > 0 )); then
    echo "test-pages-site.sh: $failures of $ran failed" >&2
    exit 1
fi
echo "test-pages-site.sh: all $ran cases passed"
