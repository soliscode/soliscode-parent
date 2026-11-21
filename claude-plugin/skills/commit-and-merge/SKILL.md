---
name: commit-and-merge
description: "Commit the current task branch, squash-merge it to main with \"Closes #N\", push main, close out the issue and reconcile blocked tasks. Use only when the user says \"commit and merge\" (or \"commit\" alone, for the first step only) in this conversation, never on your own initiative."
argument-hint: "[#N]"
---

# Commit and merge

Run this only on the user's explicit "commit and merge" for the task on the current branch. It pushes `main` and changes the issue, which cannot be taken back quietly. If the user said only "commit", do step 2 and stop.

1. **Check.** `git rev-parse --abbrev-ref HEAD` gives `T-####-<slug>`; N is its number. Every acceptance box on the issue is ticked and the Outcome is there (`glab issue view N`); if not, stop and say what is missing. The gates for the change have passed on this tree. The branch has been reviewed (`soliscode:codex-review`): the stand-in approved it, and Codex reviewed the approved version, or the issue says why Codex could not.
2. **Commit on the branch.** Stage explicitly: never `git add -A`, `git commit -a` or a bare `git stash`. Never stage `.claude/settings.local.json`, `.mcp.json`, `.claude/scheduled_tasks.lock`, `.claude/worktrees/`, editor files (`.idea/`, `.settings/`, `.classpath`, `.project`, `.factorypath`), or anything under `target/`. Message: `T-####: <summary>`, a body saying what changed, and the `Co-Authored-By:` trailer the session gives.

   **The git hooks** (`scripts/install-git-hooks.sh`; `git config core.hooksPath` says `scripts/git-hooks` once installed) run Maven on each commit, so no other build may be running. If they aren't installed, install them before the first commit. A hook that fails is a failure to fix, like a gate: never `--no-verify`. pre-push refuses to push to `main` any commit that skipped the pre-commit hook.
3. **Squash-merge**, once each of #N's child tasks is closed or ready, with its boxes ticked and its Outcome (`soliscode:gitlab-task`, "Finishing", lists them); add a `-m "Closes #M"` for each open child:

   ```bash
   git checkout main && git pull --ff-only
   # The CLA check, on a current main, before the squash; --merge-request <M> for a branch fetched from merge
   # request !M (git fetch origin merge-requests/<M>/head:T-####-<slug>). Stop unless it exits 0.
   python3 -I "${CLAUDE_PLUGIN_ROOT}/skills/commit-and-merge/scripts/check_cla.py" [--merge-request <M>] main T-####-<slug>
   git merge --squash T-####-<slug>
   git commit -m "T-####: <summary> (squash of T-####-<slug>)" -m "<the check's CLA: lines and quotes, if any>" -m "Closes #N" -m "<the check's Co-Authored-By: trailers, if any, and the session's>"
   git push origin main
   ```

   **The CLA check.** A project without `CLA-SIGNATURES.md` on `main` takes no CLA, and the check passes (exit 0). Exit 1 is a failure: stop and report it. Exit 2 is a list for the maintainer to confirm in person: put it to the user (AskUserQuestion), with the merge request's author from `glab mr view <M>` for a merge request, and only on their word run the check again with `--confirmed` added. On a pass, the check prints lines for the squash commit's message: put the `CLA:` lines and quotes after the body, and its `Co-Authored-By:` trailers with the session's in the last paragraph. If `git merge --squash` reports a conflict in `CLA.md` or `CLA-SIGNATURES.md`, stop and ask the user; the branch is brought up to date and checked again first.

   Only `main` is pushed; the task branch stays local (squashed branches are not merged in git's sense, so delete one only when the user asks).
4. **Close out the issue** and its child tasks. The push closes #N, and each child, through `Closes`; confirm each with `glab issue view N` (`state: closed`), and close it with `glab issue close N` if not. Remove the `workflow::` label from each, whichever it has: `glab issue update N --unlabel workflow::planned,workflow::in-progress,workflow::blocked`. For a branch fetched from merge request `!M`, which GitLab does not see as merged, add a note naming the squash commit and close it: `glab mr note <M> -m "Merged as <hash> on main."`, then `glab mr close <M>`.
5. **Reconcile**: for each `workflow::blocked` issue whose blockers are all closed now, swap to `workflow::planned` and mark the line `— cleared YYYY-MM-DD` (`soliscode:gitlab-task`).
6. **Report**: the squash commit's hash, that `main` is pushed, the issue closed, any task unblocked, and a one-line recommendation to clear the context before the next task (the shared rules, "Context").
