"""SessionStart hook of this repository: say where the shared skills, hooks and rules come from.

This repository works on the soliscode plugin from its working copy, loaded with
`claude --plugin-dir claude-plugin` (docs/design/reference/claude-plugin.md, "This repository's own
copy"). A SessionStart hook cannot refuse a session, so this one only tells Claude what to check.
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
      "hook and the shared rules come from the soliscode plugin in claude-plugin/, loaded with "
      "`claude --plugin-dir claude-plugin` from the repository's root. If no soliscode: skill is "
      "available in this session, stop and tell the user to restart Claude Code that way before doing "
      "anything else.")
sys.exit(0)
