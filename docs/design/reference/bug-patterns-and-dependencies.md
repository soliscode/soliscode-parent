# Bug patterns and dependency analysis

Built (#50). Two gates at `verify`: SpotBugs, with the FindSecBugs plugin, finds bug and security patterns in the compiled main code; `dependency:analyze-only` finds a dependency that is declared and not used, or used and not declared. The trial's numbers and the user's decisions are on #50 (2026-12-28 and 2026-12-29).

## 1. SpotBugs

The profile `spotbugs`, active in a module with `src/main/java`, declared after `architecture` and before `mutation`. SpotBugs 4.10.5 comes with `com.github.spotbugs:spotbugs-maven-plugin` 4.10.5.0; FindSecBugs is `com.h3xstream.findsecbugs:findsecbugs-plugin` 1.14.0. Both are LGPL. They are build tools: no child gets a dependency from them.

`soliscode-spotbugs` is an execution of two goals at `verify`: `spotbugs`, which analyses, then the plugin's `verify`, which fails the build on what it wrote. Not `check`: it forks `spotbugs` under an id of its own, so this execution's settings never reach the analysis (tried: it ran on the defaults, without FindSecBugs, and passed a module with a finding). It sets:

| Setting | Value | Why |
|---|---|---|
| `effort` | `Max` | the user's decision |
| `threshold` | `Medium` | medium confidence and up (the user's decision) |
| `excludeFilterFile` | `soliscode/spotbugs-exclude.xml` | from soliscode-build-tools, a plugin dependency at `${revision}`, as Checkstyle's rules are |
| `plugins` | FindSecBugs, at `${findsecbugs-plugin.version}` | the guard compares it with the installed literal, as for ErrorProne |
| `failOnError`, `failThreshold`, `maxAllowedViolations` | `true`, `Low`, `0` | any finding reported fails the build |
| `includeTests`, `skip`, `noClassOk` | `false` | main code alone |
| `nested` | `false` | it opens jars inside the classes directory, whose third-party code no annotation can suppress; subpackages are analysed without it |

The filter leaves out, for every child:

- `EI_EXPOSE_REP`, `EI_EXPOSE_REP2` and `CT_CONSTRUCTOR_THROW`, which object to ordinary library design (the user's decision);
- classes in a package with a part named `generated`, `artiogen` or `jmh_generated`, as the coverage gate does.

`-DskipTests` does not skip this gate: it runs no test.

### Leaving a finding out

`@SuppressFBWarnings(value = "<PATTERN>", justification = "<why>")` on the smallest element that holds the finding (the user's decision). SpotBugs reports one that nothing needs (`US`, tried). What it accepts is wider than that, all tried in the design review: with no `value`, an empty one or a regular expression it silences everything; `value` matches as a prefix, so `D` silences every `DM_` pattern; a category name silences the category; and any annotation whose name ends with `SuppressWarnings` or `SuppressFBWarnings` works, but Java's own.

So Checkstyle refuses (a new rule, the user's decision, main and test code alike):

- a `@SuppressFBWarnings`, qualified or not, without a `value` and a `justification` that is not blank, an ordinary string (a text block is refused, for a simple rule); escapes do not count, so `"\t"` is blank, and a reason written in escapes alone is refused; strings joined with `+` are allowed, any other expression is refused, since its value could be blank, and so is a comment between them, for a simple rule;
- a `value` that is not one or more string literals, each shaped as a full pattern name: upper-case words joined by underscores, or one of the three real patterns of another shape, `REDOS`, `ESync_EMPTY_SYNC` and `RpC_REPEATED_CONDITIONAL_TEST`; and not the categories of that shape, `BAD_PRACTICE`, `MT_CORRECTNESS` and `MALICIOUS_CODE`, nor the one abbreviation of that shape, `USELESS_STRING`, since SpotBugs matches a pattern's abbreviation too;
- `matchType`, with any value: `SuppressMatchType.EXACT` makes every consumer's compile warn (`unknown enum constant`) without any `-Xlint`, and `failOnWarning` makes that an error;
- `edu.umd.cs.findbugs.annotations.SuppressWarnings`, imported or qualified, and a star import of that package; and an import of any other class named `SuppressWarnings`;
- any other annotation whose name ends with either suffix, used or declared, Java's own `SuppressWarnings` apart.

Left to review: a partial name that has the shape (`ES_COMPARING`), a name that is also the start of a longer one (`EI_EXPOSE_REP`), and a suppression on a package or a large class.

The parent manages `com.github.spotbugs:spotbugs-annotations` 4.10.5, SpotBugs's version, in the property `spotbugs-annotations.version` (a name that starts `spotbugs.` would be refused by the gate's own guard). A child declares it at `provided` scope; a modular one adds `requires static com.github.spotbugs.annotations`. Its licence name, `GNU LESSER GENERAL PUBLIC LICENSE, Version 2.1`, is added to `license-merges.txt` as LGPL-2.1-only, which both licence lists allow already. It brings `jsr305` (Apache-2.0).

The annotation stays in the class file. Without `matchType`, a consumer without the jar compiles and documents cleanly under the parent's options (tried), but with `-Xlint:classfile` or `-Xlint:all` of its own it gets a warning, which `failOnWarning` makes an error. No child sets either today.

A suppression needs the user's approval, and is on the approval list. The hook cannot see one in code; a review looks for it.

## 2. Dependency analysis

`soliscode-dependency-analysis`, an execution of `analyze-only` in the base build, so in every module; the goal ignores `pom` and `ear` packaging. The plugin is the one the parent has, 3.11.0. It sets `failOnWarning` true, and `skip`, `ignoreNonCompile` and `ignoreUnusedRuntime` false, `ignoreAllNonTestScoped` true, `analyzer` `default`, and the parent's lists, moved from plugin level into the execution:

| List | Entries |
|---|---|
| `ignoredUnusedDeclaredDependencies` | as today: `junit-jupiter`, `soliscode-architecture`, `soliscode-performance-api` |
| `ignoredUsedUndeclaredDependencies` | `junit-jupiter-api` and `junit-jupiter-params`, which `junit-jupiter` brings (the user's decision) |

It covers unused and undeclared dependencies.

**The plugin's third check is off** (the user's decision, 2026-12-29; found by the guide's review, after the design's): it refuses `compile` scope for a dependency that only tests use. Where main code uses `jackson-databind` and a test alone uses `jackson-core`, no POM passed (tried): undeclared failed, `compile` failed this check, and at `test` scope the main code no longer compiled and the shipped licence gate no longer saw `jackson-core`. The plugin cannot tell that case from a plain test library at the wrong scope, which is left to review.

**An exception.** The analysis reads bytecode, so a dependency used by reflection, at run time or for an inlined constant looks unused. The module lists it in `usedDependencies`, in an execution of this id, with a comment that says why. It needs the user's approval and is on the approval list; the hook cannot see it (the user's decision). It answers "unused" alone: an undeclared dependency is always declared. The entry goes in the module's own POM, not a root that other modules inherit: the plugin fails on an entry the module does not declare, or that the analysis already sees used, so a stale one shows itself.

**By hand:** `mvn test-compile dependency:analyze-only@soliscode-dependency-analysis` gives the gate's answer. A plain `dependency:analyze` no longer reads the parent's lists, and reports `junit-jupiter` and the rest.

**A child's own ArchUnit rules.** The guide tells a child to declare `archunit-junit5`, a jar with no classes, which the gate reports unused, and what the rules use undeclared. A child declares `archunit` and `archunit-junit5-api` instead; `soliscode-architecture`, which the `architecture` profile adds, brings the engine. In a module with tests alone, which that profile leaves out, `archunit-junit5` stays, listed in `usedDependencies`: without it nothing runs the rules. The guide, `build-and-test.md`, `dependency-management.md` and the `architecture-own-rule*` projects change with it.

**No test classes, no answer.** With `-Dmaven.test.skip=true` the tests are not compiled, and test dependencies look unused. That flag is on the approval list already; `-DskipTests` compiles them.

## 3. The categories

Both run in the pre-merge and pre-release categories, in full. The iteration category binds them and their guards to `none`: they need a whole module, and what they find is not what a change in progress is checked for. The trial took 20 to 28 seconds a project, its build included. `release.sh` and `deploy.sh` run both again, as they do every gate but mutation.

## 4. The guard

`soliscode-guard-spotbugs`, in the profile, and `soliscode-guard-dependency-analysis`, in the base build, at `validate`. Each checks the plugin's version and dependencies, the execution's values and phase, and that no fixed setting is given twice or (#53) stands inside another element, as the other guards do. Also:

- **SpotBugs, the goals:** exactly `[spotbugs, verify]`. A child that names `verify` alone gets it first, and it then passes with nothing to read (`Output file does not exist!`; tried).
- **SpotBugs, the filter file:** the plugin looks in the directory Maven was started from, then the module's, before its class path, so a file `soliscode/spotbugs-exclude.xml` there would replace the parent's (tried). The guard refuses one in either, with `requireFilesDontExist`. The first was found by the code review: a root with no sources has no guard of its own. The guard reads that directory from `user.dir`, so it refuses `user.dir` as a POM or command-line property. "The module's" directory is that of its POM file, which flatten moves at `process-resources`: its property `flattenedPomFilename` put it beside a filter the guard had not seen, and the gate passed (the code review; tried). The parent now fixes the name. A child's own configuration of flatten, or another plugin that moves the POM file or writes a filter there after `validate`, stays open; none belongs in a child, and a review looks for it.
- **Checkstyle, the same hole** (found by the design review; fixed here by the user's decision): its plugin looks in the same places, and in every parent project's directory (the code review), so a file `soliscode/checkstyle.xml` in a module replaced the shared rules and the gate passed (tried). `soliscode-guard-checkstyle` refuses it in each, up to three parent levels; a file higher up, when Maven starts below it, stays open. It finds them from `user.dir` and `project.parent.basedir` (and a further parent's), so it refuses those as properties itself (Codex's code review): a module with tests alone has no SpotBugs guard. `user.dir` among the JVM's own options (`MAVEN_OPTS`, `.mvn/jvm.config`) stays open for both guards, since every JVM has that property and the guard cannot tell a changed one; a `-D` in `MAVEN_OPTS` is on the approval list, and one in `.mvn/jvm.config` is left to review. A child that has such a file removes it.
- **SpotBugs, properties and settings:** refuses every `spotbugs.*` property, in the POM, on the command line and in the JVM's. A parameter the parent leaves out would be read from one: `onlyAnalyze`, `omitVisitors`, `maxRank`, `excludeBugsFile` and others each narrow the gate. It refuses the same parameters in the configuration, at plugin level or in the execution: `onlyAnalyze`, `visitors`, `omitVisitors`, `chooseVisitors`, `includeFilterFile(s)`, `excludeFilterFiles`, `excludeBugsFile(s)`, `maxRank`, `userPrefs`, `pluginList`, `relaxed`, `jvmArgs`, `systemPropertyVariables`, `classFilesDirectory`, `timeout`, `spotbugsXmlOutputDirectory`, `spotbugsXmlOutputFilename`. A child may set `maxHeap` (512 MB by default) in the plugin's configuration: a large module may need more, and it narrows nothing.
- **Dependency analysis:** refuses `ignoredDependencies`, `ignoredPackagings` and `excludedClasses` in the configuration, any change to the two lists, and the property `mdep.analyze.excludedClasses`. It allows `usedDependencies`. A child's other executions of the plugin (`copy`, `unpack`) are its own.

Open, as for the other gates: `-P '!spotbugs'`, a child's configuration of the guard's own executions, and a filter file that a plugin of the child's writes after `validate`, as with `target/license/`.

**The approval list** gains: a `spotbugs.*` property; `mdep.analyze.*`, `-DfailOnWarning`, `-DignoreNonCompile` and `-DignoreUnusedRuntime`, though the parent fixes them; `-P '!spotbugs'`; `@SuppressFBWarnings`; `usedDependencies`; a plugin that writes `soliscode/spotbugs-exclude.xml`. **The approval hook** asks for the properties and the profile, with tests. Both were approved by the user on 2026-12-29.

## 5. This repository

- The rules jar has no `src/main/java`, so its POM binds SpotBugs itself, as `soliscode-architecture-spotbugs` with the same settings, and binds it to `none` in its own `soliscode-iterate` profile, as its coverage check. The profile's guard does not reach it. The dependency gate reaches it from the base build.
- The 13 SpotBugs findings here, in the performance gate's API and plugin, are fixed, or suppressed with the user's approval.
- The modules declare what they use. The parent manages seven more libraries at the versions the build resolves today (the user's decision): `archunit-junit5-api` (`archunit.version`), `maven-model` and `maven-artifact` (`maven-core.version`), `jackson-core` (`jackson.version`), `plexus-utils` 3.6.2, `org.eclipse.sisu.plexus` 1.1.2 and `javax.inject` 1. The rules jar lists `archunit-junit5` in `usedDependencies`: it brings the engine a child's gate runs on. No `usedDependencies` entry names a library that could simply be removed.

Child projects:

| Project | Shows |
|---|---|
| `spotbugs-finding` | a bug pattern and a FindSecBugs one, with every switch set at plugin level (`skip`, `failOnError`, `threshold`, `maxAllowedViolations`): fails on both |
| `spotbugs-suppressed` | none: a suppressed finding, the three patterns left out, and a finding in a generated package. Success; the module has a `module-info.java` with `requires static`, and a second module with `.errorprone` compiles against it without the annotation jar. Its `provided` dependency shows the new licence spelling |
| `suppression-finding` | each form the rule refuses, and good ones beside them, those three names included: Checkstyle reports each bad one alone |
| `guard-spotbugs-finding`, `-property-finding`, `-repeated-finding` | version, plugin dependency, narrowing settings, phase, reversed goals and a filter file of the child's own; a property from each source; a second `threshold` |
| `guard-checkstyle-root-file-finding`, `guard-spotbugs-root-file-finding` | the file at the root of a library of several modules: the module's guard refuses it |
| `spotbugs-filter-directory-finding` | flatten's `flattenedPomFilename` set, and a filter that matches everything where it points: the property changes nothing, and SpotBugs fails on the two findings |
| `guard-checkstyle-directory-finding` | `user.dir` and `project.parent.basedir`, as POM, command-line and JVM properties, in a module with tests alone: the Checkstyle guard refuses each |
| `guard-checkstyle-file-finding` | a `soliscode/checkstyle.xml` of the child's own, empty of rules: the guard refuses it |
| `dependency-unused-finding`, `dependency-undeclared-finding` | one of each, with the plugin's switches set: each fails on its own warning |
| `dependency-used` | none: a dependency the bytecode does not show, listed in `usedDependencies`, and one only a test uses, at `compile` scope since a main one needs it, seen by the shipped licence gate. Success |
| `guard-dependency-analysis-finding`, `-repeated-finding` | version, `ignoredDependencies`, a changed list, phase and property; a second `failOnWarning` |

`passing` runs both gates, and `category-iterate` shows both left out. `passing` declares managed libraries it does not use, so it lists them in `usedDependencies`. So do the other projects that must succeed and declare what they do not use (`license-spellings` and `license-shipped` among them); each is checked. The dependency gate comes from the base build, so it runs before a profile's gate at `verify`: a `*-finding` project for a gate there must be clean for it, or it would fail for the wrong reason.

## 6. What a child does when it moves

1. Fixes its SpotBugs findings, or suppresses one with the user's approval: 20 in soliscode-common and 146 in soliscode-test on 2026-12-28.
2. Declares what it uses and removes what it does not. Both of those pass today. With ArchUnit rules of its own, declares `archunit` and `archunit-junit5-api` in place of `archunit-junit5`.
3. Adds the approval list's entries to its `CLAUDE.md`.

## 7. What else changes

`CLAUDE.md` (the gates table, the approval list, whose entry on hand-written code in a generated package names SpotBugs too, "What a child cannot change" in short), `build-and-test.md`, `architecture.md` (sections 2, 4 and 5), `constitution.md` section 7, `categories.md` section 2.1, `dependency-management.md`, `licensing.md` if it lists the merges, `claude-plugin.md`'s hook table, `maven_timings.py`, the project file's review focus, `RELEASES.md`, and the user guide: a page for each gate, and the Checkstyle page for the new rule.
