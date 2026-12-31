# SolisCode Parent: user guide

This guide helps you build a SolisCode library on the shared parent POM: set it up, understand what each check does, and fix a build that fails.

It describes release **1.1.0** of `com.soliscode:soliscode-parent`. A change made since, not yet in a release, is marked **From the next release:** where the guide describes it. A change that came with a release is marked with that release, such as **Since 0.1.19:** or **Since 1.1.0:**, for a library still on an older one.

**Since 1.1.0:** releases are on Maven Central: a library gets the parent from there, with nothing to install ([Moving from 0.1.19 to 1.1.0](05-new-release.md#moving-from-0119-to-110)).

## Who it is for

- **You build or maintain a SolisCode library** (soliscode-test, soliscode-common, soliscode-quant, or a new one). Start with chapters 1 and 2, then keep chapters 3 and 6 at hand for when a build fails. If you work on it with Claude Code, chapter 10 sets up the shared plugin.
- **You maintain the parent itself.** Chapter 8 is for you; it points into the design documents, which hold the full detail.

You need to know Java and Maven. You don't need to know how the parent is built.

## Contents

1. [What the parent gives you](01-what-the-parent-gives-you.md): one build for every library, its checks, and its releases.
2. [Getting started](02-getting-started.md): put a library on the parent, and run its first build.
3. [The gates](03-gates/README.md): what each check looks for, what a failure looks like, and how to fix it.
   - [Checkstyle](03-gates/checkstyle.md): code style and naming; **Since 0.1.9:** method complexity and length; **Since 0.1.13:** a copyright header in every file.
   - [Javadoc](03-gates/javadoc.md): documentation comments.
   - [ErrorProne and NullAway](03-gates/errorprone-nullaway.md): bug patterns and nulls.
   - [Coverage](03-gates/coverage.md): how much of the code the tests run; **Since 0.1.9:** each method's missed complexity too.
   - [Mutation](03-gates/mutation.md): **From the next release:** whether the tests notice when the code is wrong.
   - [SpotBugs](03-gates/spotbugs.md): **From the next release:** bug and security patterns in the compiled code.
   - [Dependency analysis](03-gates/dependency-analysis.md): **From the next release:** dependencies you declare and don't use, or use and don't declare.
   - [API compatibility](03-gates/api-compatibility.md): **From the next release:** changes that would break the users of your last release.
   - [The enforcer](03-gates/enforcer.md): Java and Maven versions, and the shape of the dependencies.
   - [Licences](03-gates/licences.md): every dependency under an open-source licence. **Since 0.1.19:** no strong copyleft at `compile` or `runtime` scope.
   - [Architecture](03-gates/architecture.md): **Since 0.1.9:** rules on how the main code is put together, such as no package cycles.
   - [Performance](03-gates/performance.md): **Since 0.1.11:** your benchmarks against their limits and a baseline for your machine, on a command of their own and at a release.
   - **From the next release:** the checks you [copy into your library](03-gates/copying-the-checks.md): [known vulnerabilities](03-gates/vulnerabilities.md) in your dependencies, [secrets](03-gates/secrets.md) in git, and mistakes in your [scripts](03-gates/scripts.md), [documents](03-gates/documents.md) and [workflows](03-gates/workflows.md).
4. [Everyday work](04-everyday-work.md): the commands you use, dependencies, tests, benchmarks (since 0.1.10) and the site; **Since 0.1.14:** your documentation and its published Javadoc; **Since 1.1.0:** deploying your library to Maven Central.
5. [Moving to a new release](05-new-release.md): change the parent's version and read what changed; **Since 1.1.0:** the move from 0.1.19 to 1.1.0.
6. [Troubleshooting](06-troubleshooting.md): a build failed; find the message, the cause and the fix.
7. [Ground rules and asking for changes](07-ground-rules.md): what never to do, and how to ask for an exception or a new rule.
8. [For maintainers of the parent](08-maintainers.md): building, testing and releasing the parent, and deploying it to Maven Central.
9. [Glossary](09-glossary.md): the words this guide uses.
10. [Claude Code: the shared plugin](10-claude-code.md): turn on the SolisCode plugin for Claude Code, and pin it to your release.

## Where the detail is

The design documents under [`docs/design/`](../design/) are the full reference: every setting the parent fixes, how it is built, and why. This guide links to them where you might want more.
