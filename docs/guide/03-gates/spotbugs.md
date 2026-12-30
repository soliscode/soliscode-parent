# SpotBugs

This page helps you fix a build that failed on SpotBugs: a bug or security pattern in your compiled code.

## What it checks

**From the next release:** the parent has this gate. A library on 1.1.0 or earlier does not.

[ErrorProne](errorprone-nullaway.md) reads your source as it compiles. SpotBugs reads the compiled classes, and follows values through a method, so it finds other things: a resource left open, a field read without its lock, a value that is always `null` where it is used. Its plugin FindSecBugs adds security patterns, such as a command, a file path or a query built from text your code did not check.

It runs at `verify`, in each module with `src/main/java`, on main classes only. It looks as hard as it can, and reports what it is at least fairly sure of (medium confidence and up). Any [finding](../09-glossary.md#finding) fails the build.

The parent leaves out, for every library:

- three patterns that object to ordinary library design: `EI_EXPOSE_REP` and `EI_EXPOSE_REP2` (a class that holds or returns an array or other object its caller can change), and `CT_CONSTRUCTOR_THROW` (a constructor that throws);
- generated code: packages with a part named `generated`, `artiogen` or `jmh_generated`.

## What a failure looks like

Each finding is one `[ERROR]` line: how sure SpotBugs is, the message, the class, the file and line, and last the pattern's name. From the `spotbugs-finding` [child project](../09-glossary.md#child-project):

```java
    public static int roll() {
        return new Random().nextInt(6);
    }
```

```text
[INFO] --- spotbugs:4.10.5.0:verify (soliscode-spotbugs) @ spotbugs-finding ---
[INFO] BugInstance size is 2
[INFO] Error size is 0
[INFO] Total bugs: 2
[ERROR] High: Random object created and used only once in com.soliscode.it.Dice.roll() [com.soliscode.it.Dice] At Dice.java:[line 20] DMI_RANDOM_USED_ONLY_ONCE
[ERROR] Medium: This random generator (java.util.Random) is predictable [com.soliscode.it.Dice] At Dice.java:[line 20] PREDICTABLE_RANDOM
…
[ERROR] Failed to execute goal com.github.spotbugs:spotbugs-maven-plugin:4.10.5.0:verify (soliscode-spotbugs) on project spotbugs-finding: failed with 2 bugs and 0 errors -> [Help 1]
```

A little higher, a line says `Skipping com.github.spotbugs:spotbugs-maven-plugin:4.10.5.0:spotbugs report goal`. It means only that no HTML report is written. The analysis ran.

## How to fix it

1. Take the pattern's name from the end of the line, and look it up: SpotBugs's own in its [bug descriptions](https://spotbugs.readthedocs.io/en/stable/bugDescriptions.html), a security pattern in [FindSecBugs's list](https://find-sec-bugs.github.io/bugs.htm). Each says what can go wrong.
2. Change the code. Above, one generator kept for the class answers both findings:

   ```java
       private static final SecureRandom RANDOM = new SecureRandom();

       public static int roll() {
           return RANDOM.nextInt(6);
       }
   ```

3. Run the build again: `mvn -B -P soliscode-merge verify`. The quick build, `-P soliscode-iterate`, does not run this gate.

## A finding that is wrong

Sometimes the code is right and SpotBugs cannot see why. **Ask whoever owns your library first.** Once they agree, leave that one finding out with an annotation that names it and says why:

```java
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
…
    @SuppressFBWarnings(value = "COMMAND_INJECTION",
        justification = "The command is git, and its arguments come from this class alone")
    private static Process start(final List<String> arguments) throws IOException {
```

Put it on the smallest thing that holds the finding: a method, not its class. The annotation comes from a library the parent manages. Add it to the module, at `provided` scope, so that your users don't get it:

```xml
<dependency>
  <groupId>com.github.spotbugs</groupId>
  <artifactId>spotbugs-annotations</artifactId>
  <scope>provided</scope>
</dependency>
```

A module with a `module-info.java` also needs this line in it:

```java
requires static com.github.spotbugs.annotations;
```

[Checkstyle](checkstyle.md) checks each annotation, since a careless one hides more than it says: without a pattern it hides every finding. It must give:

- one or more full pattern names, each written out as a string: not a constant, not the start of a name, not a category such as `STYLE`;
- a justification that isn't blank;
- no `matchType`, which would make your users' builds warn.

Anything else fails at `validate`, from `suppression-finding`:

```text
[ERROR] …/src/main/java/com/soliscode/it/Forms.java:29:5: @SuppressFBWarnings must name each bug pattern in full, as string literals, with a justification and no matchType: @SuppressFBWarnings(value = "DM_EXIT", justification = "why"). [SuppressedBugPattern]
```

When the code changes and the finding is gone, SpotBugs reports the annotation itself, with a pattern whose name starts with `US_`. Remove the annotation.

## A large module

If SpotBugs runs out of memory, give it more, in megabytes, under `<build><plugins>` in the module's POM (it has 512 by default):

```xml
<plugin>
  <groupId>com.github.spotbugs</groupId>
  <artifactId>spotbugs-maven-plugin</artifactId>
  <configuration>
    <maxHeap>1024</maxHeap>
  </configuration>
</plugin>
```

## What you cannot switch off

The parent fixes the gate's settings. Its [gate guard](../09-glossary.md#gate-guard) fails the build at `validate` when your library:

- sets any `spotbugs.` property, on the command line, in the POM or in `.mvn/jvm.config`;
- has its own version of the plugin, or adds a dependency to it;
- changes the gate's execution, `soliscode-spotbugs`, or adds a setting that narrows it;
- has a file `soliscode/spotbugs-exclude.xml` in its root or in a module, which the plugin would read in place of the parent's.

`-DskipTests` does not skip this gate: it runs no tests. `-P '!spotbugs'` turns it off, and is on the list of what never to do ([Ground rules](../07-ground-rules.md#dont-turn-a-gate-off)).

## See also

- [The gates](README.md)
- [ErrorProne and NullAway](errorprone-nullaway.md), the gate that checks your source as it compiles.
- [bug-patterns-and-dependencies.md](../../design/reference/bug-patterns-and-dependencies.md): every setting, and what stays open.
