# API compatibility

This page helps you fix a build that failed because your change would break the people who use your library.

## What it checks

**From the next release:** the parent has this gate. A library on 1.1.0 or earlier does not.

It compares your module's public and protected classes and members with the module's last [release](../09-glossary.md#release) on [Maven Central](../09-glossary.md#maven-central). It fails on a change that would stop your users' code from working: code they have already compiled, or code they compile again.

| A change like this | Result |
|--------------------|--------|
| A public method, class or constructor removed or renamed, or its parameters or return type changed | Fails |
| A new method without a body, in an interface or an abstract class | Fails: every class that implements or extends it must add it |
| A new class, a new method with a body in a class, a new `default` or `static` method in an interface | Passes |
| Anything in a package named `internal`, or under one | Passes: it is not part of your API |

The tool is japicmp. It runs at `verify`, in each module with `src/main/java`. The quick build, `-P soliscode-iterate`, does not run it.

## Setting the release to compare with

Each module with main code names its last release, beside `jacoco.minimum.coverage`:

```xml
<soliscode.api.baseline>1.0.0</soliscode.api.baseline>
```

| Your module | Set it to |
|-------------|-----------|
| Has a release on Maven Central | That version |
| Has none yet | `none`: the gate then checks nothing |
| Is starting a new major version, such as `2.0-SNAPSHOT` after 1.0.5 | `none`, until 2.0.0 is released |

**Move it after each release**, in the commit that starts the next version. Nothing reminds you. Left at `none`, the gate goes on checking nothing. Left at an older release, it misses a break in anything you added since.

Push that commit once the release is on Maven Central. Until then the gate fails on every machine but the one that made the release. If yours failed before the release arrived, run the build once with `-U`: Maven remembers for a while that it did not find it.

Without the property the build fails at `validate`. From the `api-baseline-finding` [child project](../09-glossary.md#child-project):

```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin:3.7.0:enforce (soliscode-api-baseline) on project api-release: 
[ERROR] Rule 0: org.apache.maven.enforcer.rules.property.RequireProperty failed with message:
[ERROR] A module with main code sets soliscode.api.baseline, its last release on Maven Central, or
[ERROR]                         none (docs/design/reference/build-and-test.md in soliscode-parent, "What a child adds").
…
```

It also fails there for a value that is not a full version such as `1.0.0`, a version with another major number, and the version you are building. A version that is not on Maven Central fails later, at `verify`, with `The following artifacts could not be resolved`.

The first build downloads that release. After that the gate works offline.

## What a failure looks like

The `api-compatibility-finding` project removes a public method, `goodbye()`, that its release 1.0.0 had:

```text
[INFO] --- japicmp:1.1.0:cmp (soliscode-api-compatibility) @ api-release ---
…
[ERROR] Failed to execute goal com.github.siom79.japicmp:japicmp-maven-plugin:1.1.0:cmp (soliscode-api-compatibility) on project api-release: There is at least one incompatibility: com.soliscode.it.release.Greetings.goodbye():METHOD_REMOVED -> [Help 1]
```

The message names the member and what happened to it. Here, a method added to an interface, from `api-compatibility-source-finding`:

```text
[ERROR] Failed to execute goal com.github.siom79.japicmp:japicmp-maven-plugin:1.1.0:cmp (soliscode-api-compatibility) on project api-release: There is at least one incompatibility: com.soliscode.it.release.Greeter.leave(java.lang.String):METHOD_ADDED_TO_INTERFACE -> [Help 1]
```

The whole comparison, compatible changes too, is in the module's `target/japicmp/soliscode-api-compatibility.html`.

## How to fix it

- **You removed or changed something:** put it back. Keep the old method, mark it `@Deprecated`, and have it call the new one. Remove it in the next major version.
- **You added a method without a body:** give it one. In an interface, make it a `default` method.
- **The break is meant:** it belongs in a new major version. That is a decision for whoever owns your library. Once it is made, change your version (your `revision`, if you use one) to the new major one, such as `2.0-SNAPSHOT`, and set `soliscode.api.baseline` to `none` in every module with main code.

Then run the build again: `mvn -B -P soliscode-merge verify`.

## A package your users cannot see

A package that your `module-info.java` does not export is not part of your API, but the gate cannot know that. Name a new one `internal`, such as `com.soliscode.greeting.internal`, and the gate leaves it out. Renaming one you have already released does not help: its old classes are then gone, which is a break too. For that one, **ask whoever owns your library**, then list it under `<build><plugins>` in the module's POM, with a comment that says why:

```xml
<plugin>
  <groupId>com.github.siom79.japicmp</groupId>
  <artifactId>japicmp-maven-plugin</artifactId>
  <executions>
    <execution>
      <id>soliscode-api-compatibility</id>
      <configuration>
        <parameter>
          <excludes combine.children="append">
            <!-- not exported by module-info.java -->
            <exclude>com.soliscode.greeting.format</exclude>
          </excludes>
        </parameter>
      </configuration>
    </execution>
  </executions>
</plugin>
```

Give the whole name of the package. The entry covers the packages under it too, so a short one such as `com.soliscode` would leave out your library. Keep `combine.children="append"`: without it you replace the parent's list, and the build refuses that.

A change in a package left out, an `internal` one too, still fails if it reaches a public class outside it: for example, when a public class loses a method it inherited.

## What it does not see

The gate compares classes, not `module-info.java`. If you stop exporting a package, or remove a `requires transitive`, your users' builds break and the gate passes. Check a change to that file yourself.

It also cannot tell that a method does something different from before. Your tests do that.

## What you cannot switch off

`-Djapicmp.skip=true` does not skip the gate: the build refuses it. The [gate guard](../09-glossary.md#gate-guard) fails the build at `validate` when your library:

- sets any `japicmp.` property, on the command line, in the POM or in `.mvn/jvm.config`, or gives `-Dsoliscode.api.unreleased`;
- has its own version of the plugin, or adds a dependency to it;
- changes the gate's settings, or narrows them in any way but the package list above.

`-DskipTests` does not skip this gate: it runs no tests. `-P '!api-compatibility'` turns it off, and is on the list of what never to do ([Ground rules](../07-ground-rules.md#dont-turn-a-gate-off)).

## See also

- [The gates](README.md)
- [Architecture](architecture.md), the gate that keeps other libraries out of your `internal` packages.
- [api-compatibility-and-releases.md](../../design/reference/api-compatibility-and-releases.md#1-api-compatibility): every setting, and what stays open.
