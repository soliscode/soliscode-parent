# Coverage

This page helps you fix a build that failed because the tests do not run enough of the code.

## What it checks

**Since 0.1.19:** the parent also runs your [integration tests](../04-everyday-work.md#integration-tests) (`*IT`); they do not count for coverage.

JaCoCo records which lines of the main code the tests run. After the tests, the gate compares the module's line coverage, as a ratio from 0 to 1, with the minimum the module sets in its POM:

```xml
<properties>
  <jacoco.minimum.coverage>0.80</jacoco.minimum.coverage>
</properties>
```

The parent sets no default: each module with main code chooses its own, and the [enforcer](enforcer.md) fails the build at `validate` if one is missing. The line minimum is on the module as a whole, not on each class.

**Since 0.1.9:** a second rule checks each method: see [Each method's missed complexity](#each-methods-missed-complexity).

Code that no test runs can break without anyone noticing. The minimum keeps a module from slipping below the level its authors chose.

It runs at `verify`, after the tests, in each module with `src/main/java`. Each such module also gets a report at `target/site/jacoco/index.html`, which shows line by line what the tests ran.

Since 0.1.4, the module's site has the same report, as "JaCoCo" in `target/site/en/jacoco/index.html` ([The site](../04-everyday-work.md#the-site)).

## Generated code is not counted

**Since 0.1.6:** the check and both reports leave out the classes in any package with a part named `generated`, `artiogen` or `jmh_generated`. A library on 0.1.5 or earlier still has them counted.

Those are the packages that code generators write into: SBE's codecs (`…codec.sbe.generated`), Artio's FIX codecs (`…artiogen`) and the classes JMH writes for each benchmark (`…jmh_generated`). Your library doesn't write or test that code, so counting it would pull the ratio far below what your own code reaches. Everything else is measured as before, wherever its source is.

From a module whose one hand-written class, a JMH benchmark, its tests cover, beside SBE, Artio and JMH classes that no test runs, with a minimum of 0.90 (the `coverage-generated` [child project](../09-glossary.md#child-project)). JaCoCo counts only the benchmark (`with 1 classes`):

```text
[INFO] --- jacoco:0.8.16:check (soliscode-coverage-check) @ coverage-generated ---
[INFO] Loading execution data file …/target/jacoco.exec
[INFO] Analyzed bundle 'coverage-generated' with 1 classes
[INFO] All coverage checks have been met.
```

What this means for you:

- **Don't put code you write in a package with one of these names.** It would not be measured. Nothing stops you, so it is on the list of what never to do ([Ground rules](../07-ground-rules.md#dont-narrow-what-a-gate-checks)).
- **Don't add your own `excludes` for generated code.** The parent already leaves it out, and the build refuses an `excludes` of your own (below).
- **If your minimum was set with generated classes counted**, your ratio rises from 0.1.6. You can raise `jacoco.minimum.coverage` to what your own code reaches.
- **A generator that writes into another package** still has its classes counted, unless it marks them with an annotation whose name contains `Generated` and that is kept in the class file (as Immutables does, and Lombok with `lombok.addLombokGeneratedAnnotation = true`), which JaCoCo leaves out on its own. Ask for the generator's package to be added ([Asking for a change](../07-ground-rules.md#asking-for-a-change)).

## What a failure looks like

From a library whose `farewell` method no test calls, with a minimum of 0.90 (the `coverage-finding` [child project](../09-glossary.md#child-project)):

```java
    public String farewell(final String name) {
        final String farewell = "Goodbye, " + name;
        return farewell;
    }
```

```text
[INFO] --- jacoco:0.8.16:check (check) @ coverage-finding ---
[INFO] Loading execution data file …/target/jacoco.exec
[INFO] Analyzed bundle 'coverage-finding' with 1 classes
[WARNING] Rule violated for bundle coverage-finding: lines covered ratio is 0.60, but expected minimum is 0.90
[INFO] ------------------------------------------------------------------------
[INFO] BUILD FAILURE
…
[ERROR] Failed to execute goal org.jacoco:jacoco-maven-plugin:0.8.16:check (check) on project coverage-finding: Coverage checks have not been met. See log for details. -> [Help 1]
```

The `[WARNING]` line gives the module's ratio and its minimum.

## How to fix it

1. Open `target/site/jacoco/index.html` and find the lines marked as not run.
2. Write tests that run them. Here, one more test:

   ```java
       @Test
       void farewellReturnsFarewell() {
           assertEquals("Goodbye, Ada", new Greeter().farewell("Ada"));
       }
   ```

3. Run `mvn -B verify` again.

Lowering `jacoco.minimum.coverage` also passes the build. It is your module's own setting, but treat it as a decision about the module, made on purpose and reviewed, not a way to get one build through.

## Each method's missed complexity

**Since 0.1.9:** the check has a second rule. Each method may have a [missed complexity](../09-glossary.md#missed-complexity) of at most 3. A library on 0.1.8 or earlier has the line minimum alone.

A method's complexity, as JaCoCo counts it, is 1 plus one for each decision it makes (each `if`, loop, `case`, `?:`, `&&` and `||`). Its missed complexity is roughly how many more tests it needs before every branch of every decision has run. JaCoCo records which branches the tests took: a decision whose tests always went one way misses 1, and so does one they never reached. A method no test calls misses its whole complexity. So:

| Method | Complexity | Its tests | Missed | Passes? |
|--------|-----------|-----------|--------|---------|
| two `if`s | 3 | none | 3 | Yes |
| three `if`s | 4 | none | 4 | No |
| five `if`s in a row | 6 | take the first two `if`s both ways | 3 | Yes |
| fourteen decisions, Checkstyle's limit ([it counts a little differently](checkstyle.md#complexity-and-method-length)) | 15 | take 11 of the decisions both ways | 3 | Yes |

This is not the number of paths that Checkstyle's `NPathComplexity` counts: five `if`s in a row are 32 paths there, and complexity 6 here.

A simple method may go untested, but the more decisions a method makes, the more of them its tests must take both ways. The line minimum can't do that on its own: it is one number for the whole module, and a module can meet it while its most complex method goes mostly untested.

The limit, 3, is the parent's, and nothing in your POM changes it. It applies in every module with main code, **even one whose `jacoco.minimum.coverage` is 0.00**: there, an untested method with three or more decisions fails.

JaCoCo counts from the compiled classes, not the source, so its count is close to Checkstyle's but not the same:

- **A lambda is a method of its own**, reported under a name like `lambda$letters$0`. Its decisions don't count toward the method that holds it.
- **A `catch` adds nothing**, and neither do `finally` or `try`-with-resources. An `assert` adds one.
- **What the compiler writes doesn't count**: a record's `equals`, `hashCode`, `toString` and accessors, an enum's `values` and `valueOf`.

The [design](../../design/reference/build-and-test.md#missed-complexity-per-method) has the rest, `switch` statements included.

### What a failure looks like

From a library whose `letter` method no test calls, under a line minimum of 0.50 that its tests meet (the `coverage-complexity-finding` [child project](../09-glossary.md#child-project)):

```java
    public String letter(final int score) {
        return score >= 90 ? "A" : score >= 80 ? "B" : score >= 70 ? "C" : "F";
    }
```

```text
[INFO] --- jacoco:0.8.16:check (soliscode-coverage-check) @ coverage-complexity-finding ---
[INFO] Loading execution data file …/target/jacoco.exec
[INFO] Analyzed bundle 'coverage-complexity-finding' with 1 classes
[WARNING] Rule violated for method com.soliscode.it.Grader.letter(int): complexity missed count is 4, but expected maximum is 3
[INFO] ------------------------------------------------------------------------
[ERROR] BUILD FAILURE
…
[ERROR] Failed to execute goal org.jacoco:jacoco-maven-plugin:0.8.16:check (soliscode-coverage-check) on project coverage-complexity-finding: Coverage checks have not been met. See log for details. -> [Help 1]
```

Each method over the limit gets a `[WARNING]` line of its own, with its class, its parameter types and how much it misses. If the line minimum fails too, its line comes first.

### How to fix it

1. Open `target/site/jacoco/index.html`, then the package and the class. The class's page lists each method: its **Missed** column beside **Cxty** is the number the rule checks, and more than 3 fails. It is in the report on 0.1.8 too, so you can find these methods before you move. Then open the method's source: a yellow diamond in the margin marks a line where some branches ran and others did not; a red one, a line where none ran. Hover over it to see how many were missed, such as `1 of 2 branches missed.`
2. Write tests that take the missed branches. Here, one test for each letter:

   ```java
       @ParameterizedTest
       @CsvSource({"95, A", "85, B", "75, C", "10, F"})
       void letterGivesTheLetterForEachBand(final int score, final String letter) {
           assertEquals(letter, new Grader().letter(score));
       }
   ```

   Any one of those scores would pass the rule (missed 3), and two would miss 2; all four, as here, miss none.
3. Or split the method, if it does more than one thing: each part then has fewer decisions to test.
4. Run `mvn -B verify` again.

You can't leave one method out of the rule, or raise the limit for your module. A stricter rule of your own, such as a lower limit, goes in a `check` execution of your own id, beside the parent's. It gets none of the parent's settings, so give it the generated packages' `excludes` too, or it counts them:

```xml
<build>
  <plugins>
    <plugin>
      <groupId>org.jacoco</groupId>
      <artifactId>jacoco-maven-plugin</artifactId>
      <executions>
        <execution>
          <id>stricter-method-rule</id>
          <phase>verify</phase>
          <goals>
            <goal>check</goal>
          </goals>
          <configuration>
            <excludes>
              <exclude>**/generated/**</exclude>
              <exclude>**/artiogen/**</exclude>
              <exclude>**/jmh_generated/**</exclude>
            </excludes>
            <rules>
              <rule>
                <element>METHOD</element>
                <limits>
                  <limit>
                    <counter>COMPLEXITY</counter>
                    <value>MISSEDCOUNT</value>
                    <maximum>1</maximum>
                  </limit>
                </limits>
              </rule>
            </rules>
          </configuration>
        </execution>
      </executions>
    </plugin>
  </plugins>
</build>
```

Put it in an execution, not at plugin level ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)).

## Tests that run without JaCoCo

The check reads the file JaCoCo's agent writes while the tests run. If the tests run without the agent, the check finds no data and passes without checking. That happens when:

- you build with `-DskipTests`, `-Dmaven.test.skip.exec=true` or `-Djacoco.skip=true`. Each is fine for a quick build, but not for a [full verify](../09-glossary.md#verify);
- you run the tests in Maven's own JVM with `-DforkCount=0`, or give `-DargLine=…` on the command line, which replaces the agent. Both are on the list of what never to do;
- on 0.1.3 and earlier, your POM gives Surefire a plain `<argLine>` in its configuration, which replaces the agent (since 0.1.4 the build refuses it). Put extra test JVM flags in the `argLine` property instead, or write `<argLine>@{argLine} --add-opens …</argLine>`.

**Since 0.1.6:** the build also refuses an `<argLine>` without `@{argLine}`, or a `<forkCount>` of 0, written with an attribute (`<argLine combine.self="override">`). On 0.1.4 and 0.1.5 these got past the check.

When the check finds no data, it logs `Skipping JaCoCo execution due to missing execution data file` and passes. If you see that line in a full verify, your tests ran without the agent.

## What you cannot switch off

The parent fixes the switch that would make the check only warn (`jacoco.haltOnFailure`) and the data file it reads, so setting them changes nothing: the `coverage-finding` project sets them and still fails. `-Djacoco.check.skip=true` skips the check alone, for a build that runs no tests, such as an install with `-DskipTests`; a full verify never uses it ([Ground rules](../07-ground-rules.md)).

**Since 0.1.4:** the [gate guard](../09-glossary.md#gate-guard) fails the build when your library sets its own JaCoCo version, puts an `includes` or `excludes` in the check's execution or at plugin level, or a `<minimum>` of its own in the check's execution, sets `jacoco.propertyName` or `jacoco.output`, gives Surefire an `<argLine>` without `@{argLine}`, or runs the tests with `forkCount` 0 ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)). The executions are now called `soliscode-prepare-agent`, `soliscode-coverage-report` and `soliscode-coverage-check` (`default-prepare-agent`, `report` and `check` on 0.1.3 and earlier).

**Since 0.1.9:** the guard also refuses any `rules` list of your own in the check's execution, `soliscode-coverage-check`. Maven merges your list into the parent's by position, so one rule of yours would drop the method rule, a second would replace it, and a third would put a rule of yours in the parent's gate. At plugin level a `rules` list that only repeats what the parent's rules already have is ignored by the check, whose own list wins; one that adds anything they lack (an `includes` or `excludes`, a `<maximum>` where the parent's has a `<minimum>`, a `combine.children`) changes the parent's rules, and the guard refuses it. Don't put `rules` at plugin level. The check keeps the parent's two rules, and nothing else.

**Since 0.1.6:** the guard also refuses an `includes` or an `excludes` of your own in the report's execution, `soliscode-coverage-report`, so that the report shows what the check checked, and it refuses a second `excludes` list in either. The check and the report keep the parent's list of generated packages, and nothing else.

## See also

- [The gates](README.md)
- [The enforcer](enforcer.md), which requires `jacoco.minimum.coverage`.
- [Troubleshooting](../06-troubleshooting.md)
- [build-and-test.md, "Coverage"](../../design/reference/build-and-test.md#coverage)
- [build-and-test.md, "Missed complexity per method"](../../design/reference/build-and-test.md#missed-complexity-per-method)
- [build-and-test.md, "What a child adds"](../../design/reference/build-and-test.md#what-a-child-adds): extra JVM flags for tests.
