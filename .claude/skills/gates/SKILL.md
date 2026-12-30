---
name: gates
description: Run the build and its gates for what the current branch changed — scripts/verify.sh, which picks the merge's run from the changed paths (the plugin's and scripts' tests alone, or the full verify that builds the parent and soliscode-build-tools and runs the child projects under soliscode-parent-it (one that passes every gate, one per gate that must fail on it, even with the gate's own skip switch set)) — one Maven build at a time, and report green or the failures. Use before saying a task is done or before "commit and merge".
argument-hint: "[verify]"
---

# Run the gates

This project's only Java code is the architecture rules (`soliscode-architecture`, with unit tests and the gates of its own, #17), so its gates are the child projects under `soliscode-parent-it/src/it/`, built by the invoker plugin at `integration-test`: `passing` must pass every gate (and its site must use the build-tools stylesheet), and each `*-finding` project must fail on its own gate, which its `verify.groovy` checks. A child project that fails, or a gate that does not fire, is a failure, like a compile error.

Never pass `-Dinvoker.skip`, `-DskipTests`, `-Dmaven.test.skip.exec`, `-Djacoco.skip`, `-Dcheckstyle.skip`, `-Dmaven.javadoc.skip`, `-Denforcer.skip`, `-P '!error-prone'` or an ErrorProne option that demotes or turns off a check, `-Dmaven.test.skip`, `-Dmaven.test.failure.ignore` or `-Djacoco.haltOnFailure=false` to the verify, and add no property to the parent that turns a gate off or lowers it, unless the user approves it in this session.

**Which gates exist today.** `CLAUDE.md`, "The gates a child gets", marks each Built or Designed. Run what is built; for one still Designed, say in the report that it does not run yet. Don't treat a Designed gate's silence as a pass.

**Never run two Maven builds at once.** They share `target/` directories and `~/.m2`. Run each in the background with output to a log in the scratchpad, and wait for the notification.

0. **The category** (#43; [categories.md](../../../docs/design/reference/categories.md)). While implementing, after each change: `scripts/verify.sh --iterate`, the iteration category (the plugin's and the scripts' tests, the link check, then `mvn -P soliscode-iterate verify` with the child project `passing` alone, or those `SOLISCODE_INVOKER_TEST` names), about a minute, recording nothing. Before "commit and merge": `scripts/verify.sh`, the pre-merge category, below. Before a release: `scripts/verify.sh --release` (the `release` skill).
1. **The run.** `scripts/verify.sh` picks it from what the branch changed since `main` (#40; [build-and-test.md](../../../docs/design/reference/build-and-test.md), "What a merge's verify runs"): where every changed path is on its scoped list (the plugin, `.claude/`, the documents, `scripts/publish-javadoc.sh`, `scripts/test-plugin.sh`, `scripts/tests/`, `.github/`, the linters' settings), it runs the plugin's tests, every `scripts/tests/test-*.sh` and the guide's link check, and since #52 the linters (`scripts/checks.sh lint`), with no Maven, in about a minute; any other path, or none, gets the full verify. Its first line says which, and why. Either, green, is enough to merge; a release needs a full one (the `release` skill). Don't keep a table of your own: `scripts/lib/scope.sh` is the one list.
2. **By hand, beside it**: after a change to `claude-plugin/**`, `/reload-plugins` and try what changed in this session; after a change to the documents, that the commands `CLAUDE.md`, `build-and-test.md` and the guide give still exist. Optionally, a task on the performance modules or a `performance-*` child project runs the ones it touches, by name (`-Dinvoker.test`), after the verify: useful, never required to merge; the whole set runs before the next release, in `scripts/verify.sh --release`.
   Since #52 a full run ends with a scan for known vulnerabilities ([script-checks.md](../../../docs/design/reference/script-checks.md)), so it needs the network, and it can fail on a branch that changed no dependency, when one was published. Update the version, or ask the user before an entry in `osv-scanner.toml`; until a full run passes, every merge's verify is a full one.
3. **Commands**:

   ```bash
   # The merge's verify: scoped or full, as the changed paths need. The full one, from clean: the plugin's and the scripts' tests, the enforcer, the
   # build-tools jar, the rules jar, the performance modules, and the child projects but the twenty-nine performance-* ones (since #33 they run before a
   # release, not a merge), each building against this build's parent, soliscode-build-tools, soliscode-architecture and the performance modules. verify.sh
   # writes its own log and, when green, its record. The full one takes about five minutes, longer where a performance module's main code changed (#48: the mutation gate runs its changed lines); a release's (--release) takes about half an hour more, for every mutant. The first run downloads plugins. --full forces it.
   scripts/verify.sh > <log> 2>&1; echo "exit $?"
   head -1 <log>; tail -3 <log>; grep -E 'Passed:|BUILD|ERROR|The build exited' "$(git rev-parse --git-common-dir)/soliscode/verify.log" | tail -20

   # Optional, never required to merge: the performance-* child projects a change touches, by name, one Maven build, after the verify
   mvn -B -Dinvoker.test='performance-release-check*' verify > <log> 2>&1; echo "exit $?"
   ```

   A child project's own log is `soliscode-parent-it/target/it/<project>/build.log`; read it for why one failed. Run the verify last, once nothing else is to change, and edit nothing while it runs: its record is keyed by the working copy's tree, so an edit during or after it leaves the merge without a record. In between, after each fix, run the changed script's own test or the one child project it touches, not the verify.
4. **The timing report** (#43, the user's decision: here it is tested on a child project, not run on this repository's own verify). After a green full run, post the report the child project `timing-report` made from its own build, `soliscode-parent-it/target/it/timing-report/target/timings.md`, to the task's issue (`glab issue note N`), and show it in the report. A scoped or an iteration run has none.
5. **Report** green or red: for a scoped run, its first line and its `green (scoped: N changed paths, …)` line; for a full one, the invoker's summary (`Passed: 31, Failed: 0, Errors: 0, Skipped: 0`) and, for a failure, the project and its first failing lines. A child project that fails and then passes on a re-run is reported as flaky with the failure, never as green.
