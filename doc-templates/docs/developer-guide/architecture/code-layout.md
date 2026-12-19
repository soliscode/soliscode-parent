# Code layout

<!-- GUIDANCE: A map of the repository. Say WHY things are where they are, not only what is there.
     Keep to the top level and the important second level. For a library with several modules, show
     each module's directory, with its own src/. Delete the lines the library does not have. -->

```text
{{ARTIFACT_ID}}/
├── src/main/java/              # The library: com.soliscode.{{BASE_PACKAGE}}
├── src/test/java/              # Its tests, and any JMH benchmarks (*Benchmark)
├── src/performance/baselines/  # Performance baselines, where a module has .performance
├── docs/
│   ├── user-guide/             # For people who use the library
│   ├── developer-guide/        # For people who change it
│   └── design/                 # The design, and the decisions in it
├── scripts/                    # verify.sh, release/release.sh, publish-javadoc.sh, the git hooks
├── .mvn/jvm.config             # The JVM options ErrorProne needs
├── .errorprone                 # An empty file that turns ErrorProne on (one in each module with main code)
├── .github/                    # pull_request_template.md, and workflows/pages.yml where the Javadoc is published
├── pom.xml                     # The build, on the SolisCode parent
├── RELEASES.md                 # The version scheme, and what changed in each release
├── LICENSE.txt, NOTICE         # The licence and the copyright notice
└── CLA.md                      # The contributor licence agreement
```

## Where to put new code

| If you add… | Put it in | Notes |
|---|---|---|
| A public class | `src/main/java/com/soliscode/{{BASE_PACKAGE}}/…` | Needs Javadoc; see [Documentation standards](../contributing/documentation.md) |
| An internal helper | a package named `internal`, such as `com.soliscode.{{BASE_PACKAGE}}.internal` | Not public API. Only its own package tree may use it |
| A test | `src/test/java`, in the same package as the class it tests | Named `*Test` |
| A benchmark | `src/test/java`, beside the tests | Named `*Benchmark`, never `*Test` |

## Generated files

Don't edit these by hand, and don't commit them:

| Path | Made by | Made again with |
|---|---|---|
| `target/` | Maven | `mvn -B verify` |
| `target/site/en/apidocs/` | The Javadoc tool | `mvn -B site` |
| `.flattened-pom.xml` | The flatten plugin, for the installed POM | `mvn -B install` |
| `{{GENERATED_PATH}}` | {{GENERATOR}} | `{{COMMAND}}` | <!-- OPTIONAL -->

Hand-written code never goes in a package named `generated`, `artiogen` or `jmh_generated`: the Javadoc, coverage and architecture gates leave those packages out as generated.

## Dependency rules

```mermaid
flowchart TD
    api[{{PUBLIC_LAYER}}] --> core[{{CORE_LAYER}}]
    core --> internal[{{INTERNAL_LAYER}}]
```

Dependencies point **down only**. The architecture gate fails a package cycle and a use of an `internal` package from outside its tree. {{OTHER_DEPENDENCY_RULES}} <!-- OPTIONAL: rules of the library's own, and what checks them -->

## See also

- [Architecture overview](overview.md)
- [Coding standards](../contributing/coding-standards.md)
