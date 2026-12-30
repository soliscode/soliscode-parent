#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# The test of the licence gate's two allowed lists in soliscode-build-tools (#19; docs/design/reference/build-and-test.md,
# "Licences in the shipped scopes"): shipped-licenses.txt is allowed-licenses.txt without the 20 strong-copyleft
# identifiers the user's decision 6 on #19 names, line for line and in the same order; each of the 20 is on the
# allowed list; and both end with the Classpath exception's expression, which license-merges.txt maps to. scripts/verify.sh
# runs it.
#
# Usage: scripts/tests/test-license-lists.sh

set -euo pipefail

root=$(git rev-parse --show-toplevel)
dir="$root/soliscode-build-tools/src/main/resources/soliscode/license"
refused=(GPL-2.0-only GPL-2.0-or-later GPL-3.0-only GPL-3.0-or-later AGPL-3.0-only AGPL-3.0-or-later
  OSL-1.0 OSL-2.0 OSL-2.1 OSL-3.0 NPOSL-3.0 RPL-1.1 RPL-1.5
  Sleepycat CAL-1.0 CECILL-2.1 LiLiQ-Rplus-1.1 SimPL-2.0 NGPL CERN-OHL-S-2.0)
expression='GPL-2.0-only WITH Classpath-exception-2.0'
failures=0

fail() {
  echo "FAIL: $*" >&2
  failures=$((failures + 1))
}

# The entries of a list as the plugin reads them: every line that is not blank and not a comment.
entries() {
  grep -v -e '^#' -e '^[[:space:]]*$' "$1"
}

allowed=$(entries "$dir/allowed-licenses.txt")
shipped=$(entries "$dir/shipped-licenses.txt")
for id in "${refused[@]}"; do
  grep -qxF -- "$id" <<< "$allowed" || fail "$id is not on allowed-licenses.txt"
  grep -qxF -- "$id" <<< "$shipped" && fail "$id is on shipped-licenses.txt"
done

expected=$(entries "$dir/allowed-licenses.txt" | grep -vxF -f <(printf '%s\n' "${refused[@]}"))
actual=$(entries "$dir/shipped-licenses.txt")
if [[ "$expected" != "$actual" ]]; then
  fail "shipped-licenses.txt is not allowed-licenses.txt without the 20:"
  diff <(printf '%s\n' "$expected") <(printf '%s\n' "$actual") >&2 || true
fi

for list in allowed-licenses.txt shipped-licenses.txt; do
  [[ "$(entries "$dir/$list" | tail -n 1)" == "$expression" ]] || fail "$list does not end with $expression"
done
grep -q "^$expression|" "$dir/license-merges.txt" || fail "license-merges.txt has no line for $expression"

if ((failures > 0)); then
  echo "test-license-lists: $failures failed" >&2
  exit 1
fi
echo "test-license-lists: passed"
