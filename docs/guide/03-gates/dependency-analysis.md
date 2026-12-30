# Dependency analysis

This page helps you fix a build that failed because your POM and your code disagree about which libraries you use.

## What it checks

**From the next release:** the parent has this gate. A library on 1.1.0 or earlier does not.

It compares the dependencies in each module's POM with the classes your compiled code refers to, and fails on two things:

| The build says | It means | What goes wrong without the gate |
|----------------|----------|----------------------------------|
| `Used undeclared dependencies found:` | Your code uses a library that you get only because another library brings it | The day that other library drops it, your code no longer compiles |
| `Unused declared dependencies found:` | Your POM names a library that no class refers to | Everyone who uses your library downloads it for nothing |

It runs at `verify`, in every module. The quick build, `-P soliscode-iterate`, does not run it.

JUnit needs nothing special. `junit-jupiter` in your POM is enough: the parent knows that it is the library that brings `junit-jupiter-api` and `junit-jupiter-params`, which your tests refer to.

## What a failure looks like

From the `dependency-undeclared-finding` [child project](../09-glossary.md#child-project), whose POM names `jackson-databind` and whose code also uses a class of `jackson-core`:

```text
[INFO] --- dependency:3.11.0:analyze-only (soliscode-dependency-analysis) @ dependency-undeclared-finding ---
[ERROR] Used undeclared dependencies found:
[ERROR]    com.fasterxml.jackson.core:jackson-core:jar:2.23.0:compile
…
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-dependency-plugin:3.11.0:analyze-only (soliscode-dependency-analysis) on project dependency-undeclared-finding: Dependency problems found -> [Help 1]
```

And from `dependency-unused-finding`, which names a library it never uses:

```text
[ERROR] Unused declared dependencies found:
[ERROR]    org.apache.commons:commons-lang3:jar:3.21.0:compile
```

## How to fix it

- **Used, not declared:** add it to the module's `<dependencies>`, with the scope at the end of the line. Keep that scope even if only your tests use the library: another library in your main code may need it. Give no version if [the parent manages it](../04-everyday-work.md#what-the-parent-manages). If it doesn't, stop using the class, or [ask for the library](../04-everyday-work.md#a-library-the-parent-does-not-manage).
- **Declared, not used:** remove it from the POM.

To see the answer without the rest of the build:

```bash
mvn -B test-compile dependency:analyze-only@soliscode-dependency-analysis
```

Give the name after the `@`. Without it the plugin does not know what the parent leaves out, and reports `junit-jupiter` too.

## A library that only looks unused

The gate reads compiled classes, so it cannot see a library that is loaded by name while the program runs, or one that gave your code only a constant, which the compiler copies in. A logging backend or a database driver is the usual case, and `runtime` scope does not change the answer. If removing the library would break something, **ask whoever owns your library**, then list it under `<build><plugins>` in the POM of the module that needs it, with a comment that says why. From `dependency-used`, which loads a class by its name:

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-dependency-plugin</artifactId>
  <executions>
    <execution>
      <id>soliscode-dependency-analysis</id>
      <configuration>
        <usedDependencies>
          <!-- loaded by name, in Answer -->
          <usedDependency>org.apache.commons:commons-lang3</usedDependency>
        </usedDependencies>
      </configuration>
    </execution>
  </executions>
</plugin>
```

Don't put it in the root POM of a library with several modules: the build fails in each module that does not declare the library, or that plainly uses it.

There is no such list for a library you use without declaring it. Declare it.

## What you cannot switch off

The parent fixes the gate's settings, so `-Dmdep.analyze.skip=true` and `-DfailOnWarning=false` change nothing. Its [gate guard](../09-glossary.md#gate-guard) fails the build at `validate` when your library:

- has its own version of the plugin, or adds a dependency to it;
- changes the parent's lists of what to leave out;
- adds a list of its own, such as `ignoredDependencies`, or sets `mdep.analyze.excludedClasses`.

Only `usedDependencies` is yours to set. Your own executions of the plugin, such as `copy` or `unpack`, are your own.

## See also

- [The gates](README.md)
- [The enforcer](enforcer.md), which checks that the versions of your dependencies agree.
- [bug-patterns-and-dependencies.md](../../design/reference/bug-patterns-and-dependencies.md#2-dependency-analysis): every setting, and what stays open.
