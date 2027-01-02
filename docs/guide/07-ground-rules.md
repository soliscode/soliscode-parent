# Ground rules and asking for changes

This page helps you keep your library's build honest, and ask for a change when a rule of the parent is in your way.

The parent's [gates](09-glossary.md#gate) can't be switched off from your library: the switches that would do it are fixed in the [parent](09-glossary.md#parent), and setting them has no effect.

A few ways around a gate get past the parent's fixed switches, because Maven offers no way to close them or because a build sometimes has a real use for them. Each one below says what it does and why it's a problem.

**Since 0.1.4:** the parent's [gate guard](09-glossary.md#gate-guard) refuses some of them: the ones marked below, and a gate's plugin configured by your library itself ([Don't configure a gate's plugin yourself](#dont-configure-a-gates-plugin-yourself)). The build doesn't refuse the rest, `-DskipTests` and the profiles among them, so they are rules instead. On 0.1.3 and earlier, none of them is refused.

They apply to any build whose result you report as passing: before a merge, before a release of your library, and whenever you say "the build is green". A reviewer will ask you to remove any of them.

**Since 0.1.8:** if you work with Claude Code and the shared [plugin](09-glossary.md#plugin), its approval hook asks you before Claude runs a command with one of the command-line flags on this page, and shows you the rule. Approve it only if you mean to ([Claude Code: the shared plugin](10-claude-code.md)). It can't see your POM: the gate guard and the review cover what is there. **Since 1.2.0:** it asks before the flags of the mutation gate, SpotBugs, the dependency analysis and the API compatibility gate too, before `mutastic:ignore` unless it only proposes, and before an edit of `mutastic.yaml` or `.mutastic/ignores.yaml`. It also asks before an edit of the files that accept a known vulnerability or a secret: `osv-scanner.toml`, `.gitleaks.toml` and `.gitleaksignore`.

## Don't skip the tests or the coverage check

The coverage gate checks the data that JaCoCo's agent writes while the tests run. With no data, it logs `Skipping JaCoCo execution due to missing execution data file.` and passes without checking anything.

| Don't | What goes wrong |
|-------|-----------------|
| `-DskipTests` or `-Djacoco.skip=true` in a [full verify](09-glossary.md#verify) | No tests run, or they run without the agent. The coverage check has no data, and passes. **Since 0.1.9:** `-DskipTests` also skips the [architecture gate](03-gates/architecture.md). **Since 1.2.0:** and the [mutation gate](03-gates/mutation.md). **Since 0.1.15:** Claude asks before `-Dmaven.test.skip.exec=true` in a full verify too, which skips the tests as `-DskipTests` does. |
| `-DskipITs` in a full verify, or `-P '!soliscode-integration-test'` | **Since 0.1.19:** your [integration tests](04-everyday-work.md#integration-tests) don't run. Binding the parent's execution to `none` in a module that runs Failsafe itself is allowed while you move |
| `-Djacoco.check.skip=true` in a full verify | Skips the coverage check itself. It is there only for a build that runs no tests. |
| `-Dmaven.test.skip=true` | The tests aren't even compiled, so a broken test goes unnoticed, and coverage has no data. **Since 0.1.9:** it also skips the architecture gate. |
| `-Dmaven.test.failure.ignore=true` | A failing test no longer fails the build. |
| `-DforkCount=0`, or `-DargLine=…` on the command line | The tests run without JaCoCo's agent, so coverage passes on no data. **Since 0.1.4:** the build refuses both. |
| `-Djacoco.haltOnFailure=false` | Would make the coverage check report instead of fail. The parent fixes it, but setting it still says you meant to. |
| `-Djacoco.minimum.coverage=…` on the command line | Lowers the line coverage your module must keep, for that build, down to `0`. **Since 0.1.8:** on the approval list, so the plugin's approval hook asks you before Claude runs it, as for the flags above. |
| `-Dmutation.minimum.score=…` on the command line | **Since 1.2.0:** lowers the mutation score your module must keep, for that build. |
| `-Dsoliscode.mutation.base=…` on the command line | **Since 1.2.0:** changes what a merge build compares your branch with. |
| `-Dmutastic.…` in a build that counts | **Since 1.2.0:** would change what the [mutation gate](03-gates/mutation.md) measures. The build refuses it. |
| `-Dspotbugs.…` | **Since 1.2.0:** would skip or narrow [SpotBugs](03-gates/spotbugs.md). The build refuses it. |
| `-Dmdep.analyze.…`, `-DfailOnWarning=…`, `-DignoreNonCompile=…` or `-DignoreUnusedRuntime=…` | **Since 1.2.0:** would skip or narrow the [dependency analysis](03-gates/dependency-analysis.md). The build refuses `mdep.analyze.excludedClasses`. The parent fixes the others, so they change nothing. |
| `-Djapicmp.…`, `-Dsoliscode.api.unreleased=…` or `-Dsoliscode.api.baseline=…` on the command line | **Since 1.2.0:** would skip the [API compatibility gate](03-gates/api-compatibility.md), narrow it, or change the release it compares with. The build refuses the first two. |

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

**Since 0.1.4:** the build refuses a Surefire `<argLine>` without `@{argLine}`, and a `<forkCount>` of 0.

**Since 0.1.6:** it also refuses each of them written with an attribute, such as `<argLine combine.self="override">`.

## Don't turn a gate off

Checkstyle, ErrorProne and NullAway, the coverage check, the licence gate and, **since 0.1.9**, the architecture gate (switched on by `src/main/java`) each run in a Maven profile that the parent switches on when your module has the files it checks (`src/main/java`, `src/test/java`, `.errorprone`, and, **since 0.1.11**, `.performance`). Switching that profile off on the command line turns the gate off, and nothing in the parent can stop it. **Since 1.2.0:** the same goes for the mutation gate, SpotBugs and the API compatibility gate, switched on by `src/main/java`. The enforcer, Javadoc and (since 1.2.0) the dependency analysis have no profile to switch off.

**Since 0.1.19:** except under `-P soliscode-iterate`, the quick build, which leaves Javadoc, the enforcer's other rules and (since 1.2.0) the dependency analysis to the merge build and can install nothing ([Lighter builds](04-everyday-work.md#lighter-builds)). A green quick build is not a green build in the sense of this page.

| Don't | What it turns off |
|-------|-------------------|
| `-P '!checkstyle-main'` or `-P '!checkstyle-test'` | Checkstyle, on main or test code |
| `-P '!error-prone'` | ErrorProne and NullAway |
| `-P '!coverage'` | The coverage check |
| `-P '!license-main'` or `-P '!license-test'` | The licence gate |
| `-P '!architecture'` | **Since 0.1.9:** the architecture gate |
| `-P '!mutation'` | **Since 1.2.0:** the [mutation gate](03-gates/mutation.md) |
| `-P '!spotbugs'` | **Since 1.2.0:** [SpotBugs](03-gates/spotbugs.md) |
| `-P '!api-compatibility'` | **Since 1.2.0:** [API compatibility](03-gates/api-compatibility.md) |
| `-P '!performance'` | **Since 0.1.11:** the [performance gate](03-gates/performance.md), in a module with `.performance` |
| `-Xep:<Check>:OFF`, `-Xep:<Check>:WARN` or `-XepAllErrorsAsWarnings` in a compiler argument, or `-nowarn` | One ErrorProne check, or all of them, demoted or off; `-nowarn` hides every ErrorProne warning. **Since 0.1.4:** the build refuses them. |
| `-Denforcer.rules=…` | **Since 0.1.4:** nothing, and the build refuses it. On 0.1.3 and earlier it replaced the enforcer's rules with your own list. |

Don't use the plain skip switches either: `-Dcheckstyle.skip=true`, `-Dmaven.javadoc.skip=true`, `-Denforcer.skip=true`. The gates ignore them, but a plugin goal you run by hand (`mvn checkstyle:check`) does read them, and in a build they only show that someone tried.

Putting any of these in `MAVEN_OPTS`, `JAVA_TOOL_OPTIONS`, `_JAVA_OPTIONS` or `JDK_JAVA_OPTIONS` is the same as typing them, and is just as much against the rules. It is also harder to see.

## Don't change a performance baseline without approval

**Since 0.1.11:** a [baseline](09-glossary.md#baseline) of the [performance gate](03-gates/performance.md) decides what counts as a regression. Record, update, accept or remove one, with `mvn soliscode-performance:baseline` or any other way (an edit, `git rm`, `git checkout`), only with approval, and review the change before you commit it. If you work with Claude Code, the plugin's approval hook asks you before a `baseline` command, an edit of a file under `src/performance/baselines/`, or a shell command that writes to that directory by name; it does not see every command that could change one, and the rule holds for those too.

## Don't narrow what a gate checks

Some plugin settings don't turn a gate off; they make it look at less. On 0.1.3 and earlier the gate still ran and still reported success, so nobody reading the build can tell. Don't set any of these, as a property, a `-D`, or in your own plugin configuration.

**Since 0.1.4:** the build fails on each of these, and on the others listed in [build-and-test.md, "What a child cannot change"](../design/reference/build-and-test.md#what-a-child-cannot-change), such as Checkstyle's inline `checkstyleRules` and Javadoc's `sourcepath`.

| Gate | Settings that narrow it |
|------|-------------------------|
| Checkstyle | `includes`, `excludes`, `suppressionsLocation`, `violationIgnore` |
| The enforcer | `rulesToSkip` |
| Javadoc | `excludePackageNames`, `skippedModules` |
| Coverage | `includes`, `excludes` |
| Licences | `includedTypes`, `missingLicensesFileArtifact` |

**Since 0.1.17:** to leave packages or modules out of your *published* Javadoc, set the parent's two properties instead ([Publishing your Javadoc](04-everyday-work.md#publishing-your-javadoc)); they do not change what the Javadoc gate checks.

**Since 1.2.0:** the [mutation gate](03-gates/mutation.md) can be narrowed in ways the build does not refuse: an entry in `mutastic.yaml` or `.mutastic/ignores.yaml`, and `@DoNotMutate`, `@CoverageIgnore` or `@Generated` on code you wrote. Add one only with the approval of whoever owns your library.

**Since 1.2.0:** the same approval goes for a `@SuppressFBWarnings`, which leaves a [SpotBugs](03-gates/spotbugs.md#a-finding-that-is-wrong) finding out, and for a library listed in `usedDependencies`, which the [dependency analysis](03-gates/dependency-analysis.md#a-library-that-only-looks-unused) then takes as used. It goes too for a package you leave out of the [API compatibility gate](03-gates/api-compatibility.md#a-package-your-users-cannot-see), and for a `soliscode.api.baseline` of `none`, or older than your last release, where there is a newer one to name.

**Since 1.2.0:** the same approval goes for an entry in `osv-scanner.toml`, which accepts a [known vulnerability](03-gates/vulnerabilities.md#accepting-a-finding), and in `.gitleaks.toml` or `.gitleaksignore`, which says that something is [not a secret](03-gates/secrets.md#it-is-not-a-secret). Don't change the files you copied, `scripts/checks.sh` and `scripts/checks/`: a change you need belongs in the parent.

**Since 0.1.6:** don't put code you write in a package with a part named `generated`, `artiogen` or `jmh_generated`. Those names belong to code generators, and the coverage check leaves those packages out ([Coverage](03-gates/coverage.md#generated-code-is-not-counted)), so your code there would not be measured. Since 1.2.0, SpotBugs leaves them out too. Nothing in the build stops it.

Two less obvious ones, both for the licence gate: a plugin of your own that writes files under `target/license/`, and a `<build><directory>` moved outside `target/`. Either can put a licence file in front of the gate before it runs.

**Since 0.1.9:** the same for the architecture gate: a plugin of your own that writes under `target/soliscode-architecture/`, a `-javaagent` in Surefire's `argLine`, Surefire's `jvm` or `environmentVariables` changed to reach the gate's JVM, and `soliscode-architecture` declared again in your POM with exclusions. Don't put code other than test support in a test package (`com.soliscode.test…`, `com.soliscode.<library>.test…`, or the same under `org.soliscode`): the gate lets it use JUnit, AssertJ and Mockito. And the generated package names above are left out of the architecture gate too.

If a rule flags code you believe is right, don't hide it from the gate. Ask for the rule to change (below).

## Don't configure a gate's plugin yourself

A library moved from an older build often brings its own configuration of a plugin the parent runs as a gate: its own Checkstyle version and rules file, its own enforcer rules, its own JaCoCo version. Maven lets your POM's settings win over the parent's, so without a check the gate would run with your library's settings and still report success.

**Since 0.1.4:** the parent's [gate guard](09-glossary.md#gate-guard) fails the build at `validate` when your library changes a gate this way. That is, when your POM sets:

- a gate plugin's version, in `pluginManagement`, `plugins` or a property of the parent's (such as `maven-checkstyle-plugin.version` or `checkstyle.version`);
- the plugin's dependencies;
- one of the settings that decides what the gate checks, in an execution with the gate's id (the ids start with `soliscode-`, except ErrorProne's, which is the compiler's `default-compile`, and Surefire's `default-test`, which the coverage gate reads). At plugin level such a setting is ignored: the parent's value in the gate's execution wins (except the enforcer's `skip` and `fail`, which the guard refuses at plugin level too);
- a setting that narrows a gate (an `excludes`, a suppressions file), anywhere: at plugin level, in an execution, or as a property;
- another phase for an execution with the gate's id, such as `<phase>none</phase>`, which would unbind the gate;
- **Since 0.1.6:** a setting the parent fixes, given twice in an execution with the gate's id: a second element after one with the parent's value, or one added with `combine.children="append"` on the execution's `<configuration>`. Maven keeps both, and the plugin reads the last, so yours would replace the parent's.
- **From the next release:** a setting the parent fixes, moved inside another element in an execution with the gate's id. The plugin reads a setting only directly under `<configuration>`, so the gate would run without the parent's value.
- **From the next release:** a second `error_prone_core` or `nullaway` in `default-compile`'s `annotationProcessorPaths`, at any version. Maven takes the newer of two, so ErrorProne or NullAway could run at a version the parent did not choose.
- **From the next release:** a processor path (`-processorpath` or `--processor-path`) in `default-compile`'s compiler arguments, which would replace the parent's, with its ErrorProne and NullAway; `--processor-module-path`, which the compiler rejects beside the parent's path; an argument file (`@file`), which the guard can't read; and text directly in `<compilerArgs>`, at plugin level too, which Maven reads in place of the parent's arguments.
- **Since 0.1.9:** a `rules` list of your own in the coverage check's execution, even one that only adds a rule: Maven merges it into the parent's two rules by position, so it would drop the parent's, change them, or add yours to the gate. At plugin level a `rules` list is ignored by the gate's check if it only repeats what the parent's rules have, and refused if it adds anything they lack.

The message names the gate and what to remove. The full list for each gate is in [build-and-test.md, "What a child cannot change"](../design/reference/build-and-test.md#what-a-child-cannot-change).

To fix it, remove your library's version, dependencies and settings for that plugin. What you can still do:

- **Add an execution of your own**, with an id of your own, to run extra checks beside the gate, such as a Checkstyle execution with a rules file of your library's, or a JaCoCo `check` execution with a stricter coverage rule ([Coverage](03-gates/coverage.md#each-methods-missed-complexity) shows one). Put everything it needs (its rules file, its excludes) inside that execution. At plugin level, a narrowing setting such as its excludes would reach the gate too, and the build would fail.

  ```xml
  <plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-checkstyle-plugin</artifactId>
    <executions>
      <execution>
        <id>venue-rules</id>
        <phase>validate</phase>
        <goals>
          <goal>check</goal>
        </goals>
        <configuration>
          <configLocation>venue-checkstyle.xml</configLocation>
        </configuration>
      </execution>
    </executions>
  </plugin>
  ```

  It runs with the parent's plugin version and Checkstyle engine, so it cannot add a jar of extra checks.
- **Set what doesn't change what a gate checks**, such as Javadoc's `doctitle` or the compiler's `parameters`.
- **Add an annotation processor** beside ErrorProne's, in `default-compile`, appended:

  ```xml
  <plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-compiler-plugin</artifactId>
    <executions>
      <execution>
        <id>default-compile</id>
        <configuration>
          <annotationProcessorPaths combine.children="append">
            <path>
              <groupId>org.projectlombok</groupId>
              <artifactId>lombok</artifactId>
              <version>1.18.46</version>
            </path>
          </annotationProcessorPaths>
        </configuration>
      </execution>
    </executions>
  </plugin>
  ```

Lombok also needs its own `provided` dependency, for your code to compile against its annotations.

**Since 0.1.6:** put `combine.children="append"` on the list element, as here, never on the execution's `<configuration>`, where the guard refuses it if it adds a setting the parent fixes.

The guard cannot stop a POM that configures the guard's own executions, `soliscode-guard` and `soliscode-guard-<gate>`; that turns it off, and is against these rules like the others on this page.

## Don't use a system-scope dependency

A `system`-scope dependency points at a jar file on disk. The licence gate can't check it, since a bare jar has no POM naming its licence, so the [enforcer](03-gates/enforcer.md) refuses one in every module, including one that arrives through another dependency:

```text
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

## Don't move a shipped dependency out of its scope

**Since 0.1.19:** the [licence gate](03-gates/licences.md#strong-copyleft-in-what-you-ship) refuses a strong-copyleft licence in what your library ships, its `compile` and `runtime` dependencies. Don't give a dependency that another one brings a `provided` or `test` scope in your own `<dependencyManagement>` to get past it. Your build would pass, but your published POM still brings the dependency at `compile` to every application that uses your library, since Maven reads only the application's own dependency management. Replace the library that brings it, or ask for the rule to change (below).

## Asking for a change

When a rule is in your way, ask for the parent to change. Each request is an issue in soliscode-parent: [github.com/soliscode/soliscode-parent/issues](https://github.com/soliscode/soliscode-parent/issues). Give it a title that says what you want, such as "Licence exception for com.example:widgets:2.1.0".

Some changes are the **[project owner](09-glossary.md#owner)'s decision**, because they change what every library builds with:

- a new [managed](09-glossary.md#managed-version) library;
- a gate made stricter or looser, which includes a licence exception, since it lets a dependency through;
- a Checkstyle rule, or another check, added or removed;
- anything every library must act on when it moves to the next release, such as a new required property or file.

Once a change is made, it reaches your library in the parent's next [release](09-glossary.md#release). Until then, your library keeps building with the release it names. [Moving to a new release](05-new-release.md) says how to take it.

### A licence exception

For a dependency the licence gate refuses although its licence is open source: its POM names no licence, or names it in a way the parent doesn't recognise, or leaves out an allowed licence its project also offers it under. Put in the issue:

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
