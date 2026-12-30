#!/usr/bin/env bash
# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

# Points this clone at the hooks in scripts/git-hooks/ (docs/design/reference/build-and-test.md, "Git hooks").
# Run once per clone.

set -euo pipefail

root=$(git rev-parse --show-toplevel)
cd "$root"
chmod +x scripts/git-hooks/* scripts/verify.sh scripts/checks.sh scripts/test-plugin.sh scripts/release/release.sh
git config core.hooksPath scripts/git-hooks
echo "install-git-hooks.sh: core.hooksPath is scripts/git-hooks (pre-commit, pre-push)"
