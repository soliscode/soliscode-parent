# The gates

This chapter helps you understand the checks your library's build runs, and fix one that fails.

## What a gate is

A [gate](../09-glossary.md#gate) is a check that the [parent](../09-glossary.md#parent) adds to your build. A [finding](../09-glossary.md#finding) from a gate fails the build, as a compile error does.

Your library gets every gate by inheriting the parent. You add no configuration for them, beyond the few files listed in [Getting started](../02-getting-started.md). **Since 0.1.9:** your main code must be in `com.soliscode` or `org.soliscode`, where the [architecture gate](architecture.md) looks.

**Since 1.2.0:** five more checks are not in Maven, and your library [copies them](#the-checks-you-copy).

## When each one runs

Maven runs the gates at three points of the build. **Since 0.1.9:** a fourth, `prepare-package`. It stops at the first gate that fails, so a build can fail on a later gate once you fix an earlier one.

| Phase | Gates, in the order they run | In which modules |
|-------|------------------------------|------------------|
| `validate`, before anything compiles | [The enforcer](enforcer.md), then the check that `jacoco.minimum.coverage` is set. **Since 1.2.0:** `mutation.minimum.score` and `soliscode.api.baseline` too | Every module; the settings only in a module with `src/main/java` |
| | **Since 0.1.4:** the [gate guard](../09-glossary.md#gate-guard), before each gate. **Since 0.1.6:** first, before the enforcer too | Every module, and each gate's modules |
| | [Checkstyle](checkstyle.md) | A module with `src/main/java` or `src/test/java` |
| | [Licences](licences.md) | A module with `src/main/java` or `src/test/java` |
| `compile` | [ErrorProne and NullAway](errorprone-nullaway.md) | A module with an empty `.errorprone` file in its root; main sources only |
| `prepare-package`, after your tests | **Since 0.1.9:** [Architecture](architecture.md) | A module with `src/main/java`; main classes only |
| `verify`, after the tests and the jar | [Javadoc](javadoc.md) | A module with main sources |
| | **Since 1.2.0:** [Dependency analysis](dependency-analysis.md) | Every module |
| | [Coverage](coverage.md) | A module with `src/main/java` |
| | **Since 1.2.0:** [SpotBugs](spotbugs.md) | A module with `src/main/java`; main classes only |
| | **Since 1.2.0:** [API compatibility](api-compatibility.md) | A module with `src/main/java`; main classes only |
| | **Since 1.2.0:** [Mutation](mutation.md), last | A module with `src/main/java` |
| None: its own command, `mvn soliscode-performance:run` | **Since 0.1.11:** [Performance](performance.md), and its release check in your release script | A module with an empty `.performance` file |

So `mvn -B validate` is a quick way to run the enforcer, Checkstyle and the licence gate alone. In a library with several modules, where one module depends on another, `validate` alone can fail to resolve the sibling's jar; use `mvn -B compile` there ([Troubleshooting](../06-troubleshooting.md#mvn-validate-cannot-resolve-a-sibling-module) says why).

**Since 0.1.19:** two lighter builds. `-P soliscode-iterate`, while you code, runs the enforcer's Java and Maven checks, Checkstyle, ErrorProne and NullAway and their [gate guard](../09-glossary.md#gate-guard), and leaves the rest to the merge build; `-P soliscode-merge`, before a merge, runs every gate, and leaves the integration tests tagged `release` to a release. **Since 1.2.0:** it runs the mutation gate on the lines your branch changed alone. Neither can install or deploy ([Lighter builds](../04-everyday-work.md#lighter-builds)).

A full build, `mvn -B verify`, runs every gate but (**since 0.1.11**) the performance gate, which has its own command, and the checks you copy. Here is how each gate looks when it passes, from a library that passes them all (the `passing` [child project](../09-glossary.md#child-project)). This sample was built on `main` just before the 0.1.4 release, and shows what 0.1.4 prints: the `soliscode-…` executions and the `soliscode-guard…` lines (the gate guard) are both new in 0.1.4.

```text
[INFO] --- enforcer:3.7.0:enforce (soliscode-enforcer) @ passing ---
[INFO] Rule 0: org.apache.maven.enforcer.rules.version.RequireJavaVersion passed
[INFO] Rule 1: org.apache.maven.enforcer.rules.version.RequireMavenVersion passed
[INFO] Rule 2: org.apache.maven.enforcer.rules.dependency.DependencyConvergence passed
[INFO] Rule 3: org.apache.maven.enforcer.rules.dependency.BannedDependencies passed
[INFO] Rule 4: org.codehaus.mojo.extraenforcer.dependencies.BanDuplicateClasses passed
[INFO] 
[INFO] --- enforcer:3.7.0:enforce (soliscode-guard) @ passing ---
[INFO] Rule 0: org.apache.maven.enforcer.rules.property.RequireProperty passed
…
[INFO] --- enforcer:3.7.0:enforce (soliscode-guard-checkstyle) @ passing ---
[INFO] Rule 0: org.apache.maven.enforcer.rules.property.RequireProperty passed
…
[INFO] --- enforcer:3.7.0:enforce (soliscode-coverage-minimum) @ passing ---
[INFO] Rule 0: org.apache.maven.enforcer.rules.property.RequireProperty passed
…
[INFO] --- checkstyle:3.6.0:check (soliscode-checkstyle) @ passing ---
[INFO] Starting audit...
Audit done.
[INFO] You have 0 Checkstyle violations.
[INFO] 
[INFO] --- license:2.6.0:add-third-party (soliscode-license) @ passing ---
…
[INFO] --- compiler:3.16.0:compile (default-compile) @ passing ---
…
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
…
[INFO] --- javadoc:3.12.0:javadoc-no-fork (soliscode-javadoc) @ passing ---
…
[INFO] --- jacoco:0.8.16:check (soliscode-coverage-check) @ passing ---
…
[INFO] All coverage checks have been met.
```

**Since 0.1.6:** the gate guard's `soliscode-guard` runs before `soliscode-enforcer`, and `soliscode-guard-coverage` before `soliscode-coverage-minimum`. The sample above, from just before 0.1.4, still shows the enforcer first.

## The gates

| Gate | What it checks | A finding prints as |
|------|----------------|---------------------|
| [Checkstyle](checkstyle.md) | Code style and naming, in main and test code; **Since 0.1.9:** how complex and long a method may be; **Since 0.1.13:** a copyright header in every file | `[ERROR] <file>:<line>:<col>: <message> [<Rule>]` (the header rule gives no column) |
| [Javadoc](javadoc.md) | A documentation comment on every public and protected member, and that each comment is well formed | `<file>:<line>: warning:` or `error:` |
| [ErrorProne and NullAway](errorprone-nullaway.md) | Common bug patterns, and `null` where it is not allowed | `<file>:[<line>,<col>] [<Check>] <message>` |
| [Coverage](coverage.md) | That the tests run enough of the main code's lines; **Since 0.1.9:** and that no method's [missed complexity](../09-glossary.md#missed-complexity) is over 3 | `Rule violated for bundle <module>: lines covered ratio is …`, or `Rule violated for method <class>.<method>(…): complexity missed count is …` |
| [Mutation](mutation.md) | **Since 1.2.0:** that a test fails when the main code is changed; in a merge build, the lines your branch changed | `Score  <n>%  [FAIL] Below the threshold of <m>: …` |
| [SpotBugs](spotbugs.md) | **Since 1.2.0:** bug and security patterns in the compiled main code | `[ERROR] <High or Medium>: <message> [<class>] At <file>:[line <n>] <PATTERN>` |
| [Dependency analysis](dependency-analysis.md) | **Since 1.2.0:** that each module declares the libraries it uses, and no others | `Used undeclared dependencies found:` or `Unused declared dependencies found:`, then one line for each |
| [API compatibility](api-compatibility.md) | **Since 1.2.0:** that no change breaks the users of the module's last release, unless the major version changed | `There is at least one incompatibility: <class or member>:<what changed>` |
| [The enforcer](enforcer.md) | Java 25, Maven 3.9, dependency versions that agree, no class twice, no `system`-scope dependency, and the coverage setting. **Since 0.1.19:** no version older than a dependency needs, no version range and no banned artifact | `Rule <n>: <rule> failed with message:` |
| [Licences](licences.md) | Every dependency under an open-source licence, named in its POM. **Since 0.1.19:** no strong copyleft at `compile` or `runtime` scope | `License: '<name>' used by <n> dependencies:`, then `There are some forbidden licenses used` |
| [Architecture](architecture.md) | **Since 0.1.9:** how the main code is put together: no package cycles, no standard streams or `java.util.logging`, no generic exceptions created, no field injection, no Joda-Time, no use of another package's `internal` package, no test code in main | `SolisCodeArchitectureTest.<rule>:<line> Architecture Violation [Priority: MEDIUM] - Rule '…' was violated (<n> times):`, or `… » IllegalState The architecture gate cannot check this module` |
| [Performance](performance.md) | **Since 0.1.11:** the module's benchmarks, against their allocation bounds, factors, thresholds and the [baseline](../09-glossary.md#baseline) for your machine; run on its own command, and enforced at a release | `soliscode-performance: <module>: failed (<check>): …`, then `soliscode-performance: <module>: FAILED (<checks>)` |

## The checks you copy

**Since 1.2.0:** five checks that Maven does not run. One script, `scripts/checks.sh`, runs them all.

| Check | What it checks | A finding prints as |
|-------|----------------|---------------------|
| [Known vulnerabilities](vulnerabilities.md) | Every library your build uses, against a public list of known vulnerabilities; High and Critical fail | `checks.sh: vulnerabilities: FAILS: <library> <version>: <id> (score <n>) <link>` |
| [Secrets](secrets.md) | That no password, key or token gets into git | `RuleID:`, `File:` and `Line:`, then `checks.sh: secrets: gitleaks found a secret, …` |
| [Scripts](scripts.md) | Your shell scripts and Python files | `checks.sh: shellcheck: FAILED` (or `ruff_check`, `ruff_format`, `mypy`), then the findings |
| [Documents](documents.md) | Spelling and layout of your Markdown files | `checks.sh: cspell: FAILED` or `checks.sh: markdownlint: FAILED`, then the findings |
| [Workflows](workflows.md) | Your GitHub Actions workflows | `checks.sh: actionlint: FAILED` or `checks.sh: zizmor: FAILED`, then the findings |

A library cannot inherit a script through its POM, so you copy it, and nothing tells you if you leave it out. [Copying the checks](copying-the-checks.md) has the steps.

The script has no option that skips a check. A check that cannot run fails.

## Why you cannot turn a gate off

The parent fixes, in its own configuration, the switches that would skip a gate or make it only warn. Setting `-Dcheckstyle.skip=true`, or a property of the same name in your POM, has no effect. Each gate's page says briefly what stays open and why you still must not use it. [Ground rules](../07-ground-rules.md) has the list of what never to do, and how to ask for a change.

**Since 0.1.4:** the parent also runs a [gate guard](../09-glossary.md#gate-guard) at `validate`, before each gate (in 0.1.4 and 0.1.5, after the enforcer), which fails the build when your library changes a gate through its own plugin version, plugin dependencies or plugin settings, or a setting that narrows a gate ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)). A library moved from another build often brings such settings without meaning to change a gate.

**Since 0.1.6:** the guard also refuses a setting the parent fixes when your POM gives it twice in a gate's execution ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)).

**From the next release:** the guard also refuses a setting the parent fixes that your POM moves inside another element of a gate's execution, where the plugin does not read it. It also refuses a second version of ErrorProne or NullAway beside the parent's, and compiler arguments that would replace the parent's settings, or that the guard can't read ([ErrorProne and NullAway](errorprone-nullaway.md#what-you-cannot-switch-off)).

The gates keep every SolisCode library to one standard. A switch that one library could turn off would make that standard optional.

## See also

- [Troubleshooting](../06-troubleshooting.md): find a failure by its message.
- [Ground rules and asking for changes](../07-ground-rules.md)
- [build-and-test.md, "The gates a child gets"](../../design/reference/build-and-test.md#the-gates-a-child-gets): every switch the parent fixes, and what stays open.
- [architecture.md, "The child projects"](../../design/system/architecture.md#4-the-child-projects): the child project that shows each gate fail.
