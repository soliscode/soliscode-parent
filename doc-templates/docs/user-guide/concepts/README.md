# Concepts

<!-- GUIDANCE: An index of EXPLANATION pages. They build understanding: the "why" and how the parts fit.
     For a new page, copy _template.md. -->

These pages explain how {{PROJECT_NAME}} works and why it is designed the way it is. Read them to build a mental model. You don't need them to follow the tutorial.

## Overview

<!-- GUIDANCE: The model a user needs, not the internal design (that is in docs/design/ and the developer guide).
     No semicolons in a Mermaid diagram: Mermaid reads one as the end of a statement. -->

```mermaid
flowchart LR
    U([Your code]) --> A[{{COMPONENT}}]
    A --> B[{{COMPONENT}}]
    B --> C[({{RESULT_OR_OUTPUT}})]
```

{{ONE_PARAGRAPH_MENTAL_MODEL}}

## Topics

- [{{CONCEPT}}]({{CONCEPT_FILE}}.md): {{ONE_LINE_SUMMARY}}
- [{{CONCEPT}}]({{CONCEPT_FILE}}.md): {{ONE_LINE_SUMMARY}}
- [{{CONCEPT}}]({{CONCEPT_FILE}}.md): {{ONE_LINE_SUMMARY}}

## See also

- [How-to guides](../how-to/README.md)
- [Glossary](../glossary.md)
