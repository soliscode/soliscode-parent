# Ground rules and asking for changes

This page helps you keep your library's build honest, and ask for a change when a rule of the parent is in your way.

The parent's [gates](09-glossary.md#gate) can't be switched off from your library: the switches that would do it are fixed in the [parent](09-glossary.md#parent), and setting them has no effect. A few ways around a gate are left open, because Maven offers no way to close them or because a build sometimes has a real use for them. The build doesn't refuse these, so they are rules instead. Each one below says what it does and why it's a problem.

They apply to any build whose result you report as passing: before a merge, before a release of your library, and whenever you say "the build is green". A reviewer will ask you to remove any of them.

## Don't skip the tests or the coverage check

The coverage gate checks the data that JaCoCo's agent writes while the tests run. With no data, it logs `Skipping JaCoCo execution due to missing execution data file.` and passes without checking anything.

| Don't | What goes wrong |
|-------|-----------------|
| `-DskipTests` or `-Djacoco.skip=true` in a [full verify](09-glossary.md#verify) | No tests run, or they run without the agent. The coverage check has no data, and passes. |
| `-Djacoco.check.skip=true` in a full verify | Skips the coverage check itself. It is there only for a build that runs no tests. |
| `-Dmaven.test.skip=true` | The tests aren't even compiled, so a broken test goes unnoticed, and coverage has no data. |
| `-Dmaven.test.failure.ignore=true` | A failing test no longer fails the build. |
| `-DforkCount=0`, or `-DargLine=…` on the command line | The tests run without JaCoCo's agent, so coverage passes on no data. |
| `-Djacoco.haltOnFailure=false` | Would make the coverage check report instead of fail. The parent fixes it, but setting it still says you meant to. |

`-DskipTests` is fine in a build that doesn't claim the gates passed, such as `mvn -B -DskipTests install` to put a module in your local repository and try something out.

**Extra JVM flags for your tests.** A plain `<argLine>` in your own Surefire configuration replaces the JaCoCo agent, and the coverage check then passes on no data. Put the flags in the `argLine` property instead, which JaCoCo adds its agent to:

```xml
<properties>
  <argLine>--add-opens java.base/java.lang=ALL-UNNAMED</argLine>
</properties>
```

or keep the agent explicitly with `@{argLine}`:

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-surefire-plugin</artifactId>
  <configuration>
    <argLine>@{argLine} --add-opens java.base/java.lang=ALL-UNNAMED</argLine>
  </configuration>
</plugin>
```

## Don't turn a gate off

Checkstyle, ErrorProne and NullAway, the coverage check and the licence gate each run in a Maven profile that the parent switches on when your module has the files it checks (`src/main/java`, `src/test/java`, `.errorprone`). Switching that profile off on the command line turns the gate off, and nothing in the parent can stop it. The enforcer and Javadoc run in every build, with no profile to switch off.

| Don't | What it turns off |
|-------|-------------------|
| `-P '!checkstyle-main'` or `-P '!checkstyle-test'` | Checkstyle, on main or test code |
| `-P '!error-prone'` | ErrorProne and NullAway |
| `-P '!coverage'` | The coverage check |
| `-P '!license-main'` or `-P '!license-test'` | The licence gate |
| `-Xep:<Check>:OFF`, `-Xep:<Check>:WARN` or `-XepAllErrorsAsWarnings` in a compiler argument | One ErrorProne check, or all of them, demoted or off |
| `-Denforcer.rules=…` | Replaces the enforcer's rules with your own list |

Don't use the plain skip switches either: `-Dcheckstyle.skip=true`, `-Dmaven.javadoc.skip=true`, `-Denforcer.skip=true`. The gates ignore them, but a plugin goal you run by hand (`mvn checkstyle:check`) does read them, and in a build they only show that someone tried.

Putting any of these in `MAVEN_OPTS`, `JAVA_TOOL_OPTIONS`, `_JAVA_OPTIONS` or `JDK_JAVA_OPTIONS` is the same as typing them, and is just as much against the rules. It is also harder to see.

## Don't narrow what a gate checks

Some plugin settings don't turn a gate off; they make it look at less. The gate still runs and still reports success, so nobody reading the build can tell. Don't set any of these, as a property, a `-D`, or in your own plugin configuration:

| Gate | Settings that narrow it |
|------|-------------------------|
| Checkstyle | `includes`, `excludes`, `suppressionsLocation`, `violationIgnore` |
| The enforcer | `rulesToSkip` |
| Javadoc | `excludePackageNames`, `skippedModules` |
| Licences | `includedTypes`, `missingLicensesFileArtifact` |

Two less obvious ones, both for the licence gate: a plugin of your own that writes files under `target/license/`, and a `<build><directory>` moved outside `target/`. Either can put a licence file in front of the gate before it runs.

If a rule flags code you believe is right, don't hide it from the gate. Ask for the rule to change (below).

## Don't use a system-scope dependency

A `system`-scope dependency points at a jar file on disk. The licence gate can't check it, since a bare jar has no POM naming its licence, so the [enforcer](03-gates/enforcer.md) refuses one in every module, including one that arrives through another dependency:

```
[ERROR] Rule 3: org.apache.maven.enforcer.rules.dependency.BannedDependencies failed with message:
[ERROR] A system-scope dependency is not allowed: the licence gate cannot check it
[ERROR]                     (docs/design/reference/build-and-test.md in soliscode-parent, "Licenses"). Depend on an artifact
[ERROR]                     from a repository instead.
[ERROR] com.soliscode.it:system-scope-finding:jar:1
[ERROR]    com.soliscode.it:system-scoped:jar:1 <--- banned via the exclude/include list
```

Depend on the library from Maven Central instead. If it isn't there, ask (below).

## Don't keep a licence list or exception of your own

The [licence gate](03-gates/licences.md) reads one allowed list, one set of licence spellings and one set of exceptions, all from the parent. Your library adds none of its own: no `src/license/THIRD-PARTY.properties`, no licence merges, no overrides. The parent shuts most of them out anyway: it never reads your `src/license/THIRD-PARTY.properties` (the one it reads instead, under `target/license/`, is a file nothing writes, which is why the rule above warns against a plugin that writes there), it fails the build on a `licenseMergesFile` or `overrideFile` set beside its own lists, and it replaces inline `licenseMerges` with its own.

The reason is that whether a dependency is acceptable is decided once, for every SolisCode library, with the reason written down beside it. An exception kept in one library would let in a dependency that nobody else checked.

## Asking for a change

When a rule is in your way, ask for the parent to change. Each request is an issue in soliscode-parent: [gitlab.com/soliscode/soliscode-parent/-/issues](https://gitlab.com/soliscode/soliscode-parent/-/issues). Give it a title that says what you want, such as "Licence exception for com.example:widgets:2.1.0".

Some changes are the **[project owner](09-glossary.md#owner)'s decision**, because they change what every library builds with:

- a new [managed](09-glossary.md#managed-version) library;
- a gate made stricter or looser, which includes a licence exception, since it lets a dependency through;
- a Checkstyle rule, or another check, added or removed;
- anything every library must act on when it moves to the next release, such as a new required property or file.

Once a change is made, it reaches your library in the parent's next [release](09-glossary.md#release). Until then, your library keeps building with the release it names. [Moving to a new release](05-new-release.md) says how to take it.

### A licence exception

For a dependency the licence gate refuses although its licence is open source: its POM names no licence, or names it in a way the parent doesn't recognise. Put in the issue:

- the dependency's coordinates, with the exact version (`groupId:artifactId:version`): an exception covers that one version, so a new version is checked again;
- the gate's output, copied from your build (the `License: '…' used by …` or `There is 1 dependency with no license` lines);
- the licence it is really under, as its SPDX identifier (`Apache-2.0`, `MIT`), and where you confirmed it: a link to the licence file in the project's source, or its website;
- which library needs it, and why: what you use it for, and whether there is another library you could use instead.

A licence that isn't OSI-approved is not something an exception can fix. Only OSI-approved licences are allowed. Changing that is the owner's decision, asked for as a rule change ([A rule added, removed or changed](#a-rule-added-removed-or-changed)).

### A new managed library, or a new version

The parent sets the version of every third-party library the SolisCode libraries use, so you name them without versions ([Everyday work](04-everyday-work.md)). Adding a library is the owner's decision; moving one to a new version is an ordinary request, which the parent's maintainers handle. For either, put in the issue:

- the coordinates and the version you want;
- its licence;
- which library needs it, and what for;
- for a new library, the alternatives you considered, and why this one;
- for a new version, what changes in its release notes that a library would notice.

### A rule added, removed or changed

For a Checkstyle rule, an ErrorProne check, a Javadoc setting, or any other gate. Put in the issue:

- the rule, by the name the build prints in brackets (`[AvoidStarImport]`, `[ReferenceEquality]`);
- a short example of the code, and the build's output for it, copied as it printed;
- what you want: the rule added, removed or changed, and how;
- why: what goes wrong with the rule as it is, or what the new rule would catch;
- which libraries it would affect, and roughly how much code would need changing.

## See also

- [The gates](03-gates/README.md)
- [Troubleshooting](06-troubleshooting.md)
- [build-and-test.md, "Flags never to use"](../design/reference/build-and-test.md#flags-never-to-use), the full list, for maintainers
- [build-and-test.md, "Licenses"](../design/reference/build-and-test.md#licenses), how the licence gate works in detail
- [dependency-management.md, "Adding a managed dependency"](../design/reference/dependency-management.md#adding-a-managed-dependency)
