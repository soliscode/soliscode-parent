# Coverage

This page helps you fix a build that failed because the tests do not run enough of the code.

## What it checks

JaCoCo records which lines of the main code the tests run. After the tests, the gate compares the module's line coverage, as a ratio from 0 to 1, with the minimum the module sets in its POM:

```xml
<properties>
  <jacoco.minimum.coverage>0.80</jacoco.minimum.coverage>
</properties>
```

The parent sets no default: each module with main code chooses its own, and the [enforcer](enforcer.md) fails the build at `validate` if one is missing. The check is on the module as a whole, not on each class.

Code that no test runs can break without anyone noticing. The minimum keeps a module from slipping below the level its authors chose.

It runs at `verify`, after the tests, in each module with `src/main/java`. Each such module also gets a report at `target/site/jacoco/index.html`, which shows line by line what the tests ran.

Since 0.1.4, the module's site has the same report, as "JaCoCo" in `target/site/en/jacoco/index.html` ([The site](../04-everyday-work.md#the-site)).

## Generated code is not counted

**From the next release:** the check and both reports leave out the classes in any package with a part named `generated`, `artiogen` or `jmh_generated`. A library on 0.1.5 or earlier still has them counted.

Those are the packages that code generators write into: SBE's codecs (`…codec.sbe.generated`), Artio's FIX codecs (`…artiogen`) and the classes JMH writes for each benchmark (`…jmh_generated`). Your library doesn't write or test that code, so counting it would pull the ratio far below what your own code reaches. Everything else is measured as before, wherever its source is.

From a module whose one hand-written class, a JMH benchmark, its tests cover, beside SBE, Artio and JMH classes that no test runs, with a minimum of 0.90 (the `coverage-generated` [child project](../09-glossary.md#child-project)). JaCoCo counts only the benchmark (`with 1 classes`):

```
[INFO] --- jacoco:0.8.16:check (soliscode-coverage-check) @ coverage-generated ---
[INFO] Loading execution data file …/target/jacoco.exec
[INFO] Analyzed bundle 'coverage-generated' with 1 classes
[INFO] All coverage checks have been met.
```

What this means for you:

- **Don't put code you write in a package with one of these names.** It would not be measured. Nothing stops you, so it is on the list of what never to do ([Ground rules](../07-ground-rules.md#dont-narrow-what-a-gate-checks)).
- **Don't add your own `excludes` for generated code.** The parent already leaves it out, and the build refuses an `excludes` of your own (below).
- **If your minimum was set with generated classes counted**, your ratio rises from the next release. You can raise `jacoco.minimum.coverage` to what your own code reaches.
- **A generator that writes into another package** still has its classes counted, unless it marks them with an annotation whose name contains `Generated` and that is kept in the class file (as Immutables does, and Lombok with `lombok.addLombokGeneratedAnnotation = true`), which JaCoCo leaves out on its own. Ask for the generator's package to be added ([Asking for a change](../07-ground-rules.md#asking-for-a-change)).

## What a failure looks like

From a library whose `farewell` method no test calls, with a minimum of 0.90 (the `coverage-finding` [child project](../09-glossary.md#child-project)):

```java
    public String farewell(final String name) {
        final String farewell = "Goodbye, " + name;
        return farewell;
    }
```

```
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

## Tests that run without JaCoCo

The check reads the file JaCoCo's agent writes while the tests run. If the tests run without the agent, the check finds no data and passes without checking. That happens when:

- you build with `-DskipTests` or `-Djacoco.skip=true`. Both are fine for a quick build, but not for a [full verify](../09-glossary.md#verify);
- you run the tests in Maven's own JVM with `-DforkCount=0`, or give `-DargLine=…` on the command line, which replaces the agent. Both are on the list of what never to do;
- on 0.1.3 and earlier, your POM gives Surefire a plain `<argLine>` in its configuration, which replaces the agent (since 0.1.4 the build refuses it). Put extra test JVM flags in the `argLine` property instead, or write `<argLine>@{argLine} --add-opens …</argLine>`.

**From the next release:** the build also refuses an `<argLine>` without `@{argLine}`, or a `<forkCount>` of 0, written with an attribute (`<argLine combine.self="override">`). On 0.1.4 and 0.1.5 these got past the check.

When the check finds no data, it logs `Skipping JaCoCo execution due to missing execution data file` and passes. If you see that line in a full verify, your tests ran without the agent.

## What you cannot switch off

The parent fixes the switch that would make the check only warn (`jacoco.haltOnFailure`) and the data file it reads, so setting them changes nothing: the `coverage-finding` project sets them and still fails. `-Djacoco.check.skip=true` skips the check alone, for a build that runs no tests, such as an install with `-DskipTests`; a full verify never uses it ([Ground rules](../07-ground-rules.md)).

**Since 0.1.4:** the [gate guard](../09-glossary.md#gate-guard) fails the build when your library sets its own JaCoCo version, puts an `includes` or `excludes` in the check's execution or at plugin level, or a `<minimum>` of its own in the check's execution, sets `jacoco.propertyName` or `jacoco.output`, gives Surefire an `<argLine>` without `@{argLine}`, or runs the tests with `forkCount` 0 ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)). The executions are now called `soliscode-prepare-agent`, `soliscode-coverage-report` and `soliscode-coverage-check` (`default-prepare-agent`, `report` and `check` on 0.1.3 and earlier).

**From the next release:** the guard also refuses an `includes` or an `excludes` of your own in the report's execution, `soliscode-coverage-report`, so that the report shows what the check checked, and it refuses a second `excludes` list in either. The check and the report keep the parent's list of generated packages, and nothing else.

## See also

- [The gates](README.md)
- [The enforcer](enforcer.md), which requires `jacoco.minimum.coverage`.
- [Troubleshooting](../06-troubleshooting.md)
- [build-and-test.md, "Coverage"](../../design/reference/build-and-test.md#coverage)
- [build-and-test.md, "What a child adds"](../../design/reference/build-and-test.md#what-a-child-adds): extra JVM flags for tests.
