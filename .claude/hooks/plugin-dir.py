# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0
"""SessionStart hook of this repository: say where the shared skills, hooks and rules come from.

This repository works on the soliscode plugin from its working copy, loaded with
`claude --plugin-dir claude-plugin` in a terminal, or from a local-scope directory marketplace on the
clone in the desktop app (docs/design/reference/claude-plugin.md, "This repository's own copy" and
"The desktop app"). It runs from this repository's settings whichever plugin is loaded, so it carries
the advice a release's own session hook does not have. A SessionStart hook cannot refuse a session, so this one only tells Claude what to check.
The two refusing hooks are wired in .claude/settings.json from claude-plugin/hooks/, so they run
even when the plugin is not loaded.
"""
import json
import sys

try:
    json.load(sys.stdin)
except ValueError:
    pass  # the event is not needed; never fail a session start on it
print("This repository's shared skills (soliscode:proceed and the rest), its reviewer agents, the approval "
      "hook and the shared rules come from the soliscode plugin in claude-plugin/ of this working copy: "
      "in a terminal, loaded with `claude --plugin-dir claude-plugin` from the repository's root; in the "
      "desktop app, from the local install made once with `claude plugin marketplace add \"$PWD\" --scope "
      "local` and `claude plugin install soliscode@soliscode-main --scope local` (on main, from the root), "
      "in a session on the clone without a worktree. If no soliscode: skill is available in this session, "
      "stop and tell the user to load it one of those ways before doing anything else. If the plugin's "
      "session hook says it was loaded from elsewhere, tell the user that too: a released soliscode "
      "(soliscode@soliscode-1.1.N) enabled for this repository is turned off here with `claude plugin "
      "disable soliscode@soliscode-1.1.N --scope local`, and a release's own hook may only say to use "
      "--plugin-dir.")
sys.exit(0)
