# Mutation

This page helps you fix a build that failed because your tests run the code but would not notice if it were wrong.

## What it checks

**From the next release:** the parent has this gate. A library on 1.1.0 or earlier does not.

[Coverage](coverage.md) says which lines your tests run. It can't say whether they check anything: a test with no assertion covers every line it calls. This gate can.

A tool, Mutastic, makes one small change to your main code, such as `+` turned into `-` or a returned value replaced by an empty one, and runs the [unit tests](../04-everyday-work.md#tests) that reach it. Each changed copy is a [mutant](../09-glossary.md#mutant). If a test fails, the mutant is caught. If every test still passes, it is missed: your code could be wrong in that way, and no test would say so.

The score is the share of mutants caught, as a percentage. A mutant no test reaches counts as missed. The gate compares the score with the minimum the module sets in its POM:

```xml
<properties>
  <jacoco.minimum.coverage>0.80</jacoco.minimum.coverage>
  <mutation.minimum.score>70</mutation.minimum.score>
</properties>
```

`mutation.minimum.score` is a whole number from 0 to 100. The parent sets no default: each module with main code chooses its own, and the build fails at `validate` if one is missing.

It runs at `verify`, last of all the gates, in each module with `src/main/java`. Your source files are never changed.

## What each build measures

| Build | What is measured | How long |
|-------|------------------|----------|
| `mvn -B -P soliscode-iterate verify`, while you code | Nothing | |
| `mvn -B -P soliscode-merge verify`, before a merge | The lines your branch changed, those not yet committed included | Usually under a minute |
| `mvn -B verify`, before a release | All the main code | Minutes; for thousands of mutants, up to an hour |

In a merge build, the lines you changed must reach the module's minimum on their own. A branch that changes no main code has nothing to measure and passes. On a small change one missed mutant can fail the build, since one of two is 50%. Write the test it asks for.

The merge build compares your branch with `main`. If your library's default branch is `master`, say so once, in the root POM:

```xml
<soliscode.mutation.base>master</soliscode.mutation.base>
```

`main` and `master` are the only values the build accepts. Without that branch in your clone, the merge build fails, because it can't tell what you changed.

## What a failure looks like

The build names each missed mutant, prints the score, and fails:

```text
 Missed ────────────────────────────────────────────────────────────
 ✗ src/main/java/com/soliscode/it/Greeter.java:21 no test checks what greet() returns here mf24c111e
…
   Mutants  ✓ 0 caught · ✗ 1 missed (1)
…
     Score  0.0%  [FAIL] Below the threshold of 50: 1 missed, 0 not covered.
…
[ERROR] Failed to execute goal io.mutastic:mutastic-maven-plugin:1.5.3:run (soliscode-mutation) on project mutation-finding: the mutation score is below the threshold -> [Help 1]
```

`mf24c111e` is the mutant's id. Higher up, a line says what the change was: `greet() :21 returns "" instead`.

When a coding agent such as Claude runs the build, the same result looks different: its verdict is a line that starts with `mutastic: FAIL`, and it adds advice for the agent. That advice can suggest ignoring a mutant. Doing so needs approval ([below](#a-mutant-no-test-can-catch)).

## How to fix it

1. Read the missed mutant: its file and line, and what the tool put in place of your code. A mutant counted as `not covered` is one no test runs at all: write a test that runs that line.
2. Write a test that fails with that change, or add the assertion a test lacks. Here:

   ```java
       @Test
       void greetReturnsGreeting() {
           assertEquals("Hello, Ada", new Greeter().greet("Ada"));
       }
   ```

3. Check that one mutant, without waiting for the rest. Take its id from the output:

   ```bash
   mvn -B -P soliscode-iterate mutastic:verify -Dmutastic.mutant=mf24c111e
   ```

   In a library with several modules, add `-pl <module>`. If that module depends on another of yours, Maven can't find that one: use the command below instead, from the root.

4. Run the build that failed again.

To see everything your branch changed before you run the merge build:

```bash
mvn -B -P soliscode-iterate mutastic:run -Dmutastic.since=main -Dmutastic.threshold=70
```

Use `master` if that is your base. Give it your module's own minimum: a command like this doesn't read your POM's, and uses 80 without one. With several modules, the one number applies to all of them, so read each module's score. These commands work only with `-P soliscode-iterate`: in any other build the parent refuses every `mutastic.` property.

`target/mutastic/mutation.html` shows every mutant beside your code.

## Setting the minimum

Set it to 0, run `mvn -B verify`, and read each module's `Score` line. Set the minimum two points under that score, and raise it as your tests improve. The two points matter. Two runs of the same code can differ by almost two: now and then a test that normally reaches a mutant does not reach it in one run, and the tool then leaves that mutant out of the score.

Lowering the minimum later is a decision about the module, made on purpose and reviewed, not a way to get one build through.

## A test the tool cannot run

Mutastic runs your tests on the class path, not as a Java module. A test that checks a module's encapsulation can't pass there, and the gate stops before it measures anything, naming the test. Leave that test out in a file named `mutastic.yaml` in the module, with the reason:

```yaml
exclude-tests:
  - test: GreeterModuleTest#greeterIsInItsModule
    reason: checks the module's name, which a class path run does not have
```

Your normal test run still runs it.

**Ask whoever owns your library before you add an entry.**

## A path with a space

If the gate stops with `mutastic can't run the tests` and `Could not find or load main class "-javaagent:…`, the path of your library, of the module or of your local Maven repository has a space in it. Move it to a path without one: the tool cannot run tests there.

## A mutant no test can catch

Now and then a mutant changes nothing anyone could notice, so no test can catch it. Once whoever owns your library agrees, record it as ignored, with the reason, from your library's root:

```bash
mvn -B -P soliscode-iterate mutastic:ignore -Dmutastic.mutant=mf24c111e -Dmutastic.as=equivalent -Dmutastic.reason="<why no test can tell>"
```

With several modules, add `-pl <module>`, still from the root. It writes the entry to `.mutastic/ignores.yaml`. Commit that file.

The build can't tell a good reason from a bad one, so each entry is reviewed. The same goes for the annotations `@DoNotMutate`, `@CoverageIgnore` and `@Generated` on code you wrote, which also leave it out.

## What you cannot switch off

The parent fixes the gate's settings. Its [gate guard](../09-glossary.md#gate-guard) fails the build at `validate` when your library gives any `mutastic.` property, on the command line, in the POM or in `.mvn/jvm.config`; when it has its own version of the plugin, or adds a dependency to it; when it changes the gate's execution, `soliscode-mutation`; and when it sets `skipTests` as a property in the POM.

`-DskipTests` skips this gate with the tests. That is fine for a quick build, but not for a [full verify](../09-glossary.md#verify). `-P '!mutation'` turns the gate off, and is on the list of what never to do ([Ground rules](../07-ground-rules.md#dont-turn-a-gate-off)).

## See also

- [The gates](README.md)
- [Coverage](coverage.md)
- [Property tests](../04-everyday-work.md#property-tests), which catch more mutants than single examples do.
- [mutation-testing.md](../../design/reference/mutation-testing.md): every setting, and what stays open.
