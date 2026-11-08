# The enforcer

This page helps you fix a build that failed on the Maven enforcer: the Java or Maven version, the shape of the dependencies, or the coverage setting.

## What it checks

The enforcer runs first, at `validate`, in every module. It checks that the build can be trusted before anything compiles:

| Rule, as the log numbers it | What it requires | Why |
|------------------------------|------------------|-----|
| 0 `RequireJavaVersion` | Java 25 or later, in the JDK Maven runs on (`mvn -v` shows it) | The libraries are compiled for Java 25 |
| 1 `RequireMavenVersion` | Maven 3.9 or later | The parent and its plugins are built and tested with it |
| 2 `DependencyConvergence` | Every dependency resolves to one version, however many paths lead to it | Otherwise Maven picks the nearest version, which may not be the one your code was tested with |
| 3 `BannedDependencies` | No dependency at `system` scope | The [licence gate](licences.md) cannot check a jar named by a path |
| 4 `BanDuplicateClasses` | No class in two jars on one module's class path | Which copy loads depends on the order of the class path |
| 0 `RequireProperty`, in an execution of its own, `soliscode-coverage-minimum` (`enforce-coverage-minimum` on 0.1.3 and earlier) | `jacoco.minimum.coverage` set, as a ratio from 0 to 1, in each module with `src/main/java` | The [coverage gate](coverage.md) needs a minimum, and the parent sets none |

A failure names the rule that failed, as `Rule <n>: <rule> failed with message:`, and then the message.

**Since 0.1.4:** the executions are called `soliscode-enforcer` (was `enforce`) and `soliscode-coverage-minimum` (was `enforce-coverage-minimum`), and the enforcer also runs the [gate guard](../09-glossary.md#gate-guard) (`soliscode-guard` and, beside each gate, `soliscode-guard-<gate>`), which fails the build when your library changes a gate ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)). `-Denforcer.skipRules` and `-Denforcer.rules` no longer change which rules run, and the build refuses them.

## The coverage setting is missing

From a module with main code and no `jacoco.minimum.coverage` (the `enforcer-finding` [child project](../09-glossary.md#child-project)):

```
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

```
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

Depend on the artifact from Maven Central instead, by its coordinates, with no `<scope>system</scope>` and no `<systemPath>`. If it is not in a repository, ask in [soliscode-parent](https://gitlab.com/soliscode/soliscode-parent/-/issues) ([Ground rules](../07-ground-rules.md)).

## The other rules

No child project shows these fail, but [Troubleshooting](../06-troubleshooting.md) has real samples of an old JDK, a convergence failure and the dependency tree that explains it. The message follows the same pattern, `Rule <n>: <rule> failed with message:`.

- **Java or Maven too old.** `mvn -v` shows which Java and Maven the build uses. Maven runs on the JDK that `JAVA_HOME` names, if it is set, and otherwise on the one on your `PATH`: point whichever applies at a Java 25 JDK, and use Maven 3.9 or later.
- **Dependencies that do not converge.** The message lists each path to the dependency and the version it asks for. Run `mvn -B dependency:tree -Dverbose` to see them. A dependency the parent manages always resolves to the parent's version, so a failure is about one it does not. Exclude the older version from the dependency that brings it, and ask in [soliscode-parent](https://gitlab.com/soliscode/soliscode-parent/-/issues) for the library to be managed. Don't set its version in your own `<dependencyManagement>`: a library names no third-party version; the parent sets them all. If the conflict is between versions of SolisCode libraries, which the parent never manages, name versions of them that agree. [Troubleshooting](../06-troubleshooting.md#dependency-convergence-error) has the message and both fixes.
- **A class in two jars.** The message names the class and both jars. Usually two artifacts ship the same code under different names (an old and a new group ID, or a library and its "all" jar); keep one and exclude the other.

## What you cannot switch off

The parent fixes the enforcer's `skip` and `fail` switches, so `-Denforcer.skip=true` changes nothing: `enforcer-finding` and `system-scope-finding` set both and still fail. `rulesToSkip` in your POM's enforcer configuration, `-Denforcer.skipRules` and `-Denforcer.rules` have no effect either, and the gate guard refuses them; never use them ([Ground rules](../07-ground-rules.md)). On 0.1.3 and earlier, skipping a rule with `rulesToSkip`, or replacing the rules with `-Denforcer.rules`, did change the gate.

## See also

- [The gates](README.md)
- [Coverage](coverage.md) and [Licences](licences.md), the gates two of these rules serve.
- [Troubleshooting](../06-troubleshooting.md)
- [build-and-test.md, "The gates a child gets"](../../design/reference/build-and-test.md#the-gates-a-child-gets)
- [dependency-management.md, "Licences"](../../design/reference/dependency-management.md#licences): convergence and duplicate classes.
