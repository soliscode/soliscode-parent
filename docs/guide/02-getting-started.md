# Getting started

This page helps you put a library on the [parent](09-glossary.md#parent) and run its first build.

The example is a small library, `com.example:greeting`, with one class. Every file shown here is from a trial library built on [release](09-glossary.md#release) 0.1.2, with its `<parent>` changed to the current release, and the output is what its build printed on 0.1.2.

**Since 0.1.9:** the [architecture gate](03-gates/architecture.md) checks only classes in the `com.soliscode` and `org.soliscode` packages, and fails a module with main code and no class there. Put your library's code under one of them; the trial's `com.example` code would fail it ([Troubleshooting](06-troubleshooting.md#an-architecture-rule-failed-to-check-any-classes)).

## Before you start

You need JDK 25 on your `PATH` and Maven 3.9 or later. The build refuses older ones.

```bash
java -version
mvn -v
```

```text
openjdk version "25.0.1" 2025-10-21
OpenJDK Runtime Environment (build 25.0.1+8-27)
OpenJDK 64-Bit Server VM (build 25.0.1+8-27, mixed mode, sharing)
Apache Maven 3.9.14 (996c630dbc656c76214ce58821dcc58be960875b)
Maven home: …/maven/3.9.14/libexec
Java version: 25.0.1, vendor: Oracle Corporation, runtime: …/openjdk-25.0.1/Contents/Home
```

You don't install the parent. Each release from 1.1.0 is on [Maven Central](09-glossary.md#maven-central): your first build downloads the parent, and the jars its gates read, into your local repository, as it downloads any other dependency. It needs the network once, and, if your Maven settings send every download to a mirror, a mirror that has Central's artifacts.

The older releases, 0.1.19 and earlier, are not on Central: each is only in the local repository of a machine where it was installed. A library still on one needs it installed on your machine ([Installing a release on another machine](08-maintainers.md#installing-a-release-on-another-machine)).

## What your library adds

Your library adds seven things and nothing else (**Since 1.1.0:** the seventh, its own `<url>` and `<scm>`; six before it). In the order you set them up:

### 1. The parent, and your own version

In `pom.xml`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
  xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <parent>
    <groupId>com.soliscode</groupId>
    <artifactId>soliscode-parent</artifactId>
    <version>1.1.0</version>
    <relativePath/>
  </parent>

  <groupId>com.example</groupId>
  <artifactId>greeting</artifactId>
  <version>${revision}</version>

  <properties>
    <revision>1.0-SNAPSHOT</revision>
    <jacoco.minimum.coverage>0.80</jacoco.minimum.coverage>
  </properties>

  <dependencies>
    <dependency>
      <groupId>org.junit.jupiter</groupId>
      <artifactId>junit-jupiter</artifactId>
      <scope>test</scope>
    </dependency>
  </dependencies>
</project>
```

- **`<version>1.1.0</version>`** names a [release](09-glossary.md#release), so your build stays the same until you change it. Use `1.1.0` or a later `1.1.N`, which Maven downloads from Maven Central.
- **The empty `<relativePath/>`** tells Maven to take the parent from your local repository, which gets it from Maven Central if it is not there yet (from 1.1.0). Without it, Maven looks in `../pom.xml` first, and warns when the POM there is not the parent.
- **Your own `revision`.** If your version is `${revision}`, as here, set the property. Otherwise your library inherits the parent's [revision](09-glossary.md#revision), `1.1-SNAPSHOT` (`0.1-SNAPSHOT` on 0.1.19 and earlier), and gets the parent's version instead of its own. A library with a plain `<version>` doesn't need it.

### 2. The coverage minimum

`jacoco.minimum.coverage`, in the POM above: the share of lines your tests must run, from 0 to 1. `0.80` is 80%. Set it to what your tests reach today, and raise it as they grow.

The parent sets no default on purpose. Without it, the build fails at `validate` with a message saying so. See [Coverage](03-gates/coverage.md).

**From the next release:** `mutation.minimum.score` goes beside it: the share of small changes to your code that your tests must notice, a whole number from 0 to 100. Start at `0`, then set it two points under the score the build prints ([why](03-gates/mutation.md#setting-the-minimum)). Without it, too, the build fails at `validate`. See [Mutation](03-gates/mutation.md).

**From the next release:** `soliscode.api.baseline` goes there as well: the last release of this module on Maven Central, which each build compares your public classes with. For a new library it is `none`; change it to the version after your first release, or the gate never checks anything. Without it, too, the build fails at `validate`. See [API compatibility](03-gates/api-compatibility.md).

### 3. Dependencies, without versions for what the parent manages

`junit-jupiter` above has no `<version>`: the parent gives it a [managed version](09-glossary.md#managed-version). [Everyday work](04-everyday-work.md#what-the-parent-manages) lists them. Give a version only for another SolisCode library. A third-party library the parent doesn't manage must be added to the parent first ([A library the parent does not manage](04-everyday-work.md#a-library-the-parent-does-not-manage)).

If you give a version for a managed library, your library stops getting the shared version, and drifts from the others.

### 4. `.mvn/jvm.config`

Create `.mvn/jvm.config` at your library's root with exactly these lines:

```text
--add-exports jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED
--add-exports jdk.compiler/com.sun.tools.javac.file=ALL-UNNAMED
--add-exports jdk.compiler/com.sun.tools.javac.main=ALL-UNNAMED
--add-exports jdk.compiler/com.sun.tools.javac.model=ALL-UNNAMED
--add-exports jdk.compiler/com.sun.tools.javac.parser=ALL-UNNAMED
--add-exports jdk.compiler/com.sun.tools.javac.processing=ALL-UNNAMED
--add-exports jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED
--add-exports jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED
--add-opens jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED
--add-opens jdk.compiler/com.sun.tools.javac.comp=ALL-UNNAMED
```

ErrorProne runs inside the Java compiler, in Maven's own JVM, and needs these parts of the JDK opened to it. Without the file, compiling fails:

```text
[INFO] Compiling 2 source files with javac [debug:lines,vars,source release 25] to target/classes
…
java.lang.IllegalAccessError: class com.google.errorprone.BaseErrorProneJavaCompiler (in unnamed module @0x164cad52) cannot access class com.sun.tools.javac.api.BasicJavacTask (in module jdk.compiler) because module jdk.compiler does not export com.sun.tools.javac.api to unnamed module @0x164cad52
…
[ERROR] An unknown compilation problem occurred
…
[INFO] BUILD FAILURE
```

A build that finds nothing to recompile doesn't show this, so you may first see it after `mvn clean`.

### 5. An empty `.errorprone` file

```bash
touch .errorprone
```

The file turns on [ErrorProne and NullAway](03-gates/errorprone-nullaway.md) for the module it is in. Put one in every module with main code. Without it, those checks don't run, and the bugs they catch reach your users. NullAway checks only code in `com.soliscode.*` and `org.soliscode.*` packages, so the trial's `com.example` code gets ErrorProne alone; a SolisCode library gets both.

### 6. `.flattened-pom.xml` in `.gitignore`

```text
target/
.flattened-pom.xml
```

Every build that reaches `process-resources` writes a `.flattened-pom.xml` beside each `pom.xml`: the POM with `${revision}` filled in, which is what gets installed. It is generated, so don't commit it.

### 7. Your own `<url>` and `<scm>`

**Since 1.1.0:** your root POM names its own repository. The parent's `<url>` and `<scm>` are soliscode-parent's own GitHub repository's, and a library inherits them exactly as they are, so a library that sets none says in its POM that it lives in soliscode-parent's repository. Once a POM is on Maven Central it can never be changed, so set them before your first deploy, and set them even if you never deploy. For a library at `https://github.com/soliscode/greeting`:

```xml
<url>https://github.com/soliscode/greeting</url>

<scm>
  <connection>scm:git:git@github.com:soliscode/greeting.git</connection>
  <developerConnection>scm:git:git@github.com:soliscode/greeting.git</developerConnection>
  <url>https://github.com/soliscode/greeting</url>
</scm>
```

They go after `<version>` in the root `pom.xml`. In a library with several modules, the modules inherit the root's. No check enforces it: the build passes without them.

### What you don't add

No plugin versions, no `maven.compiler.release`, no Checkstyle rules, and no Surefire, Javadoc or JaCoCo configuration: the parent has them all. Your library also inherits the parent's `<licenses>` (Apache 2.0) and `<developers>`, which the SolisCode libraries share, and, on 0.1.19 and earlier, its `<url>`, with your artifact's name added at the end.

**Since 0.1.13:** it also inherits `<organization>`, Evan Bergstrom, which your site and Javadoc print as the copyright holder. A library with another holder sets its own `<organization>` and `<inceptionYear>`.

## Code that passes the gates

**Since 0.1.13:** every Java file, main and test, starts with a copyright header ([Checkstyle](03-gates/checkstyle.md#the-copyright-header)). The files below have it; on 0.1.12 it is optional. The trial's outputs on this page were printed without it, so their line numbers are five lower than in the files shown.

Your code must pass every [gate](09-glossary.md#gate) from the start. The trial library's class shows the shape: a Javadoc comment on the class and on every public member (classic `/** */` or Markdown `///`), and `final` parameters.

The class declares its constructor and documents it. A class with no constructor gets a default one, which has no comment, and the Javadoc gate fails on it:

```text
[INFO] --- javadoc:3.12.0:javadoc-no-fork (javadoc) @ greeting ---
[WARNING] Javadoc Warnings
[WARNING] …/src/main/java/com/example/greeting/Greeter.java:4: warning: use of default constructor, which does not provide a comment
[WARNING] public final class Greeter {
[WARNING] ^
[WARNING] 1 warning
…
[INFO] BUILD FAILURE
```

`src/main/java/com/example/greeting/Greeter.java`:

```java
/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.example.greeting;

/// Builds greetings.
public final class Greeter {

    /// Creates a greeter.
    public Greeter() {
        // nothing to set up
    }

    /// Returns the greeting for a name.
    ///
    /// @param name the name to greet
    /// @return the greeting
    public String greet(final String name) {
        return "Hello, " + name;
    }
}
```

`src/main/java/com/example/greeting/package-info.java`, the package's comment. The file is optional: without one, the build passes. If you write one, it needs a comment, or the Javadoc gate fails:

```text
[WARNING] Javadoc Warnings
[WARNING] …/src/main/java/com/example/greeting/package-info.java:1: warning: no comment
[WARNING] package com.example.greeting;
[WARNING] ^
[WARNING] 1 warning
…
[INFO] BUILD FAILURE
```

The trial's, with its comment:

```java
/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

/// Greetings, for the guide's trial library.
package com.example.greeting;
```

`src/test/java/com/example/greeting/GreeterTest.java`. The class name ends in `Test`, or Surefire won't run it. The method name is plain camelCase, with the readable sentence in `@DisplayName`:

```java
/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.example.greeting;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GreeterTest {

    @Test
    @DisplayName("greet puts the name after Hello")
    void greetReturnsGreeting() {
        assertEquals("Hello, Ada", new Greeter().greet("Ada"));
    }
}
```

The library now has these files:

```text
.errorprone
.gitignore
.mvn/jvm.config
pom.xml
src/main/java/com/example/greeting/Greeter.java
src/main/java/com/example/greeting/package-info.java
src/test/java/com/example/greeting/GreeterTest.java
```

## The first build

From your library's root:

```bash
mvn -B verify
```

```text
[INFO] Building greeting 1.0-SNAPSHOT
…
[INFO] --- enforcer:3.7.0:enforce (enforce) @ greeting ---
[INFO] Rule 0: org.apache.maven.enforcer.rules.version.RequireJavaVersion passed
[INFO] Rule 1: org.apache.maven.enforcer.rules.version.RequireMavenVersion passed
[INFO] Rule 2: org.apache.maven.enforcer.rules.dependency.DependencyConvergence passed
[INFO] Rule 3: org.apache.maven.enforcer.rules.dependency.BannedDependencies passed
[INFO] Rule 4: org.codehaus.mojo.extraenforcer.dependencies.BanDuplicateClasses passed
[INFO] 
[INFO] --- enforcer:3.7.0:enforce (enforce-coverage-minimum) @ greeting ---
[INFO] Rule 0: org.apache.maven.enforcer.rules.property.RequireProperty passed
[INFO] 
[INFO] --- checkstyle:3.6.0:check (validate) @ greeting ---
[INFO] Starting audit...
Audit done.
[INFO] You have 0 Checkstyle violations.
[INFO] 
[INFO] --- license:2.6.0:add-third-party (license) @ greeting ---
…
[INFO] Writing third-party file to …/greeting/target/generated-sources/license/THIRD-PARTY.txt
…
[INFO] --- compiler:3.16.0:compile (default-compile) @ greeting ---
[INFO] Recompiling the module because of changed source code.
[INFO] Compiling 2 source files with javac [debug:lines,vars,source release 25] to target/classes
…
[INFO] --- surefire:3.6.1:test (default-test) @ greeting ---
…
[INFO] ---com.example.greeting.GreeterTest - 0.082 s
[INFO]    '-- [OK] greet puts the name after Hello - 0.057 s
[INFO] 
[INFO] Results:
[INFO] 
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
…
[INFO] --- javadoc:3.12.0:javadoc-no-fork (javadoc) @ greeting ---
[INFO] 
[INFO] --- jacoco:0.8.16:report (report) @ greeting ---
…
[INFO] --- jacoco:0.8.16:check (check) @ greeting ---
…
[INFO] All coverage checks have been met.
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
```

This was built on 0.1.2. Since 0.1.4, the executions are called `soliscode-…` (`soliscode-enforcer` for `enforce`, and so on), and the [gate guard](09-glossary.md#gate-guard)'s executions, `soliscode-guard` and a `soliscode-guard-<gate>` before each gate, print many more `RequireProperty passed` lines. [The gates](03-gates/README.md) has a sample from 0.1.4.

What each part tells you:

| Line | Gate | It means |
|------|------|----------|
| `Rule 0` to `Rule 4 … passed` (**Since 0.1.19:** to `Rule 11`) | [The enforcer](03-gates/enforcer.md) | Your JDK, Maven and dependencies are as the parent requires |
| `RequireProperty passed` | [Coverage](03-gates/coverage.md), and, since 0.1.4, the gate guard | Under `soliscode-coverage-minimum` (`enforce-coverage-minimum` here): `jacoco.minimum.coverage` is set. Under `soliscode-guard…`: your POM leaves the gates as the parent set them |
| `You have 0 Checkstyle violations.` | [Checkstyle](03-gates/checkstyle.md) | Main and test code follow the style |
| `Writing third-party file` | [Licences](03-gates/licences.md) | Every dependency's licence is allowed. The file lists each one and its licence |
| `Compiling 2 source files` | [ErrorProne and NullAway](03-gates/errorprone-nullaway.md) | ErrorProne runs inside the compiler and prints nothing when it finds nothing. NullAway skips this `com.example` code; in a SolisCode package it runs here too |
| `Tests run: 1, Failures: 0` | | The tests passed |
| `javadoc-no-fork` with nothing after it | [Javadoc](03-gates/javadoc.md) | Every comment is there and well formed |
| `All coverage checks have been met.` | [Coverage](03-gates/coverage.md) | The tests ran at least your minimum share of lines |

The first build on a machine may download plugins first; the trial library's build then took about ten seconds. If yours fails, find the message in [Troubleshooting](06-troubleshooting.md).

## A library with several modules

Put the parent in the root POM, and have each module name the root as its parent. The trial library has two modules: `greeting-core` (the `Greeter` above) and `greeting-formal`, which uses it.

```text
.gitignore
.mvn/jvm.config
pom.xml
greeting-core/.errorprone
greeting-core/pom.xml
greeting-core/src/…
greeting-formal/.errorprone
greeting-formal/pom.xml
greeting-formal/src/…
```

The root `pom.xml`, with the parent, the library's own `revision`, and its own modules in `<dependencyManagement>`, so that the modules name each other without versions:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
  xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <parent>
    <groupId>com.soliscode</groupId>
    <artifactId>soliscode-parent</artifactId>
    <version>1.1.0</version>
    <relativePath/>
  </parent>

  <groupId>com.example</groupId>
  <artifactId>greeting-parent</artifactId>
  <version>${revision}</version>
  <packaging>pom</packaging>

  <properties>
    <revision>1.0-SNAPSHOT</revision>
  </properties>

  <dependencyManagement>
    <dependencies>
      <dependency>
        <groupId>com.example</groupId>
        <artifactId>greeting-core</artifactId>
        <version>${project.version}</version>
      </dependency>
    </dependencies>
  </dependencyManagement>

  <modules>
    <module>greeting-core</module>
    <module>greeting-formal</module>
  </modules>
</project>
```

`greeting-formal/pom.xml`, naming the root as its parent. It has no `<relativePath>`, so Maven finds the root at `../pom.xml`. It names `greeting-core` without a version, which the root manages:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
  xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <parent>
    <groupId>com.example</groupId>
    <artifactId>greeting-parent</artifactId>
    <version>${revision}</version>
  </parent>

  <artifactId>greeting-formal</artifactId>

  <properties>
    <jacoco.minimum.coverage>0.80</jacoco.minimum.coverage>
  </properties>

  <dependencies>
    <dependency>
      <groupId>com.example</groupId>
      <artifactId>greeting-core</artifactId>
    </dependency>
    <dependency>
      <groupId>org.junit.jupiter</groupId>
      <artifactId>junit-jupiter</artifactId>
      <scope>test</scope>
    </dependency>
  </dependencies>
</project>
```

`greeting-core/pom.xml` is the same without the dependency on `greeting-core`.

Where each thing goes:

| What | Where |
|------|-------|
| The parent and `revision` | The root POM only |
| The versions of your own modules, at `${project.version}` | The root's `<dependencyManagement>`; the modules name each other without versions |
| `.mvn/jvm.config` and `.gitignore` | The root only. Run every build from the root: a build started in a module builds only that module, against whatever of its siblings is installed |
| `.errorprone` | Each module with main code; not the root |
| `jacoco.minimum.coverage` | Each module with `src/main/java`, so each sets its own minimum. The root has no code and needs none |
| `mutation.minimum.score` | **From the next release:** beside it, in the same modules |
| `soliscode.api.baseline` | **From the next release:** beside it too: `none`, until the module's first release on Maven Central ([API compatibility](03-gates/api-compatibility.md#setting-the-release-to-compare-with)) |
| `soliscode.mutation.base` | **From the next release:** the root POM, and only if your default branch is `master` |
| Main code in `com.soliscode` or `org.soliscode` | **Since 0.1.9:** each module with `src/main/java`, for the [architecture gate](03-gates/architecture.md) |

Build from the root:

```bash
mvn -B verify
```

```text
[INFO] Reactor Build Order:
[INFO] 
[INFO] greeting-parent                                                    [pom]
[INFO] greeting-core                                                      [jar]
[INFO] greeting-formal                                                    [jar]
…
[INFO] Building greeting-core 1.0-SNAPSHOT                                [2/3]
…
[INFO] You have 0 Checkstyle violations.
[INFO] 
[INFO] --- license:2.6.0:add-third-party (license) @ greeting-core ---
…
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
…
[INFO] All coverage checks have been met.
…
[INFO] Building greeting-formal 1.0-SNAPSHOT                              [3/3]
…
[INFO] You have 0 Checkstyle violations.
[INFO] 
[INFO] --- license:2.6.0:add-third-party (license) @ greeting-formal ---
…
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
…
[INFO] All coverage checks have been met.
[INFO] ------------------------------------------------------------------------
[INFO] Reactor Summary for greeting-parent 1.0-SNAPSHOT:
[INFO] 
[INFO] greeting-parent .................................... SUCCESS [  1.119 s]
[INFO] greeting-core ...................................... SUCCESS [  6.470 s]
[INFO] greeting-formal .................................... SUCCESS [  3.650 s]
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
```

The root runs the enforcer only: it has no code for the other gates. Each module runs every gate on its own code.

In a library like this one, where a module depends on another, `mvn -B validate` alone fails unless the module it depends on is installed: the licence gate resolves every dependency, and the sibling's classes exist only once a build reaches `compile`. From clean:

```bash
mvn -B clean validate
```

<!-- Maven prints a tab here. -->
<!-- markdownlint-disable MD010 -->

```text
…
[INFO] greeting-parent .................................... SUCCESS [  0.590 s]
[INFO] greeting-core ...................................... SUCCESS [  3.647 s]
[INFO] greeting-formal .................................... FAILURE [  0.018 s]
…
[INFO] BUILD FAILURE
…
[ERROR] Failed to execute goal on project greeting-formal: Could not resolve dependencies for project com.example:greeting-formal:jar:1.0-SNAPSHOT
[ERROR] dependency: com.example:greeting-core:jar:1.0-SNAPSHOT (compile)
[ERROR] 	Could not find artifact com.example:greeting-core:jar:1.0-SNAPSHOT
```

<!-- markdownlint-enable MD010 -->

Use `mvn -B compile` or later instead ([Troubleshooting](06-troubleshooting.md#mvn-validate-cannot-resolve-a-sibling-module)).

## See also

- [What the parent gives you](01-what-the-parent-gives-you.md)
- [The gates](03-gates/README.md): what each one checks, and how to fix a finding.
- **From the next release:** [Copying the checks](03-gates/copying-the-checks.md): known vulnerabilities, secrets, scripts, documents and workflows, which your library does not inherit.
- [Everyday work](04-everyday-work.md): the commands you use day to day.
- [Troubleshooting](06-troubleshooting.md)
- [build-and-test.md, "What a child adds"](../design/reference/build-and-test.md#what-a-child-adds): the same list, for maintainers.
