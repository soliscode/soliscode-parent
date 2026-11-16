# Checkstyle

This page helps you fix a build that failed on Checkstyle: code style and naming (and, from the next release, how complex and long a method may be).

## What it checks

Checkstyle 13.4.2 reads every `.java` file in `src/main/java` and `src/test/java` against one set of rules, `soliscode/checkstyle.xml`, which comes from [soliscode-build-tools](../09-glossary.md#build-tools). Every rule is an error. The same rules apply to every SolisCode library, so code reads the same in each of them.

It runs at `validate`, before anything compiles, in each module that has `src/main/java` or `src/test/java`.

## The rules in short

| Area | Rule |
|------|------|
| Layout | Lines of at most 120 characters (imports, package lines and URLs excepted); files of at most 2,000 lines; no tabs; no trailing whitespace; a newline at the end of each file |
| Names | Types in PascalCase; methods, fields, parameters and local variables in camelCase; constants (`static final`) in UPPER_SNAKE_CASE; packages in lower case |
| Test methods | camelCase with no underscores (below); by convention, not a rule, the readable sentence goes in `@DisplayName` |
| Imports | No star imports, static ones included; no unused or redundant imports; groups in the order `java`, `javax`, `jakarta`, `net`, `org`, `com`, then others, a blank line between groups, static imports last |
| Code | `final` on method, constructor, catch and for-each parameters; braces on every `if`, `else`, `for`, `while` and `do`; no assignment inside an expression; declarations in order (fields, then constructors, then methods); no field hidden by a parameter or local variable, in constructors and setters too, so `this.name = name` is a finding; no `System.out` or `System.err`; no `Thread.sleep` in test code; no `FIXME:`, `HACK:` or `XXX:` comments (`TODO` is allowed); no `main` method except in a class whose name ends in `Main` or `Application` |
| Complexity and length | **From the next release:** a method's cyclomatic complexity at most 15, its NPath complexity at most 500, and its length at most 200 lines ([below](#complexity-and-method-length)) |
| Classes | One top-level class per file, named as the file; a class with only private constructors is `final`; a class of static methods has a private constructor; no interface of constants only; no public fields other than constants |

The rule file itself, [`checkstyle.xml`](../../../soliscode-build-tools/src/main/resources/soliscode/checkstyle.xml), has the full list, each rule with a comment. Checkstyle does not check Javadoc: the [Javadoc gate](javadoc.md) does.

## What a failure looks like

Each [finding](../09-glossary.md#finding) is one `[ERROR]` line: the file, the line and column, the message, and the rule's name in brackets. Then the build fails with the count. From a library with a star import (the `checkstyle-finding` [child project](../09-glossary.md#child-project)):

```java
import java.util.*;
```

```
[INFO] --- checkstyle:3.6.0:check (validate) @ checkstyle-finding ---
[INFO] Starting audit...
[ERROR] …/src/main/java/com/soliscode/it/Greeter.java:3:17: Using the '.*' form of import should be avoided - java.util.*. [AvoidStarImport]
Audit done.
[INFO] ------------------------------------------------------------------------
[INFO] BUILD FAILURE
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check (validate) on project checkstyle-finding: Failed during checkstyle execution: There is 1 error reported by Checkstyle 13.4.2 with soliscode/checkstyle.xml ruleset. -> [Help 1]
```

The fix is to import each class by name:

```java
import java.util.ArrayList;
```

## Test method names

Every method name is camelCase, `^[a-z][a-zA-Z0-9]*$`, in main and test code alike: no underscores. A test method follows JUnit's convention: a plain name such as `greetReturnsGreeting`, with the sentence a reader wants to see in `@DisplayName`.

A method annotated `@Test`, `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory` or `@TestTemplate` gets its own message, `[TestMethodName]`. Every other method, a test helper or a `@BeforeEach` method included, gets `[MethodName]`. From a test class with two underscore test names and an underscore helper (`test-method-name-finding`):

```java
    @Test
    void greet_name_returnsGreeting() {
        assertEquals("Hello, Ada", greet_helper("Ada"));
    }
…
    private static String greet_helper(final String name) {
```

```
[ERROR] …/src/test/java/com/soliscode/it/GreeterTest.java:10:10: Test method name 'greet_name_returnsGreeting' must be plain camelCase, with no underscores (JUnit style: put the sentence in @DisplayName). [TestMethodName]
[ERROR] …/src/test/java/com/soliscode/it/GreeterTest.java:15:10: Test method name 'greet_otherName_returnsGreeting' must be plain camelCase, with no underscores (JUnit style: put the sentence in @DisplayName). [TestMethodName]
[ERROR] …/src/test/java/com/soliscode/it/GreeterTest.java:20:27: Method name 'greet_helper' must be camelCase. [MethodName]
Audit done.
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check (validate) on project test-method-name-finding: Failed during checkstyle execution: There are 3 errors reported by Checkstyle 13.4.2 with soliscode/checkstyle.xml ruleset. -> [Help 1]
```

The fix: a camelCase name, and the sentence in `@DisplayName`:

```java
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
…
    @Test
    @DisplayName("greet returns the greeting for a name")
    void greetReturnsGreeting() {
        assertEquals("Hello, Ada", greetHelper("Ada"));
    }
…
    private static String greetHelper(final String name) {
```

The rule also applies to test methods in main code, such as the default methods of a contract interface in soliscode-test (`test-method-name-main-finding` shows one). A method marked `@Override` is checked where the method it overrides is declared, not again.

## Complexity and method length

**From the next release:** three rules limit how complex and how long a method may be. A library on the current release does not have them yet.

| Rule in brackets | Limit | What it counts |
|------------------|-------|----------------|
| `CyclomaticComplexity` | 15 | 1, plus one for each `if`, `while`, `do`, `for`, `catch`, `?:`, `&&`, `\|\|`, `case` and `when` guard, wherever it is, inside a `switch` too; the `switch` itself and its `default` add nothing. A `switch` of 15 `case`s is 16. |
| `NPathComplexity` | 500 | The number of paths through the method. Statements one after another multiply: nine `if`s in a row make 2 × 2 × … = 512. The branches of one statement add up: an `if`/`else if` chain of 15 conditions makes 16. |
| `MethodLength` | 200 | Lines from the method's opening brace to its closing one, blank lines and comments included |

They apply to methods and constructors in main and test code. The two complexity rules also check `static { }` and instance initializer blocks: move the body of one that is over a limit into a method, and split that if it is still over. A lambda counts toward the method it is written in.

The messages give the number and the limit, at the line of the method's first annotation or modifier. They don't name the method, except for `MethodLength`. From a class with a chain of 15 conditions and a `switch` of 15 `case`s (the `complexity-cyclomatic-finding` [child project](../09-glossary.md#child-project)):

```java
    public int overLimit(final int code) {
        if (code == 0) {
            return 0;
        } else if (code == 1) {
            return 10;
…
        } else if (code == 14) {
            return 140;
        }
        return -1;
    }
…
    public int bySwitch(final int code) {
        switch (code) {
            case 0:
                return 0;
…
            case 14:
                return 140;
            default:
                return -1;
        }
    }
```

```
[INFO] --- checkstyle:3.6.0:check (soliscode-checkstyle) @ complexity-cyclomatic-finding ---
…
[INFO] Starting audit...
[ERROR] …/src/main/java/com/soliscode/it/Codes.java:15:5: Cyclomatic Complexity is 16 (max allowed is 15). [CyclomaticComplexity]
[ERROR] …/src/main/java/com/soliscode/it/Codes.java:91:5: Cyclomatic Complexity is 16 (max allowed is 15). [CyclomaticComplexity]
Audit done.
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check (soliscode-checkstyle) on project complexity-cyclomatic-finding: Failed during checkstyle execution: There are 2 errors reported by Checkstyle 13.4.2 with soliscode/checkstyle.xml ruleset. -> [Help 1]
```

From nine `if`s in a row (`complexity-npath-finding`) and a test helper of 201 lines (`method-length-finding`):

```
[ERROR] …/src/main/java/com/soliscode/it/Scores.java:15:5: NPath Complexity is 512 (max allowed is 500). [NPathComplexity]
```

```
[ERROR] …/src/test/java/com/soliscode/it/LongHelpersTest.java:16:5: Method overLimit length is 201 lines (max allowed is 200). [MethodLength]
```

The fix is to make the method simpler or shorter:

- **A long `if`/`else if` chain or `switch` that maps a value to a result** becomes a lookup: an array, a `Map`, or an `enum` with a method per constant. The chain in `overLimit` above becomes:

  ```java
      private static final int[] VALUES = {0, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120, 130, 140};

      public int overLimit(final int code) {
          return code >= 0 && code < VALUES.length ? VALUES[code] : -1;
      }
  ```

- **Branches that hold their own `if`s and loops**: move that work into methods of their own. Moving a body that only returns a value changes nothing, since the conditions are what is counted.
- **A run of `if`s that don't depend on each other** (`NPathComplexity`): move some of them into a method of their own. NPath multiplies the statements of one method, so nine `if`s in a row are 512 in one method, but 16 and 32 split across two. Returning early instead of nesting does not help: each `if` still counts.
- **A long method or test**: split it into steps with names of their own. A test with many cases becomes several tests, or a `@ParameterizedTest`.

Nothing suppresses these rules for one method or one file. If a limit is wrong for every library, ask for a change in [soliscode-parent](https://gitlab.com/soliscode/soliscode-parent/-/issues).

## How to fix the usual cases

| Rule in brackets | Fix |
|------------------|-----|
| `AvoidStarImport`, `UnusedImports`, `ImportOrder` | Let your IDE organise imports, set to the order above, with no star imports at any count |
| `FinalParameters` | Add `final` to the parameter |
| `NeedBraces` | Add braces around the single statement |
| `HiddenField` | Rename the parameter or local variable, or the field; in a constructor, `this.name = name` needs another parameter name, such as `this.name = initialName` |
| `DeclarationOrder` | Move fields above constructors, and constructors above methods |
| `TestMethodName`, `MethodName` | Rename in camelCase; for a test, move the sentence to `@DisplayName` |
| `LineLength` | Break the line at 120 characters |
| `CyclomaticComplexity`, `NPathComplexity`, `MethodLength` | Split the method ([below](#complexity-and-method-length)) |

Run the gate alone, without compiling, with:

```bash
mvn -B validate
```

In a library with several modules, use `mvn -B compile` ([Troubleshooting](../06-troubleshooting.md#mvn-validate-cannot-resolve-a-sibling-module) says why).

## What you cannot switch off

The parent fixes Checkstyle's switches in its own configuration, so its `skip`, `skipExec`, `failOnViolation` and `maxAllowedViolations` switches, given as `-Dcheckstyle.skip=true` or as a property in your POM, change nothing: the `checkstyle-finding` project sets all four and still fails. Settings that would narrow the check, such as an `excludes` pattern or a suppressions file of your own, are on the list of what never to do, and the build refuses them (below). On 0.1.3 and earlier they narrowed the gate for your library alone.

**Since 0.1.4:** the [gate guard](../09-glossary.md#gate-guard) fails the build on those settings, wherever your POM sets them, and on a Checkstyle version or engine version of your library's own, or a rules file in the gate's execution ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)). The gate's execution is now called `soliscode-checkstyle` (`validate` on 0.1.3 and earlier). A Checkstyle execution of your own, with its own id and rules file, runs beside the gate. A rule that is wrong for every library is a change to the rule file, asked for in [soliscode-parent](https://gitlab.com/soliscode/soliscode-parent/-/issues) ([Ground rules](../07-ground-rules.md)).

## See also

- [The gates](README.md)
- [Javadoc](javadoc.md): the gate that checks documentation comments.
- [Troubleshooting](../06-troubleshooting.md)
- [build-and-test.md, "Checkstyle"](../../design/reference/build-and-test.md#checkstyle), ["Method names, in test code too"](../../design/reference/build-and-test.md#method-names-in-test-code-too) and ["Complexity and method length"](../../design/reference/build-and-test.md#complexity-and-method-length)
- [build-and-test.md, "Flags never to use"](../../design/reference/build-and-test.md#flags-never-to-use)
