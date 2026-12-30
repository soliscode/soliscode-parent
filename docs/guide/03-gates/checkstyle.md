# Checkstyle

This page helps you fix a build that failed on Checkstyle: code style and naming (and, since 0.1.9, how complex and long a method may be; since 0.1.13, a copyright header in every file).

## What it checks

Checkstyle 13.4.2 reads every `.java` file in `src/main/java` and `src/test/java` against one set of rules, `soliscode/checkstyle.xml`, which comes from [soliscode-build-tools](../09-glossary.md#build-tools). Every rule is an error. The same rules apply to every SolisCode library, so code reads the same in each of them.

**Since 0.1.18:** Checkstyle leaves out `module-info.java` ([below](#module-infojava)).

It runs at `validate`, before anything compiles, in each module that has `src/main/java` or `src/test/java`.

## The rules in short

| Area | Rule |
|------|------|
| Layout | Lines of at most 120 characters (imports, package lines and URLs excepted); files of at most 2,000 lines; no tabs; no trailing whitespace; a newline at the end of each file |
| Names | Types in PascalCase; methods, fields, parameters and local variables in camelCase; constants (`static final`) in UPPER_SNAKE_CASE; packages in lower case |
| Test methods | camelCase with no underscores (below); by convention, not a rule, the readable sentence goes in `@DisplayName` |
| Imports | No star imports, static ones included; no unused or redundant imports; groups in the order `java`, `javax`, `jakarta`, `net`, `org`, `com`, then others, a blank line between groups, static imports last |
| Code | `final` on method, constructor, catch and for-each parameters; braces on every `if`, `else`, `for`, `while` and `do`; no assignment inside an expression; declarations in order (fields, then constructors, then methods); no field hidden by a parameter or local variable, in constructors and setters too, so `this.name = name` is a finding; no `System.out` or `System.err`; no `Thread.sleep` in test code; no `FIXME:`, `HACK:` or `XXX:` comments (`TODO` is allowed); no `main` method except in a class whose name ends in `Main` or `Application` |
| Copyright header | **Since 0.1.13:** every file starts with a copyright header, any holder and any licence ([below](#the-copyright-header)) |
| Suppressed bug patterns | **From the next release:** a `@SuppressFBWarnings` names each pattern in full and says why ([SpotBugs](spotbugs.md#a-finding-that-is-wrong)); any other annotation whose name ends in `SuppressWarnings` or `SuppressFBWarnings` is refused, but Java's own `@SuppressWarnings` |
| Complexity and length | **Since 0.1.9:** a method's cyclomatic complexity at most 15, its NPath complexity at most 500, and its length at most 200 lines ([below](#complexity-and-method-length)) |
| Classes | One top-level class per file, named as the file; a class with only private constructors is `final`; a class of static methods has a private constructor; no interface of constants only; no public fields other than constants |

The rule file itself, [`checkstyle.xml`](../../../soliscode-build-tools/src/main/resources/soliscode/checkstyle.xml), has the full list, each rule with a comment. Checkstyle does not check Javadoc: the [Javadoc gate](javadoc.md) does.

## What a failure looks like

Each [finding](../09-glossary.md#finding) is one `[ERROR]` line: the file, the line and column, the message, and the rule's name in brackets. Then the build fails with the count. From a library with a star import (the `checkstyle-finding` [child project](../09-glossary.md#child-project)):

```java
import java.util.*;
```

```text
[INFO] --- checkstyle:3.6.0:check (validate) @ checkstyle-finding ---
[INFO] Starting audit...
[ERROR] …/src/main/java/com/soliscode/it/Greeter.java:8:17: Using the '.*' form of import should be avoided - java.util.*. [AvoidStarImport]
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

```text
[ERROR] …/src/test/java/com/soliscode/it/GreeterTest.java:15:10: Test method name 'greet_name_returnsGreeting' must be plain camelCase, with no underscores (JUnit style: put the sentence in @DisplayName). [TestMethodName]
[ERROR] …/src/test/java/com/soliscode/it/GreeterTest.java:20:10: Test method name 'greet_otherName_returnsGreeting' must be plain camelCase, with no underscores (JUnit style: put the sentence in @DisplayName). [TestMethodName]
[ERROR] …/src/test/java/com/soliscode/it/GreeterTest.java:25:27: Method name 'greet_helper' must be camelCase. [MethodName]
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

**Since 0.1.9:** three rules limit how complex and how long a method may be. A library on 0.1.8 or earlier does not have them.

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

```text
[INFO] --- checkstyle:3.6.0:check (soliscode-checkstyle) @ complexity-cyclomatic-finding ---
…
[INFO] Starting audit...
[ERROR] …/src/main/java/com/soliscode/it/Codes.java:20:5: Cyclomatic Complexity is 16 (max allowed is 15). [CyclomaticComplexity]
[ERROR] …/src/main/java/com/soliscode/it/Codes.java:96:5: Cyclomatic Complexity is 16 (max allowed is 15). [CyclomaticComplexity]
Audit done.
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check (soliscode-checkstyle) on project complexity-cyclomatic-finding: Failed during checkstyle execution: There are 2 errors reported by Checkstyle 13.4.2 with soliscode/checkstyle.xml ruleset. -> [Help 1]
```

From nine `if`s in a row (`complexity-npath-finding`) and a test helper of 201 lines (`method-length-finding`):

```text
[ERROR] …/src/main/java/com/soliscode/it/Scores.java:20:5: NPath Complexity is 512 (max allowed is 500). [NPathComplexity]
```

```text
[ERROR] …/src/test/java/com/soliscode/it/LongHelpersTest.java:21:5: Method overLimit length is 201 lines (max allowed is 200). [MethodLength]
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

Nothing suppresses these rules for one method or one file. If a limit is wrong for every library, ask for a change in [soliscode-parent](https://github.com/soliscode/soliscode-parent/issues).

## The copyright header

**Since 0.1.13:** every `.java` file, in main and test code, must start with a comment that names who holds its copyright and its licence:

```java
/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.example.greeting;
```

- The comment comes first in the file: before the `package` line, and before the `///` comment of a `package-info.java`. It starts with `/*` (not `/**`, which would be a Javadoc comment), on a line of its own.
- Then one or more lines ` * Copyright <year> <holder>`: a year, or a range such as `2025-2026`, right after `Copyright ` (no `(c)` or `©`), then any holder. A file with several holders has one line for each. <!-- markdownlint-disable-line MD038 -->
- Then ` * SPDX-License-Identifier: <id>`, naming the licence by its [SPDX id](https://spdx.org/licenses/), such as `Apache-2.0` or `MIT`, with no spaces (`Apache-2.0 OR MIT` fails). <!-- markdownlint-disable-line MD038 -->
- Then ` */`. <!-- markdownlint-disable-line MD038 -->

Any holder and any licence pass: the rule checks that the header is there, not what it says. **In a SolisCode library, the header is exactly the one shown**: `Copyright 2025 Evan Bergstrom` and `Apache-2.0`. The year is when the project began, not when the file was written, and it never changes ([licensing.md](../../design/reference/licensing.md#the-copyright-header)). A library with another holder uses its own.

A file without it fails as `[CopyrightHeader]`, at the first line that does not match, with the pattern that line should match (a file of fewer than four lines gets the message without a pattern). The line has no column. From the `copyright-header-finding` [child project](../09-glossary.md#child-project), whose files have no `Copyright` line, no SPDX line, and no header at all:

```text
[ERROR] …/src/main/java/com/soliscode/it/NoCopyright.java:2: The file must start with the copyright header: '/*', ' * Copyright <year> <holder>', ' * SPDX-License-Identifier: <id>', ' */' (this line does not match '^ \* Copyright \d{4}(-\d{4})? \S.*$'). [CopyrightHeader]
[ERROR] …/src/main/java/com/soliscode/it/NoSpdx.java:3: The file must start with the copyright header: '/*', ' * Copyright <year> <holder>', ' * SPDX-License-Identifier: <id>', ' */' (this line does not match '^ \* SPDX-License-Identifier: \S+$'). [CopyrightHeader]
[ERROR] …/src/main/java/com/soliscode/it/NoHeader.java:1: The file must start with the copyright header: '/*', ' * Copyright <year> <holder>', ' * SPDX-License-Identifier: <id>', ' */' (this line does not match '^/\*$'). [CopyrightHeader]
…
[ERROR] BUILD FAILURE
```

**The fix:** add the header to the top of each file. For a library with many files, this script adds the SolisCode header to each checked file that has none. From the library's root:

```bash
git ls-files -- '*src/main/java/*.java' '*src/test/java/*.java' | while read -r f; do
  if ! grep -q 'SPDX-License-Identifier' "$f"; then
    { printf '/*\n * Copyright 2025 Evan Bergstrom\n * SPDX-License-Identifier: Apache-2.0\n */\n\n'; cat "$f"; } > "$f.new"
    mv "$f.new" "$f"
  fi
done
```

A library with another holder puts its own year, holder and licence in it. The script skips a file with an SPDX line already, in any form; such a file, and one with an old licence header, is fixed by hand: replace that header with this one. Adding the header moves every line of a file down by five, so a test that checks a line number, such as in a stack trace or a compiler message, changes too.

## module-info.java

**Since 0.1.18:** Checkstyle leaves `module-info.java` out of every rule, the copyright header included, because its parser cannot read a module declaration. Every other file in the module is checked as before. Give `module-info.java` the same header anyway: it is part of your code, and the licence applies to it.

On 0.1.17 and earlier, a module with a `module-info.java` fails Checkstyle, whatever the file holds. It is not a finding with a rule's name but a parse error that names the file. From the `circles` module of the `javadoc-automatic-module` [child project](../09-glossary.md#child-project), built before the change:

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check (soliscode-checkstyle) on project javadoc-automatic-module-circles: Failed during checkstyle configuration: Exception was thrown while processing …/circles/src/main/java/module-info.java: IllegalStateException occurred while parsing file …/circles/src/main/java/module-info.java. 7:0: no viable alternative at input 'module': NoViableAltException -> [Help 1]
```

On those releases there is no way round it: an `excludes` of your own is refused by the [gate guard](../09-glossary.md#gate-guard), and `-Dcheckstyle.skip=true` changes nothing. Keep the module without a `module-info.java` until you move to 0.1.18.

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
| `CyclomaticComplexity`, `NPathComplexity`, `MethodLength` | Split the method ([above](#complexity-and-method-length)) |
| `CopyrightHeader` | Add the copyright header at the top of the file ([above](#the-copyright-header)) |
| `SuppressedBugPattern`, `SuppressedBugPatternName`, `SuppressedBugPatternImport` | Name the pattern in full, with a justification, using SpotBugs's `@SuppressFBWarnings` ([SpotBugs](spotbugs.md#a-finding-that-is-wrong)) |

Run the gate alone, without compiling, with:

```bash
mvn -B validate
```

In a library with several modules, use `mvn -B compile` ([Troubleshooting](../06-troubleshooting.md#mvn-validate-cannot-resolve-a-sibling-module) says why).

## What you cannot switch off

The parent fixes Checkstyle's switches in its own configuration, so its `skip`, `skipExec`, `failOnViolation` and `maxAllowedViolations` switches, given as `-Dcheckstyle.skip=true` or as a property in your POM, change nothing: the `checkstyle-finding` project sets all four and still fails. Settings that would narrow the check, such as an `excludes` pattern or a suppressions file of your own, are on the list of what never to do, and the build refuses them (below). On 0.1.3 and earlier they narrowed the gate for your library alone.

**Since 0.1.4:** the [gate guard](../09-glossary.md#gate-guard) fails the build on those settings, wherever your POM sets them, and on a Checkstyle version or engine version of your library's own, or a rules file in the gate's execution ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)). The gate's execution is now called `soliscode-checkstyle` (`validate` on 0.1.3 and earlier). A Checkstyle execution of your own, with its own id and rules file, runs beside the gate. A rule that is wrong for every library is a change to the rule file, asked for in [soliscode-parent](https://github.com/soliscode/soliscode-parent/issues) ([Ground rules](../07-ground-rules.md)).

**From the next release:** the guard also refuses a file `soliscode/checkstyle.xml` in your library's root or in a module. Checkstyle's plugin looks there first, so on 1.1.0 and earlier that file took the place of the shared rules. From the `guard-checkstyle-file-finding` project:

```text
[ERROR] A file soliscode/checkstyle.xml in this module, in a parent project's directory or where Maven was started would replace the Checkstyle gate's shared rules. Remove it (docs/design/reference/build-and-test.md in soliscode-parent, "What a child cannot change").
[ERROR] Some files should not exist:
[ERROR] …/soliscode/checkstyle.xml
[ERROR] …/soliscode/checkstyle.xml
```

The same file can be listed more than once.

## See also

- [The gates](README.md)
- [Javadoc](javadoc.md): the gate that checks documentation comments.
- [licensing.md, "The copyright header"](../../design/reference/licensing.md#the-copyright-header): the rule's patterns, and how many files each SolisCode library had to change.
- [Troubleshooting](../06-troubleshooting.md)
- [build-and-test.md, "Checkstyle"](../../design/reference/build-and-test.md#checkstyle), ["Method names, in test code too"](../../design/reference/build-and-test.md#method-names-in-test-code-too) and ["Complexity and method length"](../../design/reference/build-and-test.md#complexity-and-method-length)
- [build-and-test.md, "Flags never to use"](../../design/reference/build-and-test.md#flags-never-to-use)
