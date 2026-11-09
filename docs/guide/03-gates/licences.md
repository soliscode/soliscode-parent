# Licences

This page helps you fix a build that failed because a dependency's licence is not allowed, or is not named.

## What it checks

Every dependency of your library must be under an OSI-approved licence, and its POM must name that licence in `<licenses>`. That covers every dependency the module resolves: direct and transitive, optional ones, and every scope, `test` included.

The SolisCode libraries are Apache 2.0. What they ship with, and what they are tested with, should be open source too. A licence that is not, in a dependency three levels down, is easy to miss by hand.

The gate is the MojoHaus License Maven Plugin 2.6.0 (`license-maven-plugin`), goal `add-third-party`. It runs at `validate`, in each module with `src/main/java` or `src/test/java`. It checks dependencies only, not the Maven plugins the build uses.

## What OSI-approved means here

The Open Source Initiative approves the licences that meet its Open Source Definition. The gate's list was taken from the SPDX License List, version 8791eda of 2026-10-28: every licence there marked OSI-approved and not deprecated, by its SPDX identifier, such as `Apache-2.0`, `MIT` or `EPL-2.0`. There are 141. It is a copy kept in the parent, not fetched when you build, and changes only in a release of the parent.

A dependency's POM seldom writes the SPDX identifier. It writes `The Apache License, Version 2.0` or `Apache License, Version 2.0`, so the gate maps each common spelling to its identifier first. A dependency whose POM lists several licences passes if one of them is allowed.

**Since 0.1.3:** two more spellings are recognised: `Apache 2.0 License` (scala-logging uses it) as `Apache-2.0`, and `Go License` (RE2/J, which gRPC brings) as `BSD-3-Clause`, since the Go project's licence is the three-clause BSD licence. A library on 0.1.2 that depends on either fails the gate on these names: move it to 0.1.3, rather than asking for an exception.

**Since 0.1.4:** JMH, the OpenJDK benchmark harness, names its licence `GNU General Public License (GPL), version 2, with the Classpath exception`. The gate recognises that name as `GPL-2.0-only`. The Classpath exception only adds permissions to the GPL, so a dependency under it may be used at least as the GPL allows. The gate's report, `THIRD-PARTY.txt`, then lists JMH under `GPL-2.0-only`, without the exception, though the exception still applies to it. A library on 0.1.3 that depends on JMH fails the gate on this name: move it to 0.1.4 or later, rather than asking for a [licence exception](#asking-for-an-exception).

**From the next release:** OSHI, the operating-system and hardware information library, names its licence `SPDX-License-Identifier: MIT`, in the POM of its parent, `oshi-parent`. That is an SPDX tag line, which names one licence, MIT, by its identifier. The gate recognises it as `MIT`. Until then, a library on 0.1.6 that depends on OSHI (`com.github.oshi:oshi-core`) fails the gate on this name: move it to the next release when it is made, rather than asking for a [licence exception](#asking-for-an-exception), which would reach your library no sooner.

## The lists

The lists are in [soliscode-build-tools](../09-glossary.md#build-tools), under [`soliscode/license/`](../../../soliscode-build-tools/src/main/resources/soliscode/license/):

| File | What it holds |
|------|---------------|
| `allowed-licenses.txt` | The allowed licences: one SPDX identifier per line, with the SPDX list version in its header |
| `license-merges.txt` | The spellings POMs use for each licence, mapped to its identifier. Only names that mean one licence are mapped: `BSD License` (which BSD licence?) is not |
| `license-overrides.properties` | The exceptions: a licence given to one version of one dependency whose POM names none, or names it in a way no spelling maps. Each has a comment with the reason. There are none today |
| `artifact-filters.txt` | Empty on purpose, so that no dependency is left out of the check |

Your library uses these lists as they are in the [release](../09-glossary.md#release) of the parent it inherits.

## What a failure looks like

**A licence not on the list.** From a library with a test dependency under a licence that is not OSI-approved (the `license-finding` [child project](../09-glossary.md#child-project)):

```
[INFO] --- license:2.6.0:add-third-party (license) @ license-finding ---
…
[WARNING] There are 1 forbidden licenses used:
[WARNING] License: 'SolisCode Test Licence, not OSI-approved' used by 1 dependencies:
 -License Non-OSI (com.soliscode.it:license-non-osi:1 - https://soliscode.com/license-non-osi)
[INFO] ------------------------------------------------------------------------
[INFO] BUILD FAILURE
…
[ERROR] Failed to execute goal org.codehaus.mojo:license-maven-plugin:2.6.0:add-third-party (license) on project license-finding: There are some forbidden licenses used, please check your dependencies. -> [Help 1]
```

The `License:` line gives the name as the dependency's POM spells it, and the next line the dependency, with its coordinates.

**A dependency that names no licence.** From `license-missing-finding`:

```
[INFO] --- license:2.6.0:add-third-party (license) @ license-missing-finding ---
…
[WARNING] There is 1 dependency with no license :
[WARNING]  - com.soliscode.it--license-none--1
…
[WARNING] There are 1 forbidden licenses used:
[WARNING] License: 'Unknown license' used by 1 dependencies:
 -License None (com.soliscode.it:license-none:1 - no url defined)
…
[ERROR] Failed to execute goal org.codehaus.mojo:license-maven-plugin:2.6.0:add-third-party (license) on project license-missing-finding: There are some forbidden licenses used, please check your dependencies. -> [Help 1]
```

A dependency with no licence gets the name `Unknown license`, which is not on the list, so it fails with the same message.

## How to fix it

1. Find the dependency in the `License:` lines, and check where it comes from: `mvn -B dependency:tree` shows which of your dependencies brings it.
2. If you can do without it, or there is an alternative under an open-source licence, change your dependencies.
3. If the licence is open source and the gate does not recognise its name (a spelling the merges do not map, such as `BSD License`), or the POM names none, ask for an exception (below), unless the parent already recognises the name in a newer release, or will from its next one (the **Since** and **From the next release** notes above): then move to that release.
4. If the licence is not OSI-approved, no exception can let the dependency through. Only OSI-approved licences are allowed. Changing that is the owner's decision, asked for as a rule change ([A rule added, removed or changed](../07-ground-rules.md#a-rule-added-removed-or-changed)).

## Asking for an exception

Open an issue in [soliscode-parent](https://gitlab.com/soliscode/soliscode-parent/-/issues), with what [Ground rules](../07-ground-rules.md#a-licence-exception) lists; the exception covers that exact version, and reaches your library in the parent's next release.

Never add an exception in your own library: not a `src/license/THIRD-PARTY.properties`, not a licence list, merge file or filter of your own. The parent ignores most of them (the `license-finding` and `license-missing-finding` projects write them and still fail), and those it cannot ignore are on the list of what never to do ([Ground rules](../07-ground-rules.md)).

## The THIRD-PARTY.txt it writes

A run that passes writes `target/generated-sources/license/THIRD-PARTY.txt`: every dependency the gate checked, with its licence. It is not packaged into your jar. From the `passing` project, which depends on every library the parent manages:

```

Lists of 14 third-party dependencies.
     (Apache-2.0) Byte Buddy (without dependencies) (net.bytebuddy:byte-buddy:1.18.3 - https://bytebuddy.net/byte-buddy)
     (Apache-2.0) StreamEx (one.util:streamex:0.9.0 - https://github.com/amaembo/streamex)
     (Apache-2.0) Apache Commons Lang (org.apache.commons:commons-lang3:3.21.0 - https://commons.apache.org/proper/commons-lang/)
     (Apache-2.0) Apache Commons Math (org.apache.commons:commons-math3:3.6.1 - http://commons.apache.org/proper/commons-math/)
     (Apache-2.0) org.apiguardian:apiguardian-api (org.apiguardian:apiguardian-api:1.1.2 - https://github.com/apiguardian-team/apiguardian)
     (Apache-2.0) AssertJ Core (org.assertj:assertj-core:3.27.7 - https://assertj.github.io/doc/#assertj-core)
     (Apache-2.0) JSpecify annotations (org.jspecify:jspecify:1.0.1 - https://jspecify.dev/)
     (EPL-2.0) JUnit Jupiter (Aggregator) (org.junit.jupiter:junit-jupiter:6.1.3 - https://junit.org/)
     (EPL-2.0) JUnit Jupiter API (org.junit.jupiter:junit-jupiter-api:6.1.3 - https://junit.org/)
     (EPL-2.0) JUnit Jupiter Engine (org.junit.jupiter:junit-jupiter-engine:6.1.3 - https://junit.org/)
     (EPL-2.0) JUnit Jupiter Params (org.junit.jupiter:junit-jupiter-params:6.1.3 - https://junit.org/)
     (EPL-2.0) JUnit Platform Commons (org.junit.platform:junit-platform-commons:6.1.3 - https://junit.org/)
     (EPL-2.0) JUnit Platform Engine API (org.junit.platform:junit-platform-engine:6.1.3 - https://junit.org/)
     (Apache-2.0) org.opentest4j:opentest4j (org.opentest4j:opentest4j:1.3.0 - https://github.com/ota4j-team/opentest4j)
```

Read it to see what your library depends on, and under which licences.

## No system-scope dependency

A dependency at `system` scope names a jar by its path, with no POM, so the gate has no licence to read; the plugin skips that scope. So the [enforcer](enforcer.md) refuses any `system`-scope dependency, with `A system-scope dependency is not allowed: the licence gate cannot check it`. Depend on an artifact from a repository instead.

## In a library with several modules

The gate resolves each module's dependencies at `validate`. A module that depends on a sibling module needs the sibling's jar, which exists only once the sibling has compiled. So `mvn -B validate` alone fails in such a library: Maven cannot resolve the sibling's artifact, unless an earlier build installed it. Run `mvn -B compile` or later instead ([Troubleshooting](../06-troubleshooting.md#mvn-validate-cannot-resolve-a-sibling-module)).

## What you cannot switch off

The parent fixes the plugin's switches, lists and filters in its own configuration, so a property or a configuration of your own that would skip the gate, make it only warn, change the lists or filter out a dependency changes nothing: `license-finding` and `license-missing-finding` set those and still fail. The build refuses two settings the parent cannot fix as literals: `includedTypes`, which can leave out dependencies of some types, and `missingLicensesFileArtifact`, which reads licences for dependencies that name none from another artifact (below). On 0.1.3 and earlier they narrowed the gate. Deactivating the `license-main` or `license-test` profile still changes the gate for your library alone. All of them are on the list of what never to do ([Ground rules](../07-ground-rules.md)).

**Since 0.1.4:** the [gate guard](../09-glossary.md#gate-guard) fails the build on `includedTypes` and `missingLicensesFileArtifact`, and on a version or dependency of the plugin's that your library sets itself, or a setting of the gate's in an execution with its id ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)). At plugin level, as `license-finding` shows, the parent's settings win and yours are ignored. The gate's execution is now called `soliscode-license` (`license` on 0.1.3 and earlier).

## See also

- [The gates](README.md)
- [The enforcer](enforcer.md): the `system`-scope ban.
- [Ground rules and asking for changes](../07-ground-rules.md)
- [Troubleshooting](../06-troubleshooting.md)
- [build-and-test.md, "Licenses"](../../design/reference/build-and-test.md#licenses): every switch the parent fixes, and the plugin's limits.
- [dependency-management.md, "Licences"](../../design/reference/dependency-management.md#licences)
