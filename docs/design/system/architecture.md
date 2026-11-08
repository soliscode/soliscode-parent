# Architecture

The modules, how the parent and the build-tools jar build each other without a cycle, and how a child uses them. Read [constitution.md](constitution.md) first for the goals and the rules.

## 1. Overview

Built (#1). One Maven reactor of three modules, whose root is the parent itself:

| Module | Packaging | What | Installed |
|--------|-----------|------|-----------|
| `.` (`soliscode-parent`) | pom | The parent POM. Its `<modules>` list is not inherited by children | Yes |
| `soliscode-build-tools` | jar | `soliscode/checkstyle.xml`, `soliscode/javadoc/stylesheet.css`, and the licence gate's lists under `soliscode/license/` (#3), all under `src/main/resources/` | Yes |
| `soliscode-parent-it` | pom | The child projects under `src/it/`, built by the invoker plugin | No (`maven.install.skip`) |

Both modules inherit the parent through its relative path. The reactor builds them in this order: the parent, soliscode-build-tools (which inherits it), soliscode-parent-it (which depends on soliscode-build-tools).

## 2. What a child inherits

Built (#1). A child sets `com.soliscode:soliscode-parent:0.1.N` as its parent, with an empty `<relativePath/>`, so that Maven reads it from `~/.m2`. It inherits:
- the properties, among them every version and `maven.compiler.release` 25;
- `dependencyManagement`, of third-party libraries only, with JUnit's BOM imported;
- `pluginManagement`, with each plugin's version and configuration;
- the plugins bound in `<build><plugins>`: the enforcer, Javadoc's `javadoc-no-fork`, the dependency plugin's site-only unpack, flatten, and JaCoCo's agent;
- the profiles, each activated in the child by a file in its own module: `checkstyle-main` (`src/main/java`), `checkstyle-test` (`src/test/java`), `coverage` (`src/main/java`), `error-prone` (`.errorprone`), `license-main` (`src/main/java`) and `license-test` (`src/test/java`) (#3), and `dependency-check` on request;
- `<reporting>` and the site's `distributionManagement`.

The `revision` property is inherited too, so a child sets its own. What else a child must add is in [build-and-test.md](../reference/build-and-test.md), "What a child adds".

```mermaid
graph LR
  child[a child module]
  parent[soliscode-parent POM]
  tools[soliscode-build-tools jar]
  cs[Checkstyle plugin]
  site[the site's Javadoc]
  child -- inherits --> parent
  parent -- configures --> cs
  cs -- reads checkstyle.xml from its class path --> tools
  parent -- unpacks at pre-site --> tools
  site -- reads stylesheet.css as a file --> tools
```

## 3. Building soliscode-build-tools without itself

Built (#1). The parent's gates read soliscode-build-tools, and soliscode-build-tools inherits the parent. Without care, its own build would need the jar it is building. Two choices keep it from doing so:
- **Checkstyle and the licence gate are the only plugins that have the jar on their class path in a build**, and they run only in a module with Java sources: their executions are bound in the `checkstyle-main` and `checkstyle-test` profiles, and the `license-main` and `license-test` profiles (#3), which `src/main/java` and `src/test/java` activate. soliscode-build-tools has only `src/main/resources`, the parent has no `src/`, and soliscode-parent-it has only `src/it/`, so none of the three runs either plugin, and Maven never resolves the jar for them. (The profiles matter for more than the jar: a plugin dependency on a module of the same reactor is an edge in Maven's build order, so the root, which soliscode-build-tools names as its parent, would make a cycle.) In soliscode-quant, Checkstyle ran in every module; a module with no Java sources had nothing for it to check.
- **The Javadoc stylesheet is a file, not a class path resource.** The site unpacks soliscode-build-tools into `target/soliscode-build-tools/` at `pre-site`, and the Javadoc report's `stylesheetfile` names the file there. The Javadoc plugin has no dependency on the jar, so the Javadoc gate (in every module) never resolves it. A class path stylesheet was tried first: maven-javadoc-plugin 3.12.0 copies it into `apidocs/resource-files/` before creating that directory, fails on a clean build, logs an `IOException`, and falls back to its own stylesheet. The unpack runs in every module of a child, so a child's root (which has no Java but makes the aggregate report) has the stylesheet too. Here, soliscode-build-tools and soliscode-parent-it unbind it (`<phase>none</phase>`): they have no Javadoc, and in one reactor build soliscode-build-tools would unpack itself before it is packaged (the dependency plugin refuses that, MDEP-98). The root still unpacks it, so this project's own site needs soliscode-build-tools installed first.

The version the parent asks for, in the Checkstyle plugin's dependency and in the unpack, is `${revision}` itself, written in place, not through a property a child could set: flatten resolves `${revision}` throughout the POM it installs, so the installed parent names its own release of soliscode-build-tools as a literal. `${project.version}` would not do: in a child it is the child's version.

## 4. The child projects

Built (#1). `soliscode-parent-it/src/it/` holds eighteen child projects: fourteen that inherit the parent as a library would, and four setup projects that the invoker builds and installs first (`setup-*`, #3, #5). Each but `setup-license-none` (which must not inherit the parent's licence) inherits the parent at `@project.version@` (the invoker fills in this build's version) and adds only what a child must add. The invoker installs this build's parent and soliscode-build-tools into `soliscode-parent-it/target/it-repo`, a local repository of its own, so the projects test this build, never an earlier one in `~/.m2`; `src/it/settings.xml` reads `~/.m2` as a remote, so plugins already downloaded are not fetched again.

| Project | Its finding | Expected |
|---------|-------------|----------|
| `passing` | none | Success, with the site: Checkstyle reports 0 violations, the test runs, the coverage check is met, Javadoc is written, the site has a Checkstyle report, the site's JaCoCo report lists its classes with non-zero coverage and the counts of the `verify` report, and has no `jacoco-aggregate/` (#6), the site's Javadoc uses the build-tools stylesheet, and the licence gate allows every managed library, each in `THIRD-PARTY.txt` (#3) |
| `multi-module-site` (#6) | none: a root and two modules, `core` and `app`, `app` depending on `core`, its tests calling `core`, built with `clean site`, `core` setting `jacoco.dataFile` elsewhere | Success, with each module's site JaCoCo report listing its own classes alone, with the line counts its own tests give, no JaCoCo report at the root and no `jacoco-aggregate/` anywhere |
| `license-spellings` (#5) | none: test dependencies `license-apache` and `license-go`, under the spellings `Apache 2.0 License` and `Go License` | Success, with `THIRD-PARTY.txt` giving them `Apache-2.0` and `BSD-3-Clause` |
| `checkstyle-finding` | a star import, with `checkstyle.skip`, `skipExec`, `failOnViolation` and `maxAllowedViolations` set | Failure, with `[AvoidStarImport]` |
| `test-method-name-finding` (#2) | two test methods in test code with underscores in their names, under `@Test` and `@org.junit.jupiter.api.Test`, and a helper with an underscore in its name, with Checkstyle's switches set as in `checkstyle-finding` | Failure, with `[TestMethodName]` and its message for each test method, and one `[MethodName]`, for the helper |
| `test-method-name-main-finding` (#2) | an interface's `@Test` default method in main code with underscores in its name, as soliscode-test's contracts are, with Checkstyle's switches set as in `checkstyle-finding` | Failure, with `[TestMethodName]` and its message, and no `[MethodName]` |
| `javadoc-finding` | a protected method with no comment, with `maven.javadoc.skip` set and `show` set to `public` | Failure, with `warning: no comment` |
| `errorprone-finding` | strings compared with `==`, a WARNING-level check, with `maven.compiler.failOnWarning` set to `false` | Failure, with `[ReferenceEquality]` and `warnings found and -Werror specified` |
| `nullaway-finding` | `null` returned where the result is not `@Nullable`, with `maven.compiler.failOnError` set to `false` and `maven.main.skip` to `true` | Failure, with `[NullAway]` |
| `coverage-finding` | a method no test calls, at a 0.90 minimum, with `jacoco.haltOnFailure` set to `false` and the data file moved | Failure, with `Coverage checks have not been met.` |
| `enforcer-finding` | no `jacoco.minimum.coverage`, with `enforcer.skip` and `enforcer.fail=false` set | Failure, with the enforcer's message for it |
| `license-finding` (#3) | a test dependency, `license-non-osi`, under a licence not on the allowed list, with the licence plugin's skip, fail flags, `force` (and a fresh `THIRD-PARTY.txt` written first), list, merge, override and filter switches set | Failure, with `License: 'SolisCode Test Licence, not OSI-approved' used by 1 dependencies` and `There are some forbidden licenses used` |
| `license-missing-finding` (#3) | a test dependency, `license-none`, whose POM names no licence, with the same switches and a `src/license/THIRD-PARTY.properties` that names one | Failure, with `There is 1 dependency with no license` and `License: 'Unknown license' used by 1 dependencies` |
| `system-scope-finding` (#3) | a test dependency at `system` scope, which the licence gate cannot check, with `enforcer.skip` and `enforcer.fail=false` set | Failure, with `A system-scope dependency is not allowed` |
| `setup-license-non-osi`, `setup-license-none` (#3), `setup-license-apache`, `setup-license-go` (#5) | none: they install `license-non-osi`, `license-none`, `license-apache` and `license-go` into the test repository | Success |

Each project's `verify.groovy` (the setup projects have none) checks its `build.log` for the line that shows which gate ran or failed. Each `*-finding` project also sets, as a property in its own POM, the switch that would turn its gate off or demote it, so that its failure shows the parent fixes that switch (`-D` has the same effect as the property).

## 5. Releases

Built (#1). Both artifacts share the reactor's `${revision}`, so a release installs `soliscode-parent` and `soliscode-build-tools` at the same `0.1.N`. [build-and-test.md](../reference/build-and-test.md), "Releases", gives the procedure.
