# Everyday work

This page helps you with the commands you run every day, your dependencies, your tests, benchmarks and your library's site, and, since 0.1.14, your documentation and its published Javadoc; since 1.1.0, deploying your library to Maven Central.

The samples come from a small trial library, `com.soliscode:soliscode-greeter`, built on release 0.1.2 of the [parent](09-glossary.md#parent). It sets a plain `<version>1.0-SNAPSHOT</version>`, where [Getting started](02-getting-started.md) uses `${revision}`; the commands work the same with either. Where a sample needs several modules, it comes from a second trial library with two modules, `greetings-core` and `greetings-app`, which depends on it; [Getting started](02-getting-started.md#a-library-with-several-modules) builds one like it.

## The commands

Run each from your library's root.

| Command | What it does |
|---------|--------------|
| `mvn -B verify` | The whole build, with every [gate](09-glossary.md#gate) (the performance gate has its own command). Run it before you commit. **Since 0.1.19:** the full suite, the [category](09-glossary.md#category) a release runs; before a merge, the merge build below is enough. **From the next release:** this build measures every [mutant](09-glossary.md#mutant) and can take up to an hour, so use the merge build before a commit too |
| `mvn -B -P soliscode-iterate verify` | **Since 0.1.19:** a quick build while you code: Checkstyle, ErrorProne and NullAway, and your unit tests ([Lighter builds](#lighter-builds)) |
| `mvn -B -P soliscode-merge verify` | **Since 0.1.19:** what a branch must pass before you merge it: every gate, and the untagged integration tests |
| `mvn -B -Dtest='GreeterTest#greetReturnsGreeting' test` | One test class, or one test method, and nothing after the tests |
| `mvn -B site` | The site: Javadoc and the reports |
| `mvn -B -P dependency-check -DskipTests verify` | The vulnerability check, on request |
| `mvn -B install` | Puts your library into your local Maven repository, for another library to use |
| `mvn -B test-compile exec:exec@soliscode-benchmark` | **Since 0.1.10:** runs the module's JMH benchmarks, on their own: from the module's root, or with `-pl <module>` ([Benchmarks](#benchmarks)) |

### The whole build

```bash
mvn -B verify
```

```
…
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
…
[INFO] --- javadoc:3.12.0:javadoc-no-fork (javadoc) @ soliscode-greeter ---
…
[INFO] --- jacoco:0.8.16:check (check) @ soliscode-greeter ---
[INFO] Loading execution data file …/target/jacoco.exec
[INFO] Analyzed bundle 'soliscode-greeter' with 1 classes
[INFO] All coverage checks have been met.
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
```

This is the [verify](09-glossary.md#verify) that counts. A build that stops earlier, at `test` or `compile`, skips the Javadoc gate and the coverage check, both after the tests. **Since 0.1.9:** it also skips the [architecture gate](03-gates/architecture.md), which runs at `prepare-package`. [Getting started](02-getting-started.md#the-first-build) shows the whole output, and what each gate's line means.

### Lighter builds

**Since 0.1.19:** the parent has two lighter builds, each a [category](09-glossary.md#category) of checks. Use them in place of a skip switch or a profile turned off.

| Build | When | What runs |
|-------|------|-----------|
| `mvn -B -P soliscode-iterate verify` | After each change, while you code | The [enforcer](03-gates/enforcer.md)'s Java and Maven checks, [Checkstyle](03-gates/checkstyle.md), [ErrorProne and NullAway](03-gates/errorprone-nullaway.md), your unit tests, and the [gate guard](09-glossary.md#gate-guard) of those |
| `mvn -B -P soliscode-merge verify` | Before you merge a branch | Every gate, and the untagged [integration tests](#integration-tests). **From the next release:** the [mutation gate](03-gates/mutation.md) on the lines you changed alone |
| `mvn -B verify` | Before a release | Every gate, and every integration test but those tagged `on-demand`; then the performance gate, on its own command, if your library has it |

A green quick build is not a green build for a merge: only the merge build, or the full one, is.

Here is the quick build of a module whose code would fail the Javadoc, coverage, licence, architecture and enforcer gates, with an integration test that fails (the `category-iterate` [child project](09-glossary.md#child-project), built on `main` before 0.1.19). Only the checks the quick build keeps run, and it passes:

```
[INFO] --- enforcer:3.7.0:enforce (soliscode-guard-checkstyle) @ category-iterate ---
…
[INFO] --- enforcer:3.7.0:enforce (soliscode-guard-error-prone) @ category-iterate ---
…
[INFO] --- enforcer:3.7.0:enforce (soliscode-guard-iterate) @ category-iterate ---
…
[INFO] --- enforcer:3.7.0:enforce (soliscode-enforcer-iterate) @ category-iterate ---
…
[INFO] --- checkstyle:3.6.0:check (soliscode-checkstyle) @ category-iterate ---
…
[INFO] --- compiler:3.16.0:compile (default-compile) @ category-iterate ---
…
[INFO] --- surefire:3.6.1:test (default-test) @ category-iterate ---
…
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
…
[INFO] --- jar:3.5.1:jar (default-jar) @ category-iterate ---
…
[INFO] BUILD SUCCESS
```

A lighter build never installs or deploys anything. `mvn -B -P soliscode-iterate install` fails, and puts nothing in your local Maven repository:

```
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (soliscode-category) on project category-iterate: 
[ERROR] Rule 0: org.apache.maven.enforcer.rules.AlwaysFail failed with message:
[ERROR] This build ran the iteration category (-P soliscode-iterate). A build that is installed or deployed runs the full suite: run it without the profile (docs/design/reference/categories.md in soliscode-parent, section 2).
```

So a release, which installs, always runs the full suite, and the performance gate's release check refuses both profiles too. [categories.md](../design/reference/categories.md) has the detail.

### One test

`-Dtest` takes a class name, or a class and a method joined by `#`. Stop at `test`: at `verify` the coverage check would measure only the tests you ran.

```bash
mvn -B -Dtest='GreeterTest#greetReturnsGreeting' test
```

```
[INFO]  T E S T S
[INFO] -------------------------------------------------------
[INFO] ---com.soliscode.greeter.GreeterTest - 0.353 s
[INFO]    '-- [OK] greet puts the name after Hello - 0.309 s
[INFO] 
[INFO] Results:
[INFO] 
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
…
[INFO] BUILD SUCCESS
```

The test report prints each test's `@DisplayName` ([Tests](#tests), below).

In the library with two modules, `-Dtest` fails in each module that has no test of that name, here `greetings-app`:

```bash
mvn -B -Dtest=GreeterTest test
```

```
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-surefire-plugin:3.6.1:test (default-test) on project greetings-app: No tests matching pattern "GreeterTest" were executed! (Set -Dsurefire.failIfNoSpecifiedTests=false to ignore this error.) -> [Help 1]
```

Build only the module that has the test, if it depends on no other module of yours:

```bash
mvn -B -pl greetings-core -Dtest=GreeterTest test
```

Otherwise, tell Surefire to let the other modules run no tests:

```bash
mvn -B -Dtest=WorldGreeterTest -Dsurefire.failIfNoSpecifiedTests=false test
```

**Since 0.1.9:** `-Dtest` picks among your own tests only. The [architecture gate](03-gates/architecture.md) runs after them, at `prepare-package`, with all its rules, so `mvn test` does not run it.

### The licence check

The [licence gate](03-gates/licences.md) runs at `validate` in every module with `src/main/java` or `src/test/java`; you don't ask for it. It writes the list of your dependencies and their licences to `target/generated-sources/license/THIRD-PARTY.txt`:

```bash
cat target/generated-sources/license/THIRD-PARTY.txt
```

```
Lists of 11 third-party dependencies.
     (Apache-2.0) Byte Buddy (without dependencies) (net.bytebuddy:byte-buddy:1.18.3 - https://bytebuddy.net/byte-buddy)
     (Apache-2.0) org.apiguardian:apiguardian-api (org.apiguardian:apiguardian-api:1.1.2 - https://github.com/apiguardian-team/apiguardian)
     (Apache-2.0) AssertJ Core (org.assertj:assertj-core:3.27.7 - https://assertj.github.io/doc/#assertj-core)
     (Apache-2.0) JSpecify annotations (org.jspecify:jspecify:1.0.1 - https://jspecify.dev/)
     (EPL-2.0) JUnit Jupiter (Aggregator) (org.junit.jupiter:junit-jupiter:6.1.3 - https://junit.org/)
…
```

In a library with one module, `mvn -B validate` is the quickest way to run it. In a library with several modules, run `mvn -B compile` instead ([Troubleshooting](06-troubleshooting.md#mvn-validate-cannot-resolve-a-sibling-module) says why).

### The vulnerability check

The [dependency check](03-gates/dependency-check.md) looks up your dependencies in the NVD, the US list of known vulnerabilities. It needs an NVD API key in the environment variable `NVD_API_KEY`, never in a file. It reports and never fails the build.

```bash
mvn -B -P dependency-check -DskipTests verify
```

```
[INFO] --- dependency-check:13.0.0:aggregate (dependency-check) @ soliscode-greeter ---
[INFO] Checking for updates
[INFO] NVD API has 61,592 records in this update
…
[INFO] Check for updates complete (36381 ms)
…
[INFO] Analysis Complete (2 seconds)
[INFO] Writing HTML report to: …/target/dependency-check-report.html
…
[INFO] BUILD SUCCESS
```

Open `target/dependency-check-report.html` for the findings. The first run on a machine downloads the whole NVD database, which takes much longer.

`-DskipTests` is fine here, since this run is for the report only. It is never part of the build you rely on: without tests, the coverage check passes without checking.

### Installing for another library

When one of your libraries needs another that you have changed but not released, install it into your local Maven repository:

```bash
mvn -B install
```

```
…
[INFO] --- install:3.2.0:install (default-install) @ soliscode-greeter ---
[INFO] Installing …/.flattened-pom.xml to …/soliscode-greeter-1.0-SNAPSHOT.pom
[INFO] Installing …/soliscode-greeter-1.0-SNAPSHOT.jar to …/soliscode-greeter-1.0-SNAPSHOT.jar
…
[INFO] BUILD SUCCESS
```

This runs the whole build first, then copies the jar to `~/.m2/repository`. The other library then names it with the version you installed:

```xml
<dependency>
  <groupId>com.soliscode</groupId>
  <artifactId>soliscode-greeter</artifactId>
  <version>1.0-SNAPSHOT</version>
</dependency>
```

A `-SNAPSHOT` version is whatever you installed last, so install again after each change.

## Dependencies

### What the parent manages

The parent sets the version of each library below. Name them without a `<version>`:

```xml
<dependency>
  <groupId>org.assertj</groupId>
  <artifactId>assertj-core</artifactId>
  <scope>test</scope>
</dependency>
```

| Library | Version | Scope you use |
|---------|---------|---------------|
| Apache Commons Lang (`org.apache.commons:commons-lang3`) | 3.21.0 | compile |
| Apache Commons Math (`org.apache.commons:commons-math3`) | 3.6.1 | compile |
| StreamEx (`one.util:streamex`) | 0.9.0 | compile |
| JSpecify (`org.jspecify:jspecify`) | 1.0.1 | compile |
| JUnit (`org.junit.jupiter:junit-jupiter` and the rest of JUnit's BOM) | 6.1.3 | test, or compile in a test library |
| OpenTest4J (`org.opentest4j:opentest4j`) | 1.3.0 | test, or compile in a test library |
| AssertJ (`org.assertj:assertj-core`) | 3.27.7 | test |
| Proptastic (`io.proptastic:proptastic`) | **From the next release:** 1.3.0 | test, for [property tests](#property-tests) |
| ArchUnit (`com.tngtech.archunit:archunit`, `archunit-junit5` and, from the next release, `archunit-junit5-api`) | **Since 0.1.9:** 1.5.1 | test, for [rules of your own](03-gates/architecture.md#adding-rules-of-your-own) |
| JMH (`org.openjdk.jmh:jmh-core`, and its annotation processor `jmh-generator-annprocess`) | **Since 0.1.10:** 1.37 | `jmh-core`: test, for [benchmarks](#benchmarks) (compile for benchmarks in main code); the processor goes on the compiler's processor path, not in your dependencies |
| Jackson (`com.fasterxml.jackson.core:jackson-databind` and, from the next release, `jackson-core`) | **Since 0.1.11:** 2.23.0 | compile |
| Maven's plugin API (`org.apache.maven:maven-plugin-api` and `maven-core`, from the next release `maven-model` and `maven-artifact`, and `org.apache.maven.plugin-tools:maven-plugin-annotations`) | **Since 0.1.11:** 3.10.1, and 3.16.0 for the annotations | provided, in a Maven plugin of your own; the parent also manages `maven-plugin-plugin` at 3.16.0, so name it without a version |
| Plexus Utils, Sisu's Plexus shim and `javax.inject` (`org.codehaus.plexus:plexus-utils`, `org.eclipse.sisu:org.eclipse.sisu.plexus`, `javax.inject:javax.inject`) | **From the next release:** 3.6.2, 1.1.2 and 1 | provided, in a Maven plugin of your own |
| SpotBugs's annotations (`com.github.spotbugs:spotbugs-annotations`) | **From the next release:** 4.10.5 | provided, to [leave a finding out](03-gates/spotbugs.md#a-finding-that-is-wrong) |
| HdrHistogram (`org.hdrhistogram:HdrHistogram`) | **Since 0.1.12:** 2.2.2 | test, or compile in a test library |

A test library, such as soliscode-test, ships test code to its users, so it uses JUnit and OpenTest4J at compile scope. **Since 0.1.12:** a test library with performance support uses HdrHistogram at compile scope too.

Each of these is a [managed version](09-glossary.md#managed-version): one version for every SolisCode library, changed in one place. A version of your own would split them apart.

### The SolisCode libraries

The parent does not manage the SolisCode libraries, since each is released on its own. Name each one you use with its version, as in the `soliscode-greeter` example above.

**Since 0.1.11:** one exception: `com.soliscode:soliscode-performance-api`, the performance gate's API, which the parent manages at the parent's own version. Don't name a version for it: in a module with a `.performance` file, a version of your own fails the build.

In a library with several modules, the root POM manages its own modules at `${project.version}`, in its `<dependencyManagement>`, and the modules name each other without versions.

### A library the parent does not manage

You can't use a third-party library until a release of the parent manages it. Don't add one with a version of your own. Ask for it to be managed instead: open an issue in [soliscode-parent](https://github.com/soliscode/soliscode-parent/issues) with the coordinates, the version, its licence, what you need it for and the alternatives. [Ground rules](07-ground-rules.md) lists what to put in it. The library reaches you in the parent's next [release](09-glossary.md#release).

## Tests

- **Unit test classes end in `Test`.** Surefire runs only the classes named `*Test`, and no others (since 0.1.19, integration tests end in `IT`: [below](#integration-tests)). A class named `GreeterTests` or `GreeterSpec` never runs.
- **A helper class does not end in `Test`.** Surefire would try to run it.
- **An abstract base class of tests starts with `Abstract`**, as in `AbstractGreeterTest`. JUnit runs no abstract class; the prefix tells a reader it is a base.
- **Test method names are plain camelCase**, with no underscores. Put the readable sentence in `@DisplayName`. [Checkstyle](03-gates/checkstyle.md) fails a name such as `greet_name_returnsGreeting`.

```java
@Test
@DisplayName("greet puts the name after Hello")
void greetReturnsGreeting() {
    assertThat(new Greeter().greet("Ada")).isEqualTo("Hello, Ada");
}
```

### Property tests

**From the next release:** the parent manages Proptastic, a library for property tests. An ordinary test checks one example. A property test states what must hold for every input, and the library tries many. Add the dependency, without a version:

```xml
<dependency>
  <groupId>io.proptastic</groupId>
  <artifactId>proptastic</artifactId>
  <scope>test</scope>
</dependency>
```

and write the property in an ordinary `@Test` method:

```java
@Test
void greetKeepsTheName() {
    forAll(strings()).check(name -> assertEquals("Hello, " + name, new Greeter().greet(name)));
}
```

`forAll` and `strings` are static imports from `io.proptastic.Proptastic`.

- **In a unit test**, a property tries about 100 inputs, or as many as you ask for with `.tries(250)`. They are the same inputs in every build, so a build doesn't fail one day and pass the next.
- **In an [integration test](#integration-tests)**, a class named `*IT`, the same happens before a merge. Before a release it tries ten times as many, chosen at random. Put your most important properties in such a class too, so that they meet new inputs.
- **When a property fails, pin the input it found** before you go on: add it to the test with `.example(...)`, after `forAll(...)`. It then runs first in every build. If you only fix the code, nothing checks that input again.

**Searching for a failing input (fuzzing).** For code that reads input from outside, such as a parser, a longer search is worth running before a release. Run the module's tests first, then the search, for as long as you like:

```bash
mvn -B -P soliscode-iterate verify
mvn -B -P soliscode-iterate,soliscode-fuzz proptastic:fuzz -Dproptastic.for=30m
```

It searches the properties in your unit tests. One that is only in an `*IT` class needs a merge build first.

In a library with several modules, add `-pl <module>` to the second command. If that module depends on another of yours, run `mvn -B -DskipTests install` before both commands, so that Maven can find it.

The two profiles go together: the build refuses `soliscode-fuzz` without `soliscode-iterate`. Pin what it finds before you run `mvn clean`, which deletes it.

### Integration tests

**Since 0.1.19:** the parent runs your integration tests too. Name the class `*IT`, in `src/test/java`; Failsafe runs it after the unit tests. A JUnit tag on the class or the method says when it runs:

| Tag | Quick build (`-P soliscode-iterate`) | Before a merge (`-P soliscode-merge`) | Before a release (`mvn -B verify`) | With `-P soliscode-on-demand` |
|-----|:---:|:---:|:---:|:---:|
| none | | yes | yes | yes |
| `@Tag("release")`, a slow test | | | yes | yes |
| `@Tag("on-demand")`, such as a soak test | | | | yes |

A tag on a unit test (`*Test`) changes nothing: unit tests run in every build. To run the on-demand ones, `mvn -B -P soliscode-on-demand verify`.

```bash
mvn -B -P soliscode-merge verify
```

```
…
[INFO] --- failsafe:3.6.1:integration-test (soliscode-integration-test) @ integration-test-categories ---
[INFO] Using configured provider org.apache.maven.surefire.junitplatform.JUnitPlatformProvider
…
[INFO] ---com.soliscode.it.UntaggedIT - 0.017 s
[INFO]    '-- [OK] writesItsMarker - 0.011 s
…
```

That is the merge build of the `integration-test-categories` child project, which has one test of each kind: only the untagged one ran.

- **They do not count for [coverage](03-gates/coverage.md).** Your unit tests must cover your code.
- **JVM options for them** go in the `soliscode.failsafe.argLine` property:

  ```xml
  <properties>
    <soliscode.failsafe.argLine>-Xmx512m --add-opens java.base/java.lang=ALL-UNNAMED</soliscode.failsafe.argLine>
  </properties>
  ```

  Never `@{argLine}`, `${argLine}` or JaCoCo's agent in Failsafe's configuration: they would count the integration tests for coverage, and the [gate guard](09-glossary.md#gate-guard) fails the build.
- **If you already run Failsafe yourself**, your executions run beside the parent's, so each test runs twice. Remove yours, or bind the parent's execution to `none` in that module while you move:

  ```xml
  <build>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-failsafe-plugin</artifactId>
        <executions>
          <execution>
            <id>soliscode-integration-test</id>
            <phase>none</phase>
          </execution>
        </executions>
      </plugin>
    </plugins>
  </build>
  ```

### Timing your build

**Since 0.1.19:** the shared Claude Code plugin's `maven_timings.py` reports how long each gate took. Run your build through it:

```bash
python3 -I ~/.claude/plugins/cache/soliscode-1-1-N/soliscode/1.1.N/scripts/maven_timings.py run -- mvn -B -P soliscode-merge verify
```

`1.1.N` is your parent's release, the plugin's pin, with its dots as dashes in the first directory (`soliscode-1-1-0/soliscode/1.1.0/` for 1.1.0, and likewise for a `0.1.N` release); on the [snapshot](09-glossary.md#snapshot) the plugin is under `soliscode-main/soliscode/<commit>/` instead. The tool adds two properties to the build that put a timestamp on each line of its log, prints the build's output as it runs, and at the end prints a table of each gate's time and each module's, and writes it to a temporary file it names. Or ask Claude to time your verify.

If your library's own script runs the build (a `scripts/verify.sh`, say), put the two properties in `.mvn/maven.config` instead, one per line, and run the tool's `report` on the log the script writes, with the category, `pre-merge` or `pre-release`:

```text
-Dorg.slf4j.simpleLogger.showDateTime=true
-Dorg.slf4j.simpleLogger.dateTimeFormat=yyyy-MM-dd-HH:mm:ss.SSSXXX
```

```bash
python3 -I ~/.claude/plugins/cache/soliscode-1-1-N/soliscode/1.1.N/scripts/maven_timings.py report <log file> --category pre-merge
```

[categories.md](../design/reference/categories.md#5-the-timing-report) has the detail.

### Extra JVM flags for your tests

Put them in the `argLine` property:

```xml
<properties>
  <argLine>--add-opens java.base/java.lang=ALL-UNNAMED</argLine>
</properties>
```

or, in Surefire's own configuration, after `@{argLine}`:

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-surefire-plugin</artifactId>
  <configuration>
    <argLine>@{argLine} --add-opens java.base/java.lang=ALL-UNNAMED</argLine>
  </configuration>
</plugin>
```

Never as a plain `<argLine>` in Surefire's configuration. JaCoCo measures coverage with an agent that it adds to `argLine`:

```
[INFO] --- jacoco:0.8.16:prepare-agent (default-prepare-agent) @ soliscode-greeter ---
[INFO] argLine set to -javaagent:…/org.jacoco.agent-0.8.16-runtime.jar=destfile=…/target/jacoco.exec
```

A plain `<argLine>` replaces the agent. Since 0.1.4 the build refuses one (below). On 0.1.3 and earlier the tests run, but JaCoCo records nothing, and the coverage check passes without checking. The trial library, on 0.1.2, with `<argLine>--add-opens java.base/java.lang=ALL-UNNAMED</argLine>` in Surefire's configuration:

```
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
…
[INFO] --- jacoco:0.8.16:report (report) @ soliscode-greeter ---
[INFO] Skipping JaCoCo execution due to missing execution data file.
[INFO] 
[INFO] --- jacoco:0.8.16:check (check) @ soliscode-greeter ---
[INFO] Skipping JaCoCo execution due to missing execution data file:…/target/jacoco.exec
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
```

With `@{argLine}` in front, the same build ends with `All coverage checks have been met.`

**Since 0.1.4:** the build refuses a plain `<argLine>` in Surefire's configuration at `validate`, before the tests run ([Troubleshooting](06-troubleshooting.md#a-gate-was-changed-by-your-pom)).

## Benchmarks

**Since 0.1.10:** the parent manages [JMH](https://github.com/openjdk/jmh), the OpenJDK benchmark harness, and gives you a command that runs your benchmarks. A library on 0.1.9 or earlier has neither.

**Since 0.1.11:** to gate your benchmarks against limits and a baseline, see [Performance](03-gates/performance.md).

A benchmark measures how fast your code is. You write it in `src/test/java`, beside your tests, and run it when you want numbers. The build never runs it: `mvn verify` checks the benchmark's code with Checkstyle, and leaves the measuring to you.

### Writing one

1. Add JMH to the module's dependencies, at test scope, without a version:

   ```xml
   <dependency>
     <groupId>org.openjdk.jmh</groupId>
     <artifactId>jmh-core</artifactId>
     <scope>test</scope>
   </dependency>
   ```

2. Turn on JMH's annotation processor for the test sources. It writes the code that runs each benchmark. Put it in the compiler's `default-testCompile` execution, again without a version:

   ```xml
   <build>
     <plugins>
       <plugin>
         <groupId>org.apache.maven.plugins</groupId>
         <artifactId>maven-compiler-plugin</artifactId>
         <executions>
           <execution>
             <id>default-testCompile</id>
             <configuration>
               <annotationProcessorPaths>
                 <path>
                   <groupId>org.openjdk.jmh</groupId>
                   <artifactId>jmh-generator-annprocess</artifactId>
                 </path>
               </annotationProcessorPaths>
             </configuration>
           </execution>
         </executions>
       </plugin>
     </plugins>
   </build>
   ```

   Keep it in that execution. At plugin level it would reach the main compile too, which the parent sets up for [ErrorProne](03-gates/errorprone-nullaway.md).

3. Write the benchmark. Don't end its name in `Test`: Surefire would hand it to JUnit as a test class. The sample uses the parent's test package; use your own.

   ```java
   package com.soliscode.it;

   import org.openjdk.jmh.annotations.Benchmark;
   import org.openjdk.jmh.annotations.Scope;
   import org.openjdk.jmh.annotations.State;

   /// Measures building a greeting.
   @State(Scope.Benchmark)
   public class GreeterBenchmark {

       /// The greeter measured.
       private final Greeter greeter = new Greeter();

       /// Builds one greeting.
       ///
       /// @return the greeting
       @Benchmark
       public String greet() {
           return greeter.greet("Ada");
       }
   }
   ```

[Checkstyle](03-gates/checkstyle.md) checks the benchmark as it checks your tests, and the [licence gate](03-gates/licences.md) checks JMH, which passes. The other gates read main code only, and the classes JMH generates are not checked.

### Running it

From the module's root:

```bash
mvn -B test-compile exec:exec@soliscode-benchmark
```

That compiles the tests, then runs JMH in a Java process of its own, on the module's test class path. `test-compile` runs the gates that come before it (Checkstyle, the enforcer, the licence gate, ErrorProne on the main code), so a finding there stops the run before JMH starts. With no options, JMH runs every benchmark in the module with its own settings, which takes minutes for each. Give JMH its options in `jmh.args`. For a quick check of one benchmark (fail if a benchmark throws, one fork, no warmup, one short measurement):

```bash
mvn -B test-compile exec:exec@soliscode-benchmark -Djmh.args='-foe true -f 1 -wi 0 -i 1 -r 100ms GreeterBenchmark'
```

From the `benchmark-test-sources` [child project](09-glossary.md#child-project), which runs that command:

```
[INFO] --- exec:3.7.0:exec (soliscode-benchmark) @ benchmark-test-sources ---
…
# JMH version: 1.37
# VM version: JDK 25.0.5.0.3, OpenJDK 64-Bit Server VM, 25.0.5.0.3
# VM invoker: …/bin/java
# VM options: <none>
…
# Warmup: <none>
# Measurement: 1 iterations, 100 ms each
…
# Benchmark: com.soliscode.it.GreeterBenchmark.greet
…
# Fork: 1 of 1
…
Iteration   1: 94417199.270 ops/s
…
# Run complete. Total time: 00:00:00
…
Benchmark                Mode  Cnt         Score   Error  Units
GreeterBenchmark.greet  thrpt       94417199.270          ops/s
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
```

`# VM options: <none>` shows that the benchmark runs without the coverage agent, which would slow it down. `-Djmh.args=-h` lists JMH's options. Before the numbers, JMH 1.37 prints a warning from Java 25 that it uses `sun.misc.Unsafe`; it does no harm.

In a library with several modules, install the others first, then name the module with the benchmarks. Without `-pl`, the command runs in every module and fails in one without JMH. Don't add `-am`: the command would then run in those modules too, and fail:

```bash
mvn -B -DskipTests install
mvn -B -pl <module> test-compile exec:exec@soliscode-benchmark
```

`-DskipTests` is fine here: this install is not your full verify.

## The site

```bash
mvn -B site
```

```
[INFO] Generating "Documentation" report        --- maven-javadoc-plugin:3.12.0:javadoc
[INFO] Generating "Surefire" report             --- maven-surefire-report-plugin:3.6.1:report
[INFO] Generating "Source Xref" report          --- maven-jxr-plugin:3.6.0:aggregate
[INFO] Generating "Checkstyle" report           --- maven-checkstyle-plugin:3.6.0:checkstyle
…
[INFO] Generating "JaCoCo Aggregate" report     --- jacoco-maven-plugin:0.8.16:report-aggregate
…
[INFO] Generating "Dependencies" report         --- maven-project-info-reports-plugin:3.9.0:dependencies
…
[INFO] BUILD SUCCESS
```

This was built on 0.1.2. Since 0.1.4, the `JaCoCo Aggregate` line is a `JaCoCo` one, as in the sample further down.

The site is in `target/site/en/`; open `target/site/en/index.html`. Its reports:

| Report | What it shows |
|--------|---------------|
| Documentation | The Javadoc, with the SolisCode stylesheet |
| Surefire | Each test and its result |
| Source Xref | The source, as linked HTML |
| Checkstyle | Every Checkstyle finding, by file |
| JaCoCo | The module's own coverage. On 0.1.3 and earlier, "JaCoCo Aggregate", which is empty: see below |
| Dependencies, Licenses and the other project reports | What Maven knows about the project |

`mvn -B site` compiles and runs the tests itself, so it needs no build first.

The site has a "JaCoCo" report, in `target/site/en/jacoco/index.html`. It shows the module's own classes, with the same line counts as the report `mvn -B verify` writes and the [coverage gate](03-gates/coverage.md) checks. Since `mvn -B site` runs the tests, the report has data after `mvn -B clean site` too. The parent's `passing` [child project](09-glossary.md#child-project), a library with one module, built with `mvn -B verify site` before 0.1.4 was released:

```
[INFO] Generating "Checkstyle" report           --- maven-checkstyle-plugin:3.6.0:checkstyle
…
[INFO] Generating "JaCoCo" report               --- jacoco-maven-plugin:0.8.16:report
[INFO] Loading execution data file …/target/jacoco.exec
[INFO] Analyzed bundle 'passing' with 1 classes
```

You add nothing for it.

**On 0.1.3 and earlier, coverage is not in the site.** The site's "JaCoCo Aggregate" report lists no classes, in the trial library and in the parent's own `passing` library alike; in a module that depends on another of your modules, it shows only that other module's classes, with both modules' tests counted, which is neither module's coverage. The coverage report to read is the one `mvn -B verify` writes, `target/site/jacoco/index.html`, beside the site rather than in it. `mvn -B clean site` does not write it.

**In a library with several modules**, run `mvn -B site` from the root. It works from clean; unlike `mvn -B validate`, it does not trip over one module needing another's jar ([Troubleshooting](06-troubleshooting.md#mvn-validate-cannot-resolve-a-sibling-module)). Each module gets a site of its own, in `<module>/target/site/en/`. The root's site, in `target/site/en/`, has the Javadoc, the Surefire report, the source cross-reference and the Checkstyle report of every module together, and a list of the modules:

```
[INFO] Generating "Documentation" report        --- maven-javadoc-plugin:3.12.0:aggregate
[INFO] Generating "Surefire" report             --- maven-surefire-report-plugin:3.6.1:report
[INFO] Generating "Source Xref" report          --- maven-jxr-plugin:3.6.0:aggregate
[INFO] Generating "Checkstyle" report           --- maven-checkstyle-plugin:3.6.0:checkstyle-aggregate
…
[INFO] Generating "Project Modules" report      --- maven-project-info-reports-plugin:3.9.0:modules
…
[INFO] soliscode-greetings ................................ SUCCESS [ 11.181 s]
[INFO] greetings-core ..................................... SUCCESS [  6.025 s]
[INFO] greetings-app ...................................... SUCCESS [  6.822 s]
```

Each module with main code and tests has a "JaCoCo" report in its site, with that module's coverage alone: the classes in the module, counted by the module's own tests. A test in another module that runs them does not count, just as in the coverage gate. The root's site has no coverage report: the root has no code, and the parent makes no report of the whole library, since coverage per module is what the gate checks. The parent's `multi-module-site` [child project](09-glossary.md#child-project), a library with two modules, built with `mvn -B clean site` before 0.1.4 was released, at its root and in its module `core`:

```
[INFO] Skipping JaCoCo execution due to missing execution data file.
[INFO] Skipping org.jacoco:jacoco-maven-plugin:0.8.16:report report
…
[INFO] Building multi-module-site-core 1                                  [2/3]
…
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
…
[INFO] Generating "JaCoCo" report               --- jacoco-maven-plugin:0.8.16:report
[INFO] Loading execution data file …/core/target/jacoco.exec
[INFO] Analyzed bundle 'multi-module-site-core' with 1 classes
```

The site is not a gate: the gates run in `mvn -B verify`. One known fault: the breadcrumb at the top of each page links to the parent's site at a path that does not exist.

### Publishing your Javadoc

**Since 0.1.14:** you can publish each release's Javadoc to your project's Pages site, at `<your site>/<version>/` and `<your site>/latest/`, so that your README and your user guide can link to it. Nothing requires it.

**Since 1.1.0:** the site is on GitHub Pages, at `https://soliscode.github.io/<your project>/`, published by a GitHub Actions workflow, `.github/workflows/pages.yml`, in place of GitLab Pages, `.gitlab-ci.yml` and the runner on your Mac. A library on 0.1.19 or earlier has the GitLab files, and gets these when it moves its `<parent>` and asks Claude to update its documentation ([Moving to a new release](05-new-release.md#your-documentation-templates)).

On 0.1.19 and earlier, the script publishes to GitLab Pages, as [that release's guide](https://github.com/soliscode/soliscode-parent/blob/v0.1.19/docs/guide/04-everyday-work.md#publishing-your-javadoc) says. The rest of this section describes the GitHub one. After your move to 1.1.0 and its GitHub files, publish once, to fill your new site.

The script needs `gh`, installed and logged in (`gh auth login`), and `zip`, `curl` and `python3` on your `PATH`.

`scripts/publish-javadoc.sh <version>` builds the release's site on your machine, from its tag, and stores its Javadoc as an asset of the tag's GitHub release, `javadoc-<version>.zip`. Then it starts your project's one workflow, which only copies the stored versions into the Pages site: nothing is built in CI, and no gate runs there. The workflow runs on GitHub's own runners, free for a public repository; nothing runs on your Mac but the script.

1. Ask Claude to set up publishing. The `soliscode:docs` skill copies the script, the workflow file and the file its job runs, `scripts/pages-site.sh`, from the parent ([Claude Code](10-claude-code.md)).
2. Once, with the owner's approval, turn Pages on with GitHub Actions as its source: in your repository's Settings > Pages, Source: GitHub Actions, or `gh api -X POST repos/soliscode/<your project>/pages -f build_type=workflow` ([the settings](../design/reference/github.md#26-what-a-project-sets-up-once)). Nothing else: no runner, no token.
3. Check what your project's settings allow. This changes nothing:

   ```bash
   scripts/publish-javadoc.sh --check <version>
   ```

   It refuses a repository that is not public, since GitHub's free plan serves Pages only for public ones, and Pages built from a branch rather than by the workflow.

4. After each release, publish its Javadoc. The workflow runs on your project's default branch, the one GitHub names in your repository's settings, such as `main` or `master`, and reads `.github/workflows/pages.yml` from there, so push that branch first if your release did not.

   ```bash
   scripts/publish-javadoc.sh <version>
   ```

**Since 0.1.15:** the script's build runs none of your tests, since your release ran them all: `mvn -B -Drevision=<version> -DskipTests -Dmaven.test.skip.exec=true package site`. That includes a suite whose POM sets `skipTests` from a property of its own, and the tests the site's Surefire report would otherwise run again. A flaky test cannot fail a publish. The one exception: in a module with main code whose own Surefire configuration sets `skipTests` (to something false), the [architecture gate](03-gates/architecture.md)'s rules still run; they are quick, and passed at your release. A test runner of your own that is not Surefire and runs at or before `package` still runs: bind it after `package` ([the design](../design/reference/documentation.md#32-scriptspublish-javadocsh)).

**Since 0.1.17** (the workflow, **since 1.1.0**): the script reads your Pages site before it starts the workflow, to note which deployment it is replacing, and again after, to check that the new Javadoc is served. Each read gives up after 30 seconds, naming the address, instead of leaving the script waiting on a server that stalls, and the wait for the new deployment gives up after two minutes in all. A site that answers the first read with an error, such as a 503, fails the publish too, before any workflow starts. In each case the release stands; run the script again later.

**Since 0.1.17:** you choose what your published Javadoc leaves out, such as generated code and your test-support or benchmark modules, which a reader of your API has no use for and which can make the site too large for Pages (1 GB a deployment, every version included). Set two properties in your root `pom.xml`:

```xml
<properties>
  <!-- Two entries: the package itself, then .* for its subpackages (a trailing .* alone leaves the package itself in) -->
  <soliscode.javadoc.site.excludePackageNames>com.example.*.artiogen:com.example.*.artiogen.*</soliscode.javadoc.site.excludePackageNames>
  <!-- Modules by artifactId, left out of the aggregate Javadoc the script publishes -->
  <soliscode.javadoc.site.skippedModules>example-test-support,example-perf-tests</soliscode.javadoc.site.skippedModules>
</properties>
```

Only your site's Javadoc reads them. The [Javadoc gate](03-gates/javadoc.md) still checks every package it checked before, the ones you leave out of the site included. To see what the script would publish, run its build from clean, as the script does in a fresh worktree, `mvn -B -DskipTests -Dmaven.test.skip.exec=true clean package site`, and look in `target/site/en/apidocs/`: without `clean`, pages from an earlier build stay there. [The design](../design/reference/documentation.md#37-what-a-child-leaves-out-of-the-published-javadoc) has the exact rules for the names.

The script refuses to publish your Javadoc more widely than your code: on GitHub, the site is public, so the repository must be public too ([the design](../design/reference/github.md#23-scriptspublish-javadocsh)).

#### How many versions your site keeps, and its size

**Since 0.1.19:** your site keeps your newest three releases, not every one. Pages refuses a site over 1 GB, and each publish redeploys the whole site, with every version on it, so a site that kept them all would stop publishing after enough releases. Older versions stay stored (**since 1.1.0**, on their GitHub releases): nothing is deleted, and raising the number brings them back at your next publish. A link to an older version's address, `…/<version>/`, stops working once it leaves the site; links through `latest/` keep working. Bookmark `latest/` itself, not the address it sends you on to.

To keep another number (a whole number from 1 to 10,000), set it in your root `pom.xml`'s own `<properties>` (not a profile's, which the script refuses):

```xml
<properties>
  <!-- How many of the newest releases the published Javadoc site keeps; 3 if unset -->
  <soliscode.javadoc.site.versions>5</soliscode.javadoc.site.versions>
</properties>
```

The script reads it from your working copy each time it runs, so a change takes effect at your next publish, without a release: run `scripts/publish-javadoc.sh <your newest version>` again, which builds nothing for a version stored already and redeploys. `--check` prints it: `site versions: 5 (soliscode.javadoc.site.versions in pom.xml)`, or `site versions: 3 (the default)`.

`latest/` is not a second copy of the newest version, which would make your site one version larger. **Since 1.1.0:** every page under `latest/`, such as `latest/allclasses-index.html`, is a small page that sends you on to the newest release's same page, and keeps the part of a link after `#`, such as a method's anchor.

`pages-site.sh`, the file the workflow's job runs, measures your site before it is deployed, and `publish-javadoc.sh` prints the job's lines, the site's size among them. Above 80% of the cap it warns. Over it, the job refuses the site, nothing is deployed, your previous site stays, and `publish-javadoc.sh` says what to change:
- a smaller `soliscode.javadoc.site.versions`, where a site of your newest release alone would fit, and more than one version was deployed;
- or more left out of your Javadoc, with the two properties above. That shrinks your site from your next release on, as older versions leave it.

A stored version is never rebuilt, and deleting one does not shrink it: the next publish of that version rebuilds it from its own tag, with that tag's `pom.xml`.

Commit and push `.github/workflows/pages.yml` and `scripts/pages-site.sh` together, to your default branch, before you publish: the workflow runs the script from there, and fails without it. **From the next release:** commit `scripts/publish-javadoc.sh` with them too: the workflow uses its code to find which versions are stored on your GitHub releases.

#### Two people publishing at the same time

**From the next release:** two people can publish different versions at the same time. Each run of the workflow reads which versions are stored when its turn comes, so your site ends with the newest ones, and `latest/` at the newest, in whatever order the runs go. The second script waits for the first one's run, and may report that the site it checked is the other publish's: that is a success. If a publish fails, run it again: until then, your site stays as the last successful run left it. If the script says its run was cancelled, and nobody cancelled it, a third publish took its place in the queue: run the script again to check your site.

On 1.1.0, publish from one place at a time. The script refuses while another run is queued or in progress: wait for it to finish, then run the script again. Two started at the same moment can still leave the site without the newest version; running the script again puts it right.

## Deploying to Maven Central

**Since 1.1.0:** your library can deploy its releases to [Maven Central](09-glossary.md#maven-central) itself, by hand, with the parent's profile `soliscode-publish`. Nothing requires it: until you deploy, your releases stay in the local repositories where they are installed, as before.

What you need, once:
1. Your own `<url>` and `<scm>` in the root POM ([Getting started](02-getting-started.md#7-your-own-url-and-scm)). Central refuses a POM without them, and a POM on Central can never be changed.
2. An account on the Central Portal, <https://central.sonatype.com>, that may deploy under your `groupId`'s namespace. `com.soliscode` is verified there; ask the parent's maintainer about deploying under it.
3. A GPG key to sign with, `gpg` on your `PATH`, and the key's public half on a key server Central reads, such as `keys.openpgp.org` or `keyserver.ubuntu.com`.
4. In your Maven settings: a server with the id `central`, holding the user token the Portal gives you, and an active profile that sets the property `env.GPG_KEY_ID` to your key's fingerprint. The parent names only those two; it reads nothing else of your settings. They hold credentials, so never paste them into a task, a chat or a commit, and don't ask Claude to read or change them. Sonatype's documentation says how to [generate the Portal's user token](https://central.sonatype.org/publish/generate-portal-token/) and how to [publish with Maven](https://central.sonatype.org/publish/publish-portal-maven/).
5. `gpg` able to sign without a prompt, since the build runs in batch and signs with `--pinentry-mode loopback`. Either cache the passphrase in `gpg-agent` just before the deploy (`echo test | gpg -u <your key> --clearsign > /dev/null`), or give it to the build in `MAVEN_GPG_PASSPHRASE`, which the signing plugin reads. On a Mac, keep it in the Keychain once (`security add-generic-password -a "$USER" -s maven-gpg-passphrase -w`) and put `MAVEN_GPG_PASSPHRASE="$(security find-generic-password -s maven-gpg-passphrase -w)"` before the deploy command, so it is never typed or saved in your shell's history.

**A module that is not for users**, such as a test-support or benchmark module, stays off Central with the upload plugin's `skipPublishing`, in that module's own POM:

```xml
<build>
  <pluginManagement>
    <plugins>
      <plugin>
        <groupId>org.sonatype.central</groupId>
        <artifactId>central-publishing-maven-plugin</artifactId>
        <configuration>
          <skipPublishing>true</skipPublishing>
        </configuration>
      </plugin>
    </plugins>
  </pluginManagement>
</build>
```

The profile's guard allows it: it fixes only `autoPublish`, `waitForPublishCompletion` and `waitUntil`. The parent's own `soliscode-performance-fixtures` is kept off Central this way.

For each release, after your release script has made it and you have pushed its tag, deploy it from a clean checkout of the tag, with the release's version if your POM's version is `${revision}`:

```bash
git checkout v<version>
mvn -B -Drevision=<version> -P soliscode-publish clean deploy
git switch -
```

The last line takes you back to the branch you were on.

1. The build runs every gate first, as `mvn -B verify` does. A lighter [category](09-glossary.md#category) refuses a deploy: `-P soliscode-merge` or `-P soliscode-iterate` fails at `install`, before anything is uploaded.
2. It adds a sources jar and a Javadoc jar to each module's jar. The Javadoc jar is what the [Javadoc gate](03-gates/javadoc.md) wrote and checked, so it holds every package the gate documents, those you leave out of your published site included.
3. **From the next release:** it adds one more file, to the root project: `<artifactId>-<version>-cyclonedx.json`, a software bill of materials (SBOM). It lists every library yours brings to its users, with versions and licences, in the CycloneDX format, so that they can check for a known vulnerability. Build the whole library: a deploy with `-pl` or `-rf` has no such file.
4. It signs each file, then uploads them all to the Portal as one deployment, named `<your groupId> <version>`, and stops once the Portal has validated it. If the Portal refuses it, the build fails with the Portal's reasons. Nothing is public yet.
5. Open <https://central.sonatype.com/publishing/deployments>, check the deployment (each module, its POM, the signatures, and no module you meant to keep off Central), and click **Publish**, or **Drop**. Published, it reaches Central within about 30 minutes, for good: it can never be changed or deleted. Dropped, nothing is published, and you can deploy the version again once you have fixed what was wrong.

Deploy only with your library's owner's go-ahead, each time, and only once every SolisCode library yours depends on outside `test` scope is on Central at the version you name: otherwise a user of yours cannot resolve it.

A deploy of a release version always stops at the Portal: nothing publishes by itself. A `-SNAPSHOT` version does not: the plugin sends it straight to Central's snapshot repository, public at once if snapshots are turned on for your namespace, so always name the version with `-Drevision=<version>`. The parent fixes the upload's `autoPublish`, `waitForPublishCompletion` and `waitUntil`, so `-DautoPublish=true` changes nothing, and the profile's guard, `soliscode-guard-publish`, fails a build whose POM sets one of them for `central-publishing-maven-plugin`, or declares an execution of that plugin of its own. **From the next release:** it also refuses `-Dcyclonedx.skip`, `-Dmaven.deploy.skip`, `-DskipPublishing` and `-DskipNexusStagingDeployMojo`, which would leave out the SBOM, or a module from it. The profile adds no gate and changes none ([build-and-test.md, "Deploying to Maven Central"](../design/reference/build-and-test.md#deploying-to-maven-central)).

## Your library's documentation

**Since 0.1.14:** the parent has documentation templates your library can use: a README, a `CONTRIBUTING.md`, a user guide under `docs/user-guide/` and a developer guide under `docs/developer-guide/`. Most of what is the same for every SolisCode library is written in, and you fill in what is your library's own. Ask Claude for your documentation from the templates, and the `soliscode:docs` skill copies and fills them; a page you already have, such as your README, is merged into its template, not replaced. Your `docs/design/` stays as it is. Using the templates is optional, and no gate checks your documentation. [`doc-templates/USAGE.md`](../../doc-templates/USAGE.md) explains the templates.

## See also

- [The gates](03-gates/README.md)
- [Troubleshooting](06-troubleshooting.md)
- [Ground rules and asking for changes](07-ground-rules.md)
- [build-and-test.md, Tests in a child](../design/reference/build-and-test.md#tests-in-a-child)
- [maven-central.md](../design/reference/maven-central.md): how the parent's releases, and the profile `soliscode-publish`, reach Maven Central
- [dependency-management.md, What the parent manages](../design/reference/dependency-management.md#what-the-parent-manages)
