# Glossary

This page helps you look up the words this guide uses.

## Baseline

The results of an earlier run of the [performance gate](03-gates/performance.md), kept in a file under a module's `src/performance/baselines/`, one per [host key](#host-key), and committed. **Since 0.1.11:** the performance gate keeps baselines. A later run on the same kind of machine fails when it is worse than its baseline by more than the tolerance. A baseline is changed only on purpose, with approval. See [Performance](03-gates/performance.md#recording-a-baseline).

## Build-tools

The jar `com.soliscode:soliscode-build-tools`, released with the parent at the same version. It holds the files the gates read (the Checkstyle rules, the Javadoc stylesheet and the licence lists); the parent puts it where the gates find it, so your library never names it. See [What the parent gives you](01-what-the-parent-gives-you.md).

## Category

**Since 0.1.19:** one of the three sets of checks a build runs: the iteration category, while you code (`mvn -B -P soliscode-iterate verify`); the pre-merge category, before a merge (`-P soliscode-merge`); and the pre-release category, the full suite, before a release (a plain `mvn -B verify`). See [Lighter builds](04-everyday-work.md#lighter-builds).

## Child

A Maven project whose `<parent>` is `com.soliscode:soliscode-parent`: your library, and each of the SolisCode libraries. See [Getting started](02-getting-started.md).

## Child project

One of the small test projects under `soliscode-parent-it/src/it/` in the parent's repository. Each inherits the parent as a library would, to show that every gate runs (`passing`) and that each gate fails the build on a finding (the `*-finding` projects). See [For maintainers of the parent](08-maintainers.md).

## Finding

One problem a gate reports, such as a star import or a method with no Javadoc comment. A single finding fails the build. See [The gates](03-gates/README.md).

## Gate

A check that fails the build when it has a finding, as a compile error does. Your library gets every gate by inheriting the parent and adding the few files [Getting started](02-getting-started.md) lists. **From the next release:** five more checks it [copies](03-gates/copying-the-checks.md) instead. The usual skip switches do nothing; the few ways around a gate that remain are against the [ground rules](07-ground-rules.md). See [The gates](03-gates/README.md).

## Gate guard

Checks the parent runs at `validate`, beside the gates, that fail the build when a library changes a gate through its own plugin version, plugin dependencies or plugin settings, or a setting that narrows a gate. Since 0.1.4. See [Ground rules](07-ground-rules.md#dont-configure-a-gates-plugin-yourself).

## Host key

**Since 0.1.11:** the name the [performance gate](03-gates/performance.md) gives a kind of machine, from its CPU, cores, memory, OS, JVM and garbage collector, such as `arm64-apple-m5-pro-18c-64g-macos-27-jdk25-g1-8671f04b`. A run is compared only with the [baseline](#baseline) of its own host key. `mvn soliscode-performance:host-key` prints yours.

## Integration test

**Since 0.1.19:** a test class named `*IT`, which Failsafe runs after the unit tests. A JUnit tag says in which [category](#category) it runs. It does not count for coverage. See [Integration tests](04-everyday-work.md#integration-tests).

## Managed version

A version of a library or plugin that the parent sets, so your library names the dependency without a `<version>`. Every SolisCode library then builds with the same one. See [Everyday work](04-everyday-work.md).

## Maven Central

The public Maven repository, at `https://repo1.maven.org/maven2/`, from which Maven downloads dependencies and plugins by default. **Since 1.1.0:** each release of the parent is deployed there, with build-tools, the architecture rules and the performance gate's two jars, so a library gets them with no install. The parent's maintainer deploys each release by hand. See [Moving to a new release](05-new-release.md).

## Missed complexity

Roughly how many more tests a method needs before every branch of every decision has run, as JaCoCo counts it. A method's complexity is 1 plus one for each decision it makes (an `if`, a loop, a `case`, `?:`, `&&`, `||`); a decision whose tests always went one way, or that they never reached, misses 1, and a method no test calls misses all of it. **Since 0.1.9:** the coverage check allows each method at most 3. See [Coverage](03-gates/coverage.md#each-methods-missed-complexity).

## Mutant

**From the next release:** a copy of your code with one small change, such as `+` turned into `-`, made to see whether a test notices. The [mutation gate](03-gates/mutation.md) counts how many your tests catch.

## Owner

The person who owns the soliscode-parent project. The owner decides on the changes that reach every library (a new managed library, a gate or rule added, changed or removed, a new requirement on libraries) and on when a release is made, on the change's GitHub issue. See [Ground rules and asking for changes](07-ground-rules.md).

## Parent

The parent POM, `com.soliscode:soliscode-parent`: the shared build every SolisCode library inherits, with its versions, plugins and gates. See [What the parent gives you](01-what-the-parent-gives-you.md).

## Plugin

The Claude Code plugin `soliscode`: the skills, reviewers, hooks and shared rules the SolisCode libraries use with Claude Code, kept in the parent's repository and released with the parent at the same version. A library pins it to its parent's release. See [Claude Code: the shared plugin](10-claude-code.md).

## Release

A numbered version of the parent and build-tools, such as 1.1.0, recorded in `RELEASES.md` and tagged. Releases from 1.1.0 on are deployed to [Maven Central](#maven-central); those before it, `0.1.1` to `0.1.19`, were installed into a local Maven repository only. A release never changes once made, so a library that names one always builds the same way. See [Moving to a new release](05-new-release.md).

## Revision

The `revision` property, which holds a project's version when its POM gives `<version>${revision}</version>`. The parent's is `1.1-SNAPSHOT` in release 1.1.0 and `1.2-SNAPSHOT` on `main`, and a library inherits it unless it sets its own. See [Getting started](02-getting-started.md).

## SBOM

A software bill of materials: a file that lists the libraries a library brings with it, with their versions and licences. **From the next release:** each deploy to [Maven Central](#maven-central) has one ([Deploying to Maven Central](04-everyday-work.md#deploying-to-maven-central)).

## Setup project

A child project that the parent's build installs before the others, so that they can depend on it. The parent has seventeen setup projects:

- for the licence gate: dependencies with a licence that isn't allowed, with no licence at all, and with four spellings of allowed licences; and six for its shipped-scope check, under GPL-3.0, plain GPL-2.0, AGPL-3.0, the SSPL, the GPL with the Classpath exception, and GPL-2.0 or MIT;
- for the architecture gate: a test jar, a jar of ArchUnit configuration and another version of the rules jar;
- for the performance gate's [guard](#gate-guard): other versions of its two jars;
- for the API compatibility gate, from the next release: a small library at version 1.0.0, to compare with.

See [For maintainers of the parent](08-maintainers.md).

## Snapshot

`1.2-SNAPSHOT` today (`1.1-SNAPSHOT` and `0.1-SNAPSHOT` before), the parent's version on its `main` branch. It is never on Maven Central. It is whatever was last installed from a working copy of the parent on your machine, so it can change under you; a library names a release instead. See [Moving to a new release](05-new-release.md).

## Verify

Maven's `verify` phase, the one that runs every gate but (since 0.1.11) the performance gate and (from the next release) the [checks you copy](03-gates/README.md#the-checks-you-copy): `mvn -B verify`. In your own library, a full verify is `mvn -B verify` from clean (after `mvn -B clean`, or as `mvn -B clean verify`), with none of the flags in [Ground rules](07-ground-rules.md). In the parent's own repository, the full verify is `scripts/verify.sh`: every child project but the `performance-*` ones, from clean, recorded for a release. **Since 0.1.17:** with no option it runs only where the branch changes something the build reads, and `--full` runs it whatever changed ([For maintainers](08-maintainers.md#building-it)). See [Everyday work](04-everyday-work.md) and [For maintainers of the parent](08-maintainers.md). **Since 0.1.19:** a plain `mvn -B verify` is the full suite, the pre-release [category](#category), and a "full verify" in your library means it; `-P soliscode-merge` is what a merge needs, and `-P soliscode-iterate` a quick build that counts for neither. In the parent's repository, a release needs `scripts/verify.sh --release`; `scripts/verify.sh` is the pre-merge category.
