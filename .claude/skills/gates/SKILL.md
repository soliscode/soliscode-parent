---
name: gates
description: Run the build and its gates for what the current branch changed — the full verify through scripts/verify.sh, which builds the parent and soliscode-build-tools and runs the child projects under soliscode-parent-it (one that passes every gate, one per gate that must fail on it, even with the gate's own skip switch set) — one Maven build at a time, and report green or the failures. Use before saying a task is done or before "commit and merge".
argument-hint: "[verify]"
---

# Run the gates

This project's only Java code is the architecture rules (`soliscode-architecture`, with unit tests and the gates of its own, #17), so its gates are the child projects under `soliscode-parent-it/src/it/`, built by the invoker plugin at `integration-test`: `passing` must pass every gate (and its site must use the build-tools stylesheet), and each `*-finding` project must fail on its own gate, which its `verify.groovy` checks. A child project that fails, or a gate that does not fire, is a failure, like a compile error.

Never pass `-Dinvoker.skip`, `-DskipTests`, `-Dmaven.test.skip.exec`, `-Djacoco.skip`, `-Dcheckstyle.skip`, `-Dmaven.javadoc.skip`, `-Denforcer.skip`, `-P '!error-prone'` or an ErrorProne option that demotes or turns off a check, `-Dmaven.test.skip`, `-Dmaven.test.failure.ignore` or `-Djacoco.haltOnFailure=false` to the verify, and add no property to the parent that turns a gate off or lowers it, unless the user approves it in this session.

**Which gates exist today.** `CLAUDE.md`, "The gates a child gets", marks each Built or Designed. Run what is built; for one still Designed, say in the report that it does not run yet. Don't treat a Designed gate's silence as a pass.

**Never run two Maven builds at once.** They share `target/` directories and `~/.m2`. Run each in the background with output to a log in the scratchpad, and wait for the notification.

1. **What changed**: `git diff --name-only main...HEAD` plus `git status --short`.
2. **Select**:

   | Changed | Run |
   |---|---|
   | Markdown, `.claude/**` only | Nothing from Maven; check links (for the user guide, `python3 -I .claude/skills/guide/scripts/check_links.py docs/guide`), and that the commands `CLAUDE.md`, `build-and-test.md` and the guide give still exist |
| `claude-plugin/**`, `.claude-plugin/**` | `scripts/test-plugin.sh` (validates the plugin and runs its hooks' tests, in seconds); then `/reload-plugins` and try what changed in this session. The full verify runs it too |
   | `pom.xml`, `.mvn/**`, `soliscode-build-tools/**`, `soliscode-architecture/**`, `soliscode-performance-api/**`, `soliscode-performance-maven-plugin/**`, `soliscode-performance-fixtures/**`, `soliscode-parent-it/**`, `scripts/**` | The full verify (without the `performance-*` child projects, #33) |
   | `soliscode-performance-*/src/main/**`, `soliscode-parent-it/src/it/performance-*/**` | Optionally the `performance-*` child projects the change touches, by name (`-Dinvoker.test`): useful, never required to merge; the whole set runs before the next release, in `scripts/verify.sh --release` |

3. **Commands**:

   ```bash
   # The full verify, from clean: the plugin's tests, the enforcer, the build-tools jar, the rules jar, the performance modules, and the child projects but the
   # twenty-nine performance-* ones (since #33 they run before a release, not a merge), each building against this build's parent, soliscode-build-tools,
   # soliscode-architecture and the performance modules. verify.sh writes its own log and, when green, its record. About four minutes; the first run downloads plugins.
   scripts/verify.sh > <log> 2>&1; echo "exit $?"
   tail -3 <log>; grep -E 'Passed:|BUILD|ERROR|The build exited' "$(git rev-parse --git-common-dir)/soliscode/verify.log" | tail -20

   # Optional, never required to merge: a task on the performance modules or a performance-* child project may run those it touches, by name,
   # one Maven build, after the full verify
   mvn -B -Dinvoker.test='performance-release-check*' verify > <log> 2>&1; echo "exit $?"
   ```

   A child project's own log is `soliscode-parent-it/target/it/<project>/build.log`; read it for why one failed. Run the full verify last, once nothing else is to change: its record is keyed by the working copy's tree, so an edit after it leaves the merge without a record.

4. **Report** green or red, with the invoker's summary (`Passed: 31, Failed: 0, Errors: 0, Skipped: 0`) and, for a failure, the project and its first failing lines. A child project that fails and then passes on a re-run is reported as flaky with the failure, never as green.
