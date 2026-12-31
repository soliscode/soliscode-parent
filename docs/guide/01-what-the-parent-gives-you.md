# What the parent gives you

This page helps you understand what your library gets when it inherits the parent, before you set one up.

## One build for every library

The [parent](09-glossary.md#parent), `com.soliscode:soliscode-parent`, is a POM that every SolisCode library names in its `<parent>`. Every library then builds the same way, with settings kept in one place:

- **Java 25.** The parent sets `maven.compiler.release` to 25. You need JDK 25 and Maven 3.9 or later; the build refuses anything older.
- **Every plugin's version and configuration.** Compiler, Surefire, Javadoc, JaCoCo, the site and the rest. Your POM names none of them.
- **The versions of the common libraries**, such as JUnit, AssertJ and Apache Commons. Your POM names these without a `<version>`; the parent's is a [managed version](09-glossary.md#managed-version). [Everyday work](04-everyday-work.md#what-the-parent-manages) lists them, with their versions and scopes. The SolisCode libraries themselves are not managed: you give their versions.
- **Tests.** Surefire runs the classes whose names end in `Test`, and no others.
- **Reports.** `mvn site` builds Javadoc, test, Checkstyle and coverage reports, with the SolisCode Javadoc style.

When a version changes, it changes in the parent once, and every library gets it when it moves to the next release of the parent. Without this, each library would drift to its own versions, and a fix made in one would have to be copied to the others.

## The gates

A [gate](09-glossary.md#gate) is a check that fails your build when it has a [finding](09-glossary.md#finding), as a compile error does. Your library gets every gate by inheriting the parent and adding the few files [Getting started](02-getting-started.md) lists.

| Gate | What it protects you from | When it runs |
|------|---------------------------|--------------|
| [Checkstyle](03-gates/checkstyle.md) | Code that drifts from the shared style: long lines, star imports, missing `final` on parameters, method names with underscores, `System.out`; **Since 0.1.9:** methods that are too complex or too long; **Since 0.1.13:** a file without the copyright header | `validate`, main and test code |
| [Javadoc](03-gates/javadoc.md) | A public or protected member with no documentation comment, or a comment with a mistake in it | `verify`, main code |
| [ErrorProne and NullAway](03-gates/errorprone-nullaway.md) | Common bugs, such as comparing objects with `==`, and a `null` where none is allowed. NullAway checks only `com.soliscode.*` and `org.soliscode.*` packages | `compile`, main code |
| [Coverage](03-gates/coverage.md) | Tests that run too little of your code: below the share of lines you set. **Since 0.1.9:** also a method whose [missed complexity](09-glossary.md#missed-complexity) is over 3 | `verify`, main code |
| [Mutation](03-gates/mutation.md) | **From the next release:** tests that run your code but would not notice if it were wrong | `verify`, main code, last |
| [SpotBugs](03-gates/spotbugs.md) | **From the next release:** bug and security patterns in the compiled code, such as a resource left open or a command built from unchecked text | `verify`, main code |
| [Dependency analysis](03-gates/dependency-analysis.md) | **From the next release:** a library you use only because another one brings it, and a library you declare and don't use | `verify`, every module |
| [API compatibility](03-gates/api-compatibility.md) | **From the next release:** a change that breaks the code of people who use your last release, such as a public method removed | `verify`, main code |
| [The enforcer](03-gates/enforcer.md) | An old JDK or Maven, dependencies that ask for different versions of one library, the same class in two jars, a `system`-scope dependency. **Since 0.1.19:** also a version older than a dependency needs, a version range, and a banned artifact (JUnit 4, commons-logging, Log4j 1, Joda-Time, the `javax` Java EE APIs) | `validate`, every module |
| [Licences](03-gates/licences.md) | A dependency, in any scope, that is not under an open-source licence, or whose POM names no licence. **Since 0.1.19:** also a strong-copyleft licence at `compile` or `runtime` scope | `validate`, each module with main or test code |
| [Architecture](03-gates/architecture.md) | **Since 0.1.9:** packages that depend on each other in a cycle, `System.out`, `java.util.logging`, a generic exception created, field injection, Joda-Time, another package's `internal` package, and test code or test frameworks in main code | `prepare-package`, main code, after your tests |
| [Performance](03-gates/performance.md) | **Since 0.1.11:** benchmarks that allocate past their bound, run slower than their limits, or regress against the [baseline](09-glossary.md#baseline) for your machine; only in a module with an empty `.performance` file | Its own command, `mvn soliscode-performance:run`, and your release script's check |

**From the next release:** five more checks, which Maven does not run. Your library does not inherit them: you [copy them from the parent's repository](03-gates/copying-the-checks.md).

| Check | What it protects you from | When it runs |
|-------|---------------------------|--------------|
| [Known vulnerabilities](03-gates/vulnerabilities.md) | A library with a known security problem | After the whole build, before a merge and a release |
| [Secrets](03-gates/secrets.md) | A password, key or token in your git history | When you commit, when you push to `main`, and at a release |
| [Scripts](03-gates/scripts.md) | Mistakes in shell scripts and Python | Before every build your verify script makes |
| [Documents](03-gates/documents.md) | Spelling mistakes, and Markdown that shows wrongly | The same |
| [Workflows](03-gates/workflows.md) | GitHub Actions workflows that fail, or that someone could attack | The same |

The usual skip switches, such as `-Dcheckstyle.skip=true`, do nothing: the parent fixes them. A few ways around a gate are still open, and are rules instead: see [Ground rules](07-ground-rules.md). If a gate stops you for a good reason, ask for a change in the parent.

## Releases

The parent is released as `X.Y.Z` (such as 1.1.0), together with [build-tools](09-glossary.md#build-tools), the jar of files the gates read, the architecture rules and the performance gate's two jars, all at the same version. Each [release](09-glossary.md#release) is deployed to [Maven Central](09-glossary.md#maven-central), so Maven downloads it as it does any other dependency, and you install nothing.

**From the next release:** the number says what a move can do to your build ([What the version number tells you](05-new-release.md#what-the-version-number-tells-you)).

The releases before 1.1.0, `0.1.1` to `0.1.19`, are not on Central: each was installed into a local Maven repository, `~/.m2/repository/com/soliscode/`, and deployed nowhere else.

Your library names a release in its `<parent>` and builds the same way until you change it. Each release's changes, and what a library must do to move to it, are in [`RELEASES.md`](../../RELEASES.md). Don't use the [snapshot](09-glossary.md#snapshot), `1.2-SNAPSHOT` today (`1.1-SNAPSHOT` and `0.1-SNAPSHOT` before): it is whatever was last installed from a working copy of the parent, and can change under you.

## See also

- [Getting started](02-getting-started.md): put a library on the parent.
- [The gates](03-gates/README.md): each check in detail.
- [Moving to a new release](05-new-release.md)
- [constitution.md](../design/system/constitution.md): what the parent is for, and the rules it keeps.
- [dependency-management.md, "What the parent manages"](../design/reference/dependency-management.md#what-the-parent-manages): every managed version, plugins included.
