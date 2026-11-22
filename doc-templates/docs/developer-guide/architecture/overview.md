# Architecture overview

<!-- GUIDANCE: A short MAP into docs/design/, which holds the design. Don't repeat the design here: link to
     the section that has it. A decision is recorded in the design documents, named for its task
     ("the user's decision on #N"), and on the task's issue. There are no separate decision records. -->

{{PROJECT_NAME}} is designed in [`docs/design/`](../../design/). This page says where to look.

## Purpose and scope

{{ONE_PARAGRAPH_PURPOSE}}

## Where the design is

| To learn about | Read |
|---|---|
| What the library is for, its scope, its rules and what it avoids | [constitution.md](../../design/system/constitution.md) |
| The modules and packages, and how they depend on each other | [architecture.md](../../design/system/architecture.md) |
| Public API, naming, nullness, Javadoc and tests | [java-conventions.md](../../design/reference/java-conventions.md) |
| The commands, the gates, the releases and the git hooks | [build-and-test.md](../../design/reference/build-and-test.md) |
| Every dependency and its version | [dependency-management.md](../../design/reference/dependency-management.md) |
| {{TOPIC}} | [{{DESIGN_DOC}}](../../design/{{DESIGN_PATH}}) | <!-- OPTIONAL: one row for each design document of a part of the library -->
| Why something is the way it is | The design document for that part. A decision names the task that made it, and the task's issue holds the discussion |

## The main parts

<!-- GUIDANCE: The modules or top-level packages, one line each, with a link to where the design describes
     them. No semicolons in a Mermaid diagram. -->

```mermaid
flowchart LR
    A[{{PART}}] --> B[{{PART}}]
    B --> C[{{PART}}]
```

| Part | What it does | Design |
|---|---|---|
| `{{MODULE_OR_PACKAGE}}` | {{RESPONSIBILITY}} | [architecture.md](../../design/system/architecture.md) |

## Rules every change keeps

The SolisCode architecture rules are a gate, checked in every build: no package cycles, no use of another package tree's `internal` package, and the rest, listed on the [parent's architecture page](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/architecture.md#what-it-checks). The library's own rules are in [constitution.md](../../design/system/constitution.md).

## See also

- [Code layout](code-layout.md)
- [Contribution workflow](../contributing/workflow.md)
