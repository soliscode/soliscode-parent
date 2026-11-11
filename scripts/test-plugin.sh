#!/usr/bin/env bash
# Copyright 2026 Evan Bergstrom
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

# Tests the Claude Code plugin (docs/design/reference/claude-plugin.md, "Tests"): validates the
# marketplace and the plugin with `claude plugin validate --strict`, checks that their versions and
# names agree, and runs the hooks' tests. verify.sh runs it before Maven; release.sh runs it on the
# release's manifests.
#
# Usage: scripts/test-plugin.sh        (no arguments)

set -euo pipefail

die() { echo "test-plugin.sh: $*" >&2; exit 1; }

[[ $# -eq 0 ]] || die "takes no arguments"
command -v claude > /dev/null || die "claude (Claude Code) is not on the PATH; the plugin cannot be validated"
root=$(git rev-parse --show-toplevel)
cd "$root"

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
# --strict fails on any warning. check_plugin_validation.py reads every part of the result (the
# manifest, and each skill, agent and hooks.json the validator read). On main the plugin has no
# version, on purpose (a version would pin a child that follows main to its first install), so the one
# warning allowed there is that one; a release's manifests, which have the version, must pass with none.
claude plugin validate --strict --json .claude-plugin/marketplace.json > "$tmp/marketplace.json" 2> "$tmp/err" || true
claude plugin validate --strict --json claude-plugin > "$tmp/plugin.json" 2>> "$tmp/err" || true
[[ -s "$tmp/marketplace.json" && -s "$tmp/plugin.json" ]] || { cat "$tmp/err" >&2; die "claude plugin validate gave no result"; }
python3 -I scripts/lib/check_plugin_validation.py .claude-plugin/marketplace.json claude-plugin/.claude-plugin/plugin.json \
    "$tmp/marketplace.json" "$tmp/plugin.json"

# -B: no __pycache__, which would change the working copy that verify.sh's record is keyed by.
python3 -I -B -m unittest discover -s claude-plugin/tests 2> "$tmp/tests" || { cat "$tmp/tests" >&2; die "the hooks' tests failed"; }
tail -3 "$tmp/tests"
echo "test-plugin.sh: green"
