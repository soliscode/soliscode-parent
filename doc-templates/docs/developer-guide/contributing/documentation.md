# Documentation standards

Documentation is part of the change, not a follow-up. A change that a user sees is not complete without the user guide page for it, and a change to how the library is built is not complete without the developer guide page for it. No gate checks this; the review does.

## Where documentation lives

| Kind | Where | Written | For |
|---|---|---|---|
| README | `README.md` | By hand | Someone deciding whether to use the library |
| User guide | `docs/user-guide/` | By hand, in Markdown | Users |
| **API reference** | `target/site/en/apidocs/`, published at [{{PAGES_URL}}/latest/]({{PAGES_URL}}/latest/) | **Generated from the Javadoc comments** | Users |
| Developer guide | `docs/developer-guide/` | By hand, in Markdown | Contributors and maintainers |
| Design | `docs/design/` | By hand, in Markdown, with each task | Contributors and reviewers |
| Releases | `RELEASES.md` | Under `## Unreleased` by each task; each release's entry by `release.sh` | Everyone |

## The API reference

The API reference is the Javadoc, built from the comments in the source. **Never edit the generated output.**

### What the Javadoc gate checks

The [Javadoc gate](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/javadoc.md) runs the `javadoc` tool on the main code with every `doclint` check on, and fails the build on any warning. So every public and protected class, constructor, method and field has a comment, with an `@param` for each parameter, an `@return` and an `@throws` where they apply, valid HTML and links that resolve. Test code is not checked.

### What a good comment has

The gate checks the form. The content is up to you:

- A first sentence that says what the element does, ending with a full stop. It is the summary in the Javadoc's tables.
- More description where the behaviour is not obvious: what it does with `null`, the edge cases, what it costs.
- What each parameter means, and its limits.
- Each exception it throws, and when.
- An example, for an API that is not obvious.
- `@deprecated` with what to use instead, beside `@Deprecated(since = "<version>", forRemoval = <true or false>)`.
- `@apiNote`, `@implSpec`, `@implNote` and `@complexity` where they help. The gate knows these four tags besides the standard ones.

A package's `package-info.java` has a comment of its own. <!-- GUIDANCE: say whether every package has one, as the library's java-conventions.md does. -->

### Comment style

Write Markdown `///` comments, as the SolisCode libraries do. Classic `/** … */` comments pass the gate too.

```java
/// Returns the greeting for a name.
///
/// @param name the name to greet
/// @return the greeting
/// @throws IllegalArgumentException if `name` is blank
public String greet(final String name) {
    if (name.isBlank()) {
        throw new IllegalArgumentException("name is blank");
    }
    return "Hello, " + name;
}
```

### Checking it

```sh
mvn -B verify   # the Javadoc gate, with the rest of the build
mvn -B site     # the Javadoc as it is published, in target/site/en/apidocs/
```

## The user guide

The user guide follows [Diátaxis](https://diataxis.fr/). Before you write, decide which kind of page you need:

| If the reader wants to… | Write a… | In | Template |
|---|---|---|---|
| Learn by doing | Tutorial | `getting-started/` | follow `first-steps.md` |
| Do a task | How-to guide | `how-to/` | `how-to/_template.md` |
| Look up facts | Reference | `reference/` | match the page that is there |
| Understand why | Explanation | `concepts/` | `concepts/_template.md` |

Don't mix the kinds. If a how-to starts explaining background, move that to a concept page and link to it.

## Markdown conventions

- One H1 for each file, matching the page's title.
- Relative links between pages. Link to the Javadoc for the detail of a class or method, through `{{PAGES_URL}}/latest/`.
- Link to the SolisCode parent's guide at the parent's tag, `https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/...`, rather than describing a gate again. When `<parent>` moves to a new release, move these links with it.
- A language on every fenced code block. Commands use `sh`, output uses `text`.
- Diagrams in Mermaid, in fenced `mermaid` blocks, kept small. No semicolons in a diagram: Mermaid reads one as the end of a statement.
- Images in `docs/assets/`, with alt text that describes them.
- End every page with a **See also** section.

## Writing style

- Second person ("you"), active voice, present tense.
- Short, plain sentences. Define a term the first time you use it, and add it to the [glossary](../../user-guide/glossary.md).
- Every code sample must work. Compile and run it before the merge.
- Write for readers whose first language is not English: avoid idioms, and the project's own shorthand.

## These pages' templates

These pages were written from the SolisCode documentation templates, `doc-templates/` in [soliscode-parent](https://gitlab.com/soliscode/soliscode-parent), at the revision in `docs/.doc-templates-version`. In Claude Code, the `soliscode:docs` skill applies a newer release's templates when `<parent>` moves.

## See also

- [API reference](../../user-guide/reference/api.md)
- [Contribution workflow](workflow.md)
