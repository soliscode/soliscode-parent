# Issue triage

<!-- OPTIONAL: delete the Goals section if the project sets no response times. -->
## Goals

- A first answer to a new issue within **{{ISSUE_RESPONSE_TIME}}**
- A first review of a pull request within **{{PR_RESPONSE_TIME}}**

## Issue lifecycle

```mermaid
stateDiagram-v2
    [*] --> Planned
    Planned --> InProgress: work starts on a branch
    InProgress --> Blocked: waits for another task
    Blocked --> InProgress: the other task is done
    Planned --> Closed: duplicate or will not do
    InProgress --> Closed: the squash commit reaches main
    Closed --> [*]
```

## Labels

Each open issue has one `workflow::` label, which says its state:

| Label | Meaning |
|---|---|
| `workflow::planned` | Filed, and not started |
| `workflow::in-progress` | Being worked on, on its branch |
| `workflow::blocked` | Waiting for another task, which the issue names (`**Blocked by:** #M`) |

A closed issue is done. The project's other labels are listed in its project file, `.claude/soliscode-project.md`, under "Labels":

<!-- GUIDANCE: copy the label list from .claude/soliscode-project.md, with what each means. -->

| Label | Meaning |
|---|---|
| `{{LABEL}}` | {{LABEL_MEANING}} |

The group's other labels belong to other projects. Don't put one on an issue here unless the project file lists it, and never rename or delete a group label: that changes it for every project in the group.

## Triage steps

1. Reproduce the problem, or check that it is a clear request.
2. Look for a duplicate. Close the new issue with a link to the old one if there is one.
3. Add `workflow::planned` and the labels that fit from the project file.
4. A question: answer it in the issue, and close it when it is answered.
5. A security problem filed in public: ask the reporter to report it privately, delete the issue at once, and follow [Security response](security.md).

## See also

- [Contribution workflow](../contributing/workflow.md)
- [Security response](security.md)
