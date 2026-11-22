# Coding standards

<!-- GUIDANCE: The gates check most of the rules, and the parent's guide describes each gate: link to it,
     don't restate it. Write here only what no gate checks: judgment calls, naming, API design, errors.
     The library's own conventions are in docs/design/reference/java-conventions.md; link to its sections
     rather than copying them. -->

## The gates

Every build runs the SolisCode parent's gates. A gate fails the build like a compile error: there is no warning to ignore, and no switch to turn one off. Each is described, with what a failure looks like and how to fix it, in the parent's guide:

| Gate | What it checks | When |
|---|---|---|
| [Checkstyle](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/checkstyle.md) | Layout, naming, the copyright header, method complexity and length, in main and test code | `validate` |
| [The enforcer](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/enforcer.md) | Java 25, Maven 3.9, dependency convergence, no duplicate classes, no `system` scope, the coverage minimum set | `validate` |
| [Licences](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/licences.md) | Every dependency under an OSI-approved licence | `validate` |
| [ErrorProne and NullAway](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/errorprone-nullaway.md) | Common bugs, and null safety, in main code | `compile` |
| [Architecture](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/architecture.md) | Package cycles, `internal` packages, standard streams, logging and the other rules, in main code | `prepare-package` |
| [Javadoc](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/javadoc.md) | A well-formed comment on every public and protected member | `verify` |
| [Coverage](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/coverage.md) | Line coverage, and each method's missed complexity | `verify` |
| [Performance](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/performance.md) | Benchmarks against their limits and baseline, in a module with `.performance` | on its own command, before a release | <!-- OPTIONAL: delete if no module has .performance -->

[The gates](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/README.md) says when each runs. [Ground rules](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/07-ground-rules.md) says what you must not do to a gate (skip it, narrow it, configure its plugin), and how to ask for a change to one. A failed build is explained in the parent's [Troubleshooting](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/06-troubleshooting.md).

The git hooks run the early gates when you commit; `scripts/verify.sh` runs them all.

## The copyright header

Every Java file starts with it, and Checkstyle fails a file without it:

```java
/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */
```

<!-- GUIDANCE: If the library has another copyright holder, give its own header here. -->

The year is when the project began, not when the file was written, and it never changes. Scripts carry the same two lines as `#` comments, after the shebang line.

## The library's own conventions

[java-conventions.md](../../design/reference/java-conventions.md) holds them. In short:

### Naming

- {{NAMING_RULE}}

### Nullness

- {{NULLNESS_RULE}} <!-- GUIDANCE: for example "Every package is @NullMarked in its package-info.java." -->

### Errors and validation

- {{ERROR_HANDLING_RULE}}

### Dependencies

- A new third-party library is named without a version, and only once the parent manages it. Ask for one in an [issue of the parent](https://gitlab.com/soliscode/soliscode-parent/-/issues), as [Ground rules](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/07-ground-rules.md#a-new-managed-library-or-a-new-version) says.
- {{DEPENDENCY_RULE}} <!-- OPTIONAL -->

## Public API design

- Every public class and member outside a package named `internal` is public API.
- Before 1.0.0 any release may change the public API. Record each change a user sees under `## Unreleased` in [RELEASES.md](../../../RELEASES.md), in the task that makes it.
- Deprecate before removing where you can: `@Deprecated(since = "<version>", forRemoval = <true or false>)`, with the Javadoc's `@deprecated` naming what to use instead.
- {{API_DESIGN_PRINCIPLE}}

## Review checklist

A review checks:

- [ ] Correctness and edge cases
- [ ] Tests cover the change
- [ ] Public API changes are intended, documented in the Javadoc, and listed under `## Unreleased` in `RELEASES.md`
- [ ] No needless complexity or dependency
- [ ] The user guide and the developer guide match the change
- [ ] The design documents under `docs/design/` match the change

## See also

- [Testing standards](testing-standards.md)
- [Documentation standards](documentation.md)
