# The enforcer

This page helps you fix a build that failed on the Maven enforcer: the Java or Maven version, the shape of the dependencies, a banned artifact, or the coverage setting.

## What it checks

The enforcer runs first, at `validate`, in every module. It checks that the build can be trusted before anything compiles:

| Rule, as the log numbers it | What it requires | Why |
|------------------------------|------------------|-----|
| 0 `RequireJavaVersion` | Java 25 or later, in the JDK Maven runs on (`mvn -v` shows it) | The libraries are compiled for Java 25 |
| 1 `RequireMavenVersion` | Maven 3.9 or later | The parent and its plugins are built and tested with it |
| 2 `DependencyConvergence` | Every dependency resolves to one version, however many paths lead to it | Otherwise Maven picks the nearest version, which may not be the one your code was tested with |
| 3 `BannedDependencies` | No dependency at `system` scope | The [licence gate](licences.md) cannot check a jar named by a path |
| 4 `BanDuplicateClasses` | No class in two jars on one module's class path | Which copy loads depends on the order of the class path |
| 5 `RequireUpperBoundDeps` | Every dependency at least the version that anything depending on it asks for, in every scope | A version pinned lower than a library needs can fail at run time, with `NoSuchMethodError` or a missing class |
| 6 `BanDynamicVersions` | No `LATEST`, `RELEASE` or version range such as `[1.1,2)`; a snapshot, and a range of one version such as `[1.0]`, are allowed | A range resolves to whatever is newest on the day, so the same commit can build differently tomorrow |
| 7 to 11 `BannedDependencies` | None of the [banned artifacts](#a-banned-artifact), in any scope | Each has a maintained replacement, and some have known vulnerabilities |
| 0 `RequireProperty`, in an execution of its own, `soliscode-coverage-minimum` (`enforce-coverage-minimum` on 0.1.3 and earlier) | `jacoco.minimum.coverage` set, as a ratio from 0 to 1, in each module with `src/main/java` | The [coverage gate](coverage.md) needs a minimum, and the parent sets none |

A failure names the rule that failed, as `Rule <n>: <rule> failed with message:`, and then the message. Rules 2 to 11 check every dependency, including the ones your dependencies bring in.

**Since 0.1.19:** Rules 5 to 11 are new. A library on 0.1.18 or earlier has Rules 0 to 4 alone.

**Since 0.1.4:** the executions are called `soliscode-enforcer` (was `enforce`) and `soliscode-coverage-minimum` (was `enforce-coverage-minimum`), and the enforcer also runs the [gate guard](../09-glossary.md#gate-guard) (`soliscode-guard` and, beside each gate, `soliscode-guard-<gate>`), which fails the build when your library changes a gate ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)). `-Denforcer.skipRules` and `-Denforcer.rules` no longer change which rules run, and the build refuses them.

## The coverage setting is missing

From a module with main code and no `jacoco.minimum.coverage` (the `enforcer-finding` [child project](../09-glossary.md#child-project)):

```text
[INFO] --- enforcer:3.7.0:enforce (enforce-coverage-minimum) @ enforcer-finding ---
[INFO] ------------------------------------------------------------------------
[INFO] BUILD FAILURE
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (enforce-coverage-minimum) on project enforcer-finding: 
[ERROR] Rule 0: org.apache.maven.enforcer.rules.property.RequireProperty failed with message:
[ERROR] A module with main code sets jacoco.minimum.coverage, the line coverage its tests
[ERROR]                         must keep (docs/design/reference/build-and-test.md in soliscode-parent, "What a child adds").
```

Set it in the module's POM, at the level its tests reach:

```xml
<properties>
  <jacoco.minimum.coverage>0.80</jacoco.minimum.coverage>
</properties>
```

A value that is not a ratio, such as `80`, fails with `jacoco.minimum.coverage is a ratio from 0 to 1, such as 0.60.`

## A system-scope dependency

From a library with a test dependency on a jar in its own directory (`system-scope-finding`):

```xml
    <dependency>
      <groupId>com.soliscode.it</groupId>
      <artifactId>system-scoped</artifactId>
      <version>1</version>
      <scope>system</scope>
      <systemPath>${project.basedir}/lib/system-scoped.jar</systemPath>
    </dependency>
```

```text
[INFO] --- enforcer:3.7.0:enforce (enforce) @ system-scope-finding ---
[INFO] Rule 0: org.apache.maven.enforcer.rules.version.RequireJavaVersion passed
[INFO] Rule 1: org.apache.maven.enforcer.rules.version.RequireMavenVersion passed
[INFO] Rule 2: org.apache.maven.enforcer.rules.dependency.DependencyConvergence passed
[INFO] Rule 4: org.codehaus.mojo.extraenforcer.dependencies.BanDuplicateClasses passed
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (enforce) on project system-scope-finding: 
[ERROR] Rule 3: org.apache.maven.enforcer.rules.dependency.BannedDependencies failed with message:
[ERROR] A system-scope dependency is not allowed: the licence gate cannot check it
[ERROR]                     (docs/design/reference/build-and-test.md in soliscode-parent, "Licenses"). Depend on an artifact
[ERROR]                     from a repository instead.
[ERROR] com.soliscode.it:system-scope-finding:jar:1
[ERROR]    com.soliscode.it:system-scoped:jar:1 <--- banned via the exclude/include list
```

Depend on the artifact from Maven Central instead, by its coordinates, with no `<scope>system</scope>` and no `<systemPath>`. If it is not in a repository, ask in [soliscode-parent](https://github.com/soliscode/soliscode-parent/issues) ([Ground rules](../07-ground-rules.md)).

## A dependency older than another one needs

**Since 0.1.19:** a new rule, Rule 5. A library on 0.1.18 or earlier does not have it.

From a library that depends on commons-text 1.15.0, which asks for commons-lang3 3.20.0, with commons-lang3 pinned at 3.18.0 in its own `<dependencyManagement>` (the `enforcer-upper-bound-finding` [child project](../09-glossary.md#child-project)). commons-lang3 resolves to one version, 3.18.0, so convergence (Rule 2) passes, but Rule 5 fails:

```text
[INFO] --- enforcer:3.7.0:enforce (soliscode-enforcer) @ enforcer-upper-bound-finding ---
[INFO] Rule 0: org.apache.maven.enforcer.rules.version.RequireJavaVersion passed
[INFO] Rule 1: org.apache.maven.enforcer.rules.version.RequireMavenVersion passed
[INFO] Rule 2: org.apache.maven.enforcer.rules.dependency.DependencyConvergence passed
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (soliscode-enforcer) on project enforcer-upper-bound-finding: 
[ERROR] Rule 5: org.apache.maven.enforcer.rules.dependency.RequireUpperBoundDeps failed with message:
[ERROR] Failed while enforcing RequireUpperBoundDeps. The error(s) are [
[ERROR] Require upper bound dependencies error for org.apache.commons:commons-lang3:3.18.0 [test]. Paths to dependency are:
[ERROR] +-com.soliscode.it:enforcer-upper-bound-finding:1
[ERROR]   +-org.apache.commons:commons-text:1.15.0 [test]
[ERROR]     +-org.apache.commons:commons-lang3:3.18.0 [test] (version managed from 3.20.0)
[ERROR] 
[ERROR] To fix this, add the following to your <dependencyManagement> section:
…
```

`(version managed from 3.20.0)` says that something lowered the version from the 3.20.0 that commons-text asks for. The rule suggests a `<dependencyManagement>` entry, but a library names no third-party version of its own ([Ground rules](../07-ground-rules.md#a-new-managed-library-or-a-new-version)):

- **Your library pins it.** Remove the pin from your `<dependencyManagement>`.
- **The parent manages it** (it is in the parent's `<dependencyManagement>`): the parent's version is too old for one of your dependencies. Ask for it to be raised ([Ground rules](../07-ground-rules.md#a-new-managed-library-or-a-new-version)), or use a version of your dependency that asks for no more than the parent's.
- **It is a SolisCode library**, which the parent does not manage: name versions of them that agree.

**Your parent is older than a SolisCode library you use.** A SolisCode library asks for the versions that the parent it was built on manages. A soliscode-test released on parent 1.2.0, for example, asks for `com.soliscode:soliscode-performance-api` 1.2.0. If your `<parent>` is 1.1.0, Rule 5 fails on it, and you cannot set that version yourself. Move your `<parent>` to at least that release: move it first, or together with the library's version ([Moving to a new release](../05-new-release.md)).

The same can happen if you try your library on a parent built from a working copy (`1.2-SNAPSHOT`). Maven sorts a [snapshot](../09-glossary.md#snapshot) before the releases of the same number: `1.2-SNAPSHOT` is older than 1.2.0. So a SolisCode library released on parent 1.2.0 or later asks for more than the snapshot gives, and Rule 5 fails. One released on 1.1.0 passes. [build-and-test.md](../../design/reference/build-and-test.md#the-enforcers-dependency-rules) shows how to try your library on a working copy, in a local repository of its own.

## A version range

**Since 0.1.19:** a new rule, Rule 6. A library on 0.1.18 or earlier does not have it.

From a library with a test dependency on `org.apiguardian:apiguardian-api:[1.1,2)` (`enforcer-dynamic-version-finding`):

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (soliscode-enforcer) on project enforcer-dynamic-version-finding: 
[ERROR] Rule 6: org.apache.maven.enforcer.rules.dependency.BanDynamicVersions failed with message:
[ERROR] Found 1 dependency with dynamic versions.
[ERROR] Dependency org.apiguardian:apiguardian-api:jar:1.1.2 (test) is referenced with a banned dynamic version [1.1,2)
```

Give the dependency one version, such as `<version>1.1.2</version>`, or none if the parent manages it. `LATEST` and `RELEASE` fail the same way. If the range comes from a dependency's own POM, the line adds `via <your dependency> -> …` before `is referenced`, naming the path. Then ask for the version to be managed ([Ground rules](../07-ground-rules.md#a-new-managed-library-or-a-new-version)), or use a version of that dependency without a range.

## A banned artifact

**Since 0.1.19:** new rules, Rules 7 to 11. A library on 0.1.18 or earlier does not have them.

No module may depend on these, in any scope, directly or through another dependency:

| Banned | Use instead | Where another dependency brings it |
|--------|-------------|------------------------------------|
| `commons-logging:commons-logging` | SLF4J, `org.slf4j:slf4j-api` | Exclude it, and add `org.slf4j:jcl-over-slf4j`, which provides its classes |
| Log4j 1.x, `log4j:log4j` | SLF4J, `org.slf4j:slf4j-api` | Exclude it, and add `org.slf4j:log4j-over-slf4j` |
| JUnit 4, `junit:junit`, and JUnit Vintage, `org.junit.vintage` | JUnit Jupiter, `org.junit.jupiter:junit-jupiter` | Move to a version of that dependency that does not bring it; exclude it only if the dependency never uses JUnit 4 (Testcontainers 1.x does) |
| Joda-Time, `joda-time:joda-time` | `java.time` | Move to a version of that dependency that does not bring it |
| The Java EE APIs that moved to `jakarta.*`: the groups `javax.servlet`, `javax.ws.rs`, `javax.xml.bind`, `javax.activation`, `javax.annotation`, `javax.persistence`, `javax.validation`, `javax.mail`, the umbrella `javax:javaee-api`, and the others [build-and-test.md lists](../../design/reference/build-and-test.md#banned-artifacts) | The Jakarta artifact, such as `jakarta.servlet:jakarta.servlet-api` | Move to a version of that dependency that uses `jakarta.*`; exclude it only if the dependency never loads those classes |

Of these replacements, the parent manages only JUnit Jupiter today. For SLF4J, a bridge or a Jakarta API, ask for it to be managed first ([Ground rules](../07-ground-rules.md#a-new-managed-library-or-a-new-version)): a library names no third-party version of its own.

`javax.inject` is allowed: Maven's own plugin API uses it.

From a library with one artifact of each ban (`enforcer-banned-finding`), Rules 7 to 11 each fail. Here are the first and the last:

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (soliscode-enforcer) on project enforcer-banned-finding: 
[ERROR] Rule 7: org.apache.maven.enforcer.rules.dependency.BannedDependencies failed with message:
[ERROR] commons-logging is not allowed (docs/design/reference/build-and-test.md in soliscode-parent,
[ERROR]                     "Banned artifacts"). Log through SLF4J (org.slf4j:slf4j-api). Where a dependency brings
[ERROR]                     commons-logging, exclude it from that dependency and add org.slf4j:jcl-over-slf4j.
[ERROR] com.soliscode.it:enforcer-banned-finding:jar:1
[ERROR]    commons-logging:commons-logging:jar:1.3.5 <--- banned via the exclude/include list
…
[ERROR] Rule 11: org.apache.maven.enforcer.rules.dependency.BannedDependencies failed with message:
[ERROR] A Java EE API whose packages moved to jakarta.* is not allowed
[ERROR]                     (docs/design/reference/build-and-test.md in soliscode-parent, "Banned artifacts"). Depend on its
[ERROR]                     Jakarta artifact instead, such as jakarta.servlet:jakarta.servlet-api for javax.servlet or
[ERROR]                     jakarta.xml.bind:jakarta.xml.bind-api for javax.xml.bind. Where a dependency brings the javax one,
[ERROR]                     move to a version of it that uses jakarta.*, or exclude the javax one from it if it never loads those
[ERROR]                     classes.
[ERROR] com.soliscode.it:enforcer-banned-finding:jar:1
[ERROR]    javax.servlet:javax.servlet-api:jar:3.1.0 <--- banned via the exclude/include list
```

Each banned artifact is listed under the dependency that brings it: under your module when you declared it yourself, as here. Replace it with what the table says. `mvn -B dependency:tree -Dincludes=<groupId>:<artifactId>` shows the whole path when you need more. An exclusion looks like this:

```xml
<dependency>
  <groupId>org.example</groupId>
  <artifactId>brings-junit</artifactId>
  <exclusions>
    <exclusion>
      <groupId>junit</groupId>
      <artifactId>junit</artifactId>
    </exclusion>
  </exclusions>
</dependency>
```

## The other rules

No child project shows these fail, but [Troubleshooting](../06-troubleshooting.md) has real samples of an old JDK, a convergence failure and the dependency tree that explains it. The message follows the same pattern, `Rule <n>: <rule> failed with message:`.

- **Java or Maven too old.** `mvn -v` shows which Java and Maven the build uses. Maven runs on the JDK that `JAVA_HOME` names, if it is set, and otherwise on the one on your `PATH`: point whichever applies at a Java 25 JDK, and use Maven 3.9 or later.
- **Dependencies that do not converge.** The message lists each path to the dependency and the version it asks for. Run `mvn -B dependency:tree -Dverbose` to see them. A dependency the parent manages always resolves to the parent's version, so a failure is about one it does not. Exclude the older version from the dependency that brings it, and ask in [soliscode-parent](https://github.com/soliscode/soliscode-parent/issues) for the library to be managed. Don't set its version in your own `<dependencyManagement>`: a library names no third-party version; the parent sets them all. If the conflict is between versions of SolisCode libraries, which the parent never manages, name versions of them that agree. [Troubleshooting](../06-troubleshooting.md#dependency-convergence-error) has the message and both fixes.
- **A class in two jars.** The message names the class and both jars. Usually two artifacts ship the same code under different names (an old and a new group ID, or a library and its "all" jar); keep one and exclude the other.

## What you cannot switch off

The parent fixes the enforcer's `skip` and `fail` switches, so `-Denforcer.skip=true` changes nothing: `enforcer-finding`, `system-scope-finding` and the three projects above set both and still fail. You cannot loosen a rule in your POM, such as allowing ranges or letting one banned artifact through: the gate guard refuses it. `rulesToSkip` in your POM's enforcer configuration, `-Denforcer.skipRules` and `-Denforcer.rules` have no effect, and the gate guard refuses them too; never use them ([Ground rules](../07-ground-rules.md)). On 0.1.3 and earlier, skipping a rule with `rulesToSkip`, or replacing the rules with `-Denforcer.rules`, did change the gate.

## See also

- [The gates](README.md)
- [Coverage](coverage.md) and [Licences](licences.md), the gates two of these rules serve.
- [Troubleshooting](../06-troubleshooting.md)
- [build-and-test.md, "The gates a child gets"](../../design/reference/build-and-test.md#the-gates-a-child-gets)
- [dependency-management.md, "Licences"](../../design/reference/dependency-management.md#licences): convergence and duplicate classes.
