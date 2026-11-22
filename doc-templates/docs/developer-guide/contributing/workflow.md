# Contribution workflow

Every change is a **task**: a GitLab issue, worked on a branch of its own, and landed on `main` as one squash commit.

```mermaid
flowchart TD
    A[Find or open an issue] --> B[Branch T-NNNN-slug]
    B --> C[Write or update the design in docs/design]
    C --> D[Review the design]
    D --> E[Code, tests and docs]
    E --> F[scripts/verify.sh]
    F --> G[Review the branch]
    G -- Changes asked for --> E
    G -- Approved --> H[Squash commit on main]
```

## 1. Start with an issue

Every change starts as an issue in [{{GITLAB_PROJECT}}](https://gitlab.com/{{GITLAB_PROJECT}}/-/issues). Issue #N is task `T-NNNN`, padded to four digits. Its state is a label:

| Label | Means |
|---|---|
| `workflow::planned` | Filed, not started |
| `workflow::in-progress` | Being worked on |
| `workflow::blocked` | Waiting for another task, named in the issue |

A closed issue is done. The issue holds what the task must do, as a list of acceptance boxes, and the discussion of its decisions. Before you write code for an issue you did not file, say on it that you will, and agree the approach there.

## 2. Branch

```sh
git switch main
git pull
git switch -c T-NNNN-<slug>    # such as T-0042-retry-timeout
```

Branch from `main`, before the first edit. A branch is never reused.

## 3. Design it

A task's design is written under [`docs/design/`](../../design/) before its code: a new section, or a change to the document for the part it touches. A decision is recorded there, named for the task (`the user's decision on #N`). The design is reviewed before any code is written: first by a review agent in Claude Code (`soliscode:design-reviewer`), until it approves, then once by Codex.

## 4. Make your change

A complete change includes:

- [ ] Code that follows the [coding standards](coding-standards.md)
- [ ] Tests, as the [testing standards](testing-standards.md) say
- [ ] Javadoc for every public API change ([documentation standards](documentation.md))
- [ ] The user guide updated for a change a user sees, and the developer guide for a change to how the library is built
- [ ] The design documents updated to match
- [ ] An entry under `## Unreleased` in [RELEASES.md](../../../RELEASES.md) for a change a user sees

## 5. Check it

```sh
scripts/verify.sh
```

The full build, from clean, with every gate. It must end green before the branch is reviewed.

## 6. Review

The branch is reviewed against `main`: first by `soliscode:code-reviewer` in Claude Code, until it approves, then once by Codex, and again only after a change in behaviour. Each round's findings and answers go on the issue. Tick each acceptance box as it is done.

## 7. Merge

The maintainer merges with the `soliscode:commit-and-merge` skill: one squash commit on `main` ([Commit conventions](commit-conventions.md)), pushed, which closes the issue. Your change ships in the next release ([Release process](../maintainers/release-process.md)).

## From outside the project

Fork the project, work on a branch of your fork as above, and open a [merge request](https://gitlab.com/{{GITLAB_PROJECT}}/-/merge_requests). Fill in its template (from `.gitlab/merge_request_templates/`), name the issue, and sign the [CLA](commit-conventions.md#the-cla). The maintainer fetches it as a task branch, reviews it and merges it as above, then closes the merge request with a note naming the squash commit.

## See also

- [Commit conventions](commit-conventions.md)
- [Issue triage](../maintainers/triage.md)
