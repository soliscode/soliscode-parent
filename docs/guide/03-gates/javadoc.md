# Javadoc

This page helps you fix a build that failed on the Javadoc gate: missing or broken documentation comments.

## What it checks

The gate runs the `javadoc` tool on your main sources with every `doclint` check on, and fails the build on any doclint warning or error. In practice:

- every public and protected class, constructor, method and field has a documentation comment, a public class's default constructor included;
- each comment is well formed: an `@param` for each parameter, an `@return` for a method that returns something, `@throws` for what it declares, valid HTML, and links that resolve.

Both comment styles count: classic `/** … */` comments and Markdown `///` comments. Besides the standard tags, the gate knows `@apiNote`, `@implSpec`, `@implNote` and `@complexity`.

A library is read through its documentation. A missing comment is a gap in the library, and the gate finds it while the author still knows what to write.

It runs at `verify`, after the tests and the jar, in each module with main sources. Test code is not checked.

## What a failure looks like

From a library with a protected method that has no comment (the `javadoc-finding` [child project](../09-glossary.md#child-project)):

```java
    protected String greet(final String name) {
        return "Hello, " + name;
    }
```

```text
[INFO] --- javadoc:3.12.0:javadoc-no-fork (javadoc) @ javadoc-finding ---
[WARNING] Javadoc Warnings
[WARNING] …/src/main/java/com/soliscode/it/Greeter.java:16: warning: no comment
[WARNING] protected String greet(final String name) {
[WARNING] ^
[WARNING] 1 warning
[INFO] ------------------------------------------------------------------------
[INFO] BUILD FAILURE
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-javadoc-plugin:3.12.0:javadoc-no-fork (javadoc) on project javadoc-finding: An error has occurred in Javadoc report generation: Project contains Javadoc Warnings -> [Help 1]
```

Each finding names the file and line, as `<file>:<line>: warning:` or `<file>:<line>: error:`. A missing comment is a warning, and the build fails with `Project contains Javadoc Warnings`, however many there are. Some checks, such as a broken link or bad HTML, report an error instead; the build then fails with `An error has occurred in Javadoc report generation` followed by the `error:` line. Either way, fix every finding the log lists.

## How to fix it

Add the comment. In Markdown style, as the SolisCode libraries write them:

```java
    /// Returns the greeting for a name.
    ///
    /// @param name the name to greet
    /// @return the greeting
    protected String greet(final String name) {
        return "Hello, " + name;
    }
```

The usual findings, by what doclint checks (the missing comment is captured above, the default constructor in Getting started):

| What is wrong | Reported as | Fix |
|---------------|-------------|-----|
| A public or protected member with no comment | warning | Write a comment on it, or make it private or package-private if it is not part of the API |
| A public class with no constructor written out: its default constructor has no comment | warning: `use of default constructor, which does not provide a comment` ([Getting started](../02-getting-started.md#code-that-passes-the-gates)) | Write the constructor, with a comment, as every child project does (`/// Creates a greeter.`) |
| A parameter with no `@param` | warning | Add `@param <name> <what it is>` |
| A method that returns a value, with no `@return` | warning | Add `@return <what it returns>` |
| A link to a name that does not resolve, in `{@link …}` or Markdown `[…]` | error | Fix the name, or import the type it names |
| Bad HTML in a classic comment, such as an unclosed tag or a bare `<` | error | Close the tag, or write `&lt;`; in a `///` comment, put the text in a code span, `` `a < b` `` |

A class needs a comment of its own, as a member does. A package comment is optional: a package with no `package-info.java` passes. A `package-info.java` with no comment fails:

```text
[WARNING] Javadoc Warnings
[WARNING] …/src/main/java/com/example/greeting/package-info.java:1: warning: no comment
[WARNING] package com.example.greeting;
[WARNING] ^
[WARNING] 1 warning
```

That is the guide's trial library, printed without the copyright header; with the header, the line is 6.

The SolisCode libraries each have a `package-info.java`, with a comment.

## JMH benchmarks

**Since 0.1.5:** the gate leaves out the classes JMH generates. A library on 0.1.4 or earlier with JMH benchmarks in its main code fails the gate on them.

If a module has [JMH](https://github.com/openjdk/jmh) benchmarks in `src/main/java`, JMH's annotation processor writes classes for each benchmark into a `jmh_generated` subpackage of the benchmark's package, under `target/generated-sources/annotations`. The compiler adds that directory to the module's sources, so the gate reads those classes, and they have no documentation comments. On 0.1.4, from a library with one benchmark (the `javadoc-generated` [child project](../09-glossary.md#child-project), built before the change):

```text
[INFO] --- javadoc:3.12.0:javadoc-no-fork (soliscode-javadoc) @ javadoc-generated ---
[WARNING] Javadoc Warnings
[WARNING] …/target/generated-sources/annotations/com/soliscode/it/jmh_generated/GreetingBenchmark_greet_jmhTest.java:36: warning: no comment
[WARNING] public final class GreetingBenchmark_greet_jmhTest {
[WARNING] ^
[WARNING] …/target/generated-sources/annotations/com/soliscode/it/jmh_generated/GreetingBenchmark_greet_jmhTest.java:36: warning: use of default constructor, which does not provide a comment
[WARNING] public final class GreetingBenchmark_greet_jmhTest {
[WARNING] ^
…
```

Since 0.1.5, the gate neither documents nor checks any file in a `jmh_generated` directory. Your benchmark classes, and the rest of your code, are checked as before. Don't name a package of your own `jmh_generated`: the gate would skip it too. A benchmark with an undocumented method still fails (the `javadoc-generated-finding` project):

```text
[INFO] --- javadoc:3.12.0:javadoc-no-fork (soliscode-javadoc) @ javadoc-generated-finding ---
[WARNING] Javadoc Warnings
[WARNING] …/src/main/java/com/soliscode/it/GreetingBenchmark.java:33: warning: no comment
[WARNING] public String farewell() {
[WARNING] ^
[WARNING] 1 warning
```

JMH's processor goes in `default-compile`, appended to ErrorProne's, as [Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself) shows for any annotation processor. For the Javadoc gate you add nothing else: your code can still use a generated class, and Javadoc resolves it. If your library turned doclint off for JMH's classes itself, for example with `-Xdoclint/package:-com.example.bench.jmh_generated` in `additionalOptions`, remove that setting: in the gate's execution the gate guard refuses it, and at plugin level the parent's own options replace it.

**Since 0.1.10:** the parent manages JMH's version. Name `jmh-core` and the processor's path (`org.openjdk.jmh:jmh-generator-annprocess`) without a `<version>`, and remove a `jmh.version` property of your own: it would replace the parent's, so you would not get the managed version. Benchmarks can live in `src/test/java` instead, kept out of your main code ([Benchmarks](../04-everyday-work.md#benchmarks)).

JMH's generated classes are compiled into the module, but since 0.1.6 the coverage gate leaves them out ([Generated code is not counted](coverage.md#generated-code-is-not-counted)). On 0.1.5 and earlier they count, and no test runs them.

Other generated code, such as message codecs that a plugin like build-helper adds as a source root, is still checked. If a generator writes classes with no comments, ask for a change in the parent ([Ground rules](../07-ground-rules.md#asking-for-a-change)).

## A module named in its jar's manifest

**Since 0.1.18:** a module with no `module-info.java` is documented on the class path, even if its jar names a module with `Automatic-Module-Name`. A library on 0.1.17 or earlier that adds the manifest entry can fail the gate on `{@inheritDoc}`.

A library can give its module a name before it writes a `module-info.java`, by adding an `Automatic-Module-Name` to its jar's manifest, in the module's `<build><plugins>`:

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-jar-plugin</artifactId>
  <configuration>
    <archive>
      <manifestEntries>
        <Automatic-Module-Name>com.example.squares</Automatic-Module-Name>
      </manifestEntries>
    </archive>
  </configuration>
</plugin>
```

The Javadoc plugin reads that name from the jar the build has just made, and on 0.1.17 and earlier it then documents the module as a module. It puts the module's dependencies inside the module instead of beside it, so `javadoc` does not find the method that a method overrides when its supertype is in a dependency, and every `{@inheritDoc}` on such a method is a warning, which fails the build. On 0.1.17, from a library whose `Square` overrides the methods of a `Shape` interface in another of its modules (the `shapes` and `squares` modules of the `javadoc-automatic-module` [child project](../09-glossary.md#child-project), built on that release):

```text
[INFO] --- javadoc:3.12.0:javadoc-no-fork (soliscode-javadoc) @ javadoc-automatic-module-squares ---
[WARNING] Javadoc Warnings
[WARNING] …/squares/src/main/java/com/soliscode/it/squares/Square.java:28: warning: @inheritDoc used but copy() does not override or implement any method.
[WARNING] public Square copy() {
[WARNING] ^
[WARNING] …/squares/src/main/java/com/soliscode/it/squares/Square.java:34: warning: @inheritDoc used but name() does not override or implement any method.
[WARNING] public String name() {
[WARNING] ^
…
[WARNING] 11 warnings
```

javadoc repeats each warning, so a large count can come from a few methods: here, eleven from three.

Since 0.1.18, these warnings go away, in the build and in your site's Javadoc, the published one included: you add nothing. A module with a `module-info.java` is still documented as a module by the gate and in its own site report (on 0.1.17, such a module fails Checkstyle first: see [module-info.java](checkstyle.md#module-infojava)). The published Javadoc, which covers the whole library, documents every module on the class path, with no module pages. Every other check is the same: a missing comment in a module documented on the class path still fails the build (the `javadoc-automatic-module-finding` project).

On 0.1.17 and earlier, leave `Automatic-Module-Name` out of the jar's manifest until you move to 0.1.18: without it the module is documented on the class path, and the same comments pass. Don't set the Javadoc plugin's `legacyMode` yourself: it is a setting of a gate's plugin ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)), and the parent sets it since 0.1.18. Since then, the [gate guard](../09-glossary.md#gate-guard) fails a build that sets its own in the gate's execution.

## What you cannot switch off

The parent fixes the gate's skip switch and the level of members it reads (`public` and `protected`), so `-Dmaven.javadoc.skip=true`, or `show` set to `public`, changes nothing: the `javadoc-finding` project sets both and still fails. Excluding packages from it is on the list of what never to do, and the build refuses it (below); on 0.1.3 and earlier it narrowed the gate ([Ground rules](../07-ground-rules.md)).

**Since 0.1.4:** the [gate guard](../09-glossary.md#gate-guard) fails the build on excluded packages, and on a Javadoc version or setting of your library's own that changes what the gate checks, such as `-Xdoclint:none` ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)). The gate's execution is now called `soliscode-javadoc` (`javadoc` on 0.1.3 and earlier).

**Since 1.1.0:** the gate writes to `target/reports/apidocs`, fixed in its execution, and the guard fails an `outputDirectory` of your own there: a deploy to Maven Central packages that directory as your Javadoc jar ([Deploying to Maven Central](../04-everyday-work.md#deploying-to-maven-central)).

## See also

- [The gates](README.md)
- [Checkstyle](checkstyle.md), which leaves Javadoc to this gate.
- [Troubleshooting](../06-troubleshooting.md)
- [build-and-test.md, "Javadoc"](../../design/reference/build-and-test.md#javadoc)
