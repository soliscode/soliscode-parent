# Building

Run every command from the repository's root. Run one Maven build at a time: builds share `target/` and `~/.m2`.

## Quick build

```sh
mvn -B verify
```

That is the whole build, with every gate. The jar is in `target/`<!-- GUIDANCE: in a library with several modules, say "in each module's target/" -->. The [parent's guide](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/04-everyday-work.md#the-whole-build) shows what its output means.

## Commands

| Command | What it does |
|---|---|
| `scripts/verify.sh` | The full build from clean, recorded. A release needs a green record for the tree it releases. Run it before you say a change is done |
| `mvn -B verify` | The same build, not recorded: the full suite, every gate, the pre-release category |
| `mvn -B -P soliscode-merge verify` | The pre-merge category: every gate, and the integration tests not tagged `release` |
| `mvn -B -P soliscode-iterate verify` | The iteration category, after each change: Checkstyle, ErrorProne and NullAway, the unit tests. It installs nothing |
| `mvn -B clean` | Removes `target/` |
| `mvn -B validate` | The gates that run before compiling: the enforcer, Checkstyle and the licence check. In a library with several modules, use `mvn -B compile` |
| `mvn -B site` | The site, with the Javadoc in `target/site/en/apidocs/` and the reports |
| `mvn -B install` | Installs `0.1-SNAPSHOT` into `~/.m2`, for another library to try before a release |
| `mvn -B test-compile exec:exec@soliscode-benchmark` | Runs the JMH benchmarks, apart from the build ([Running tests](running-tests.md#benchmarks)) |
| `mvn -B soliscode-performance:run` | The performance gate, in each module with a `.performance` file ([Running tests](running-tests.md#the-performance-gate)) | <!-- OPTIONAL: delete this row if no module has .performance -->

The [parent's guide](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/04-everyday-work.md#the-commands) lists the commands every SolisCode library shares, with their output.

## What the build needs

The SolisCode parent at {{PARENT_VERSION}}, which Maven downloads from Maven Central (since 1.1.0), and each SolisCode library {{PROJECT_NAME}} depends on, installed in `~/.m2` ([Development environment](dev-environment.md#local-setup)). The POM's version is `${revision}`, `0.1-SNAPSHOT` unless a release sets it with `-Drevision`.

The parent sets every plugin and the version of each library it manages. Don't add a version of your own for either: the build refuses a change to a gate's plugin, and a managed library is named without a `<version>`.

## Build pipeline

<!-- GUIDANCE: The phases where the gates run, as the parent has them. Add a step if the library generates
     code. No semicolons in the diagram. -->

```mermaid
flowchart LR
    V[validate: enforcer, Checkstyle, licences] --> C[compile: ErrorProne and NullAway]
    C --> T[test]
    T --> A[prepare-package: architecture rules]
    A --> P[package: the jar]
    P --> R[verify: Javadoc, coverage]
```

## See also

- [Running tests](running-tests.md)
- [The gates](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/README.md), in the parent's guide
