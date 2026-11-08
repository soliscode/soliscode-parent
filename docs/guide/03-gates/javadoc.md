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

```
[INFO] --- javadoc:3.12.0:javadoc-no-fork (javadoc) @ javadoc-finding ---
[WARNING] Javadoc Warnings
[WARNING] …/src/main/java/com/soliscode/it/Greeter.java:11: warning: no comment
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

```
[WARNING] Javadoc Warnings
[WARNING] …/src/main/java/com/example/greeting/package-info.java:1: warning: no comment
[WARNING] package com.example.greeting;
[WARNING] ^
[WARNING] 1 warning
```

The SolisCode libraries each have a `package-info.java`, with a comment.

## What you cannot switch off

The parent fixes the gate's skip switch and the level of members it reads (`public` and `protected`), so `-Dmaven.javadoc.skip=true`, or `show` set to `public`, changes nothing: the `javadoc-finding` project sets both and still fails. Excluding packages from it is on the list of what never to do, and the build refuses it (below); on 0.1.3 and earlier it narrowed the gate ([Ground rules](../07-ground-rules.md)).

**Since 0.1.4:** the [gate guard](../09-glossary.md#gate-guard) fails the build on excluded packages, and on a Javadoc version or setting of your library's own that changes what the gate checks, such as `-Xdoclint:none` ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)). The gate's execution is now called `soliscode-javadoc` (`javadoc` on 0.1.3 and earlier).

## See also

- [The gates](README.md)
- [Checkstyle](checkstyle.md), which leaves Javadoc to this gate.
- [Troubleshooting](../06-troubleshooting.md)
- [build-and-test.md, "Javadoc"](../../design/reference/build-and-test.md#javadoc)
