# API compatibility, the release SBOM and reproducible builds

Built (#51). One gate at `verify`: japicmp compares each module's public API with its last release, and an incompatible change fails unless the major version changed. Two release steps: an aggregate SBOM attached to what is deployed, and a second build of each release that must give the same files. The user's decisions and the trials are on #51 (2026-12-29).

## 1. API compatibility

The profile `api-compatibility`, active in a module with `src/main/java`, declared after `spotbugs` and before `mutation`. The plugin is `com.github.siom79.japicmp:japicmp-maven-plugin` 1.1.0 (Apache-2.0).

### The baseline

Each module with main code sets `soliscode.api.baseline` (the user's decision): its last release on Maven Central, such as `1.0.0`, or `none`.

| Value | Meaning |
|---|---|
| `X.Y.Z` | the release the gate compares with. Its major is the module's own, and it is not the version being built |
| `none` | not checked: no release of this module in this major version. It becomes a version at the first one |
| not set, or another form | the build fails at `validate` |

**Why a property.** japicmp can find the last release itself, but not here: its range is `(,${project.version})`, which at `1.0-SNAPSHOT` leaves out 1.0.0, and with nothing found it passes (tried: it passed a module whose whole API was gone). Its semantic-version mode cannot read `1.0-SNAPSHOT` and passes too (tried). A named version also needs no lookup: the jar is fetched once, then the build works offline, and an old tag always compares with the same release.

**A new major version.** At `2.0-SNAPSHOT` a baseline of `1.0.5` fails the guard, whose message says to set `none` until 2.0.0 is released. That is how "unless the major version changed" is met.

**After each release** the property moves to it. Here `release.sh` does it (section 3). A library's own release script does the same, or a person does. One left behind still holds the library to that older release, but misses a break in API added since; one left at `none` misses every break. No check sees either.

A baseline that cannot be resolved fails the build (tried), so a typing mistake, or a first build offline, never passes unchecked.

### The execution

`soliscode-api-compatibility`, goal `cmp`, at `verify`:

| Setting | Value | Why |
|---|---|---|
| `skip` | `${soliscode.api.unreleased}` | true for `none` alone; see below |
| `oldVersion` | the module's own group and artifact, at `${soliscode.api.baseline}` | |
| `newVersion` | the file `${project.build.directory}/${project.build.finalName}.jar` | by default the plugin asks for an artifact of the module's packaging, which a `maven-plugin` module does not have, and fails (tried) |
| `breakBuildOnBinaryIncompatibleModifications`, `breakBuildOnSourceIncompatibleModifications` | `true` | either kind fails |
| `ignoreMissingOldVersion`, `ignoreMissingNewVersion` | `false` | the first is true by default |
| `accessModifier` | `protected` | public and protected members are API |
| `resolveSeparateClassPaths` | `true` | the old jar is read with its own dependencies, so one removed since does not stop the comparison |
| `excludes` | `*.internal` | with its subpackages; see below |

New classes, methods, and default or static interface methods are compatible. A new abstract method in an interface is not: it breaks those who implement it.

**`none`.** The plugin has no condition of its own, so two executions of `build-helper-maven-plugin` 3.9.0 (MIT), `soliscode-api-version` and `soliscode-api-unreleased`, goal `regex-property`, turn the baseline into `soliscode.api.unreleased`: a version to `false`, then `none` to `true`. They run at `post-integration-test`, the phase before `verify`: before the gate, whatever order a child's plugins are in, and after almost anything that could set the property to another value, which they replace. Without them the gate would compare in every module, one at `none` included.

### What is not API

- A package named `internal`, and those under it, in every library. The architecture gate already keeps other libraries' code out of one.
- A package a library lists, with a reason in a comment and the user's approval (the user's decision). It is for one that `module-info.java` does not export, which japicmp cannot see. soliscode-common has one today: `common.collection.view.filter` has lost public methods since 1.0.0.

```xml
<execution>
  <id>soliscode-api-compatibility</id>
  <configuration>
    <parameter>
      <excludes combine.children="append">
        <!-- not exported by module-info.java -->
        <exclude>com.soliscode.common.collection.view.filter</exclude>
      </excludes>
    </parameter>
  </configuration>
</execution>
```

An entry leaves out its subpackages too, so a short one such as `com.soliscode` would leave out the library: a review looks at what each covers. A change in such a package that reaches exported API, such as a lost superclass method, still fails (`breakBuildIfCausedByExclusion` stays true).

### What it does not see

`module-info.java`. A library that stops exporting a package, or drops a `requires transitive`, breaks its modular users with every class unchanged, and japicmp compares classes alone (found by Codex's design review; the user accepted the limit on #51, 2026-12-29). A review of a change to `module-info.java` looks for it.

### The guard

`soliscode-guard-api-compatibility`, at `validate`, built as the other guards are (version, plugin dependencies, phase, goals, fixed settings, none given twice). Also:

- **The elements that hold the settings** count as fixed: `parameter`, `oldVersion`, `newVersion`, `dependency`, `file` and `excludes` each appear once. A second `parameter`, appended, would be the one the plugin reads, with its own defaults (found by the design review). `oldVersion` and `newVersion` are matched whole: a `systemPath` in the first would name the file to compare with.
- **The baseline**, in an execution of its own, `soliscode-api-baseline`: the three rules of the table above. The major is read as `project.artifact.selectedVersion.majorVersion` (tried).
- **The two helper executions:** their goal, phase and configuration. The plugin's version is not held, since libraries use it for generated sources: soliscode-market pins 3.6.0. An older one still has the goal, or fails.
- **`excludes`:** the parent's entry first, then plain package names only: no wildcard, class or member.
- **Each setting where the plugin reads it**, a direct child of the configuration or of `parameter`. One moved elsewhere, with `combine.self="override"` on what held it, would satisfy a search of the whole configuration while the plugin takes its default for most of them (found by Codex's code review). A self-closed `<parameter/>` holds none, so settings beside it do not count (found by the stand-in's).
- **Any name with a hyphen** is refused in the configuration. Maven reads `only-binary-incompatible` inside `parameter` as `onlyBinaryIncompatible`, so the names below would not catch it (found by the code review).
- **Refused in the configuration:** `includes`, `onlyBinaryIncompatible`, `overrideCompatibilityChangeParameters`, `postAnalysisScript` (it can edit the result), `includeModules`, `excludeModules`, `packagingSupporteds`, `ignoreMissingClasses`, `ignoreMissingClassesByRegularExpressions`, `ignoreMissingOptionalDependency`, `ignoreNonResolvableArtifacts`, `breakBuildIfCausedByExclusion`, `excludeExclusively`, `includeExclusively`, `oldVersions`, `newVersions`, `dependencies`, `oldClassPathDependencies`, `newClassPathDependencies`, and the semantic-version switches.
- **Refused as properties:** every `japicmp.*`, in the POM, on the command line and among the JVM's; and `soliscode.api.unreleased` in the last two, which win over the value the helpers set. One in the POM is refused through the gate's configuration, into which Maven writes its value; the guard's list of POM properties cannot name it, since the helpers set that property and the guards run again when the mutation gate forks the lifecycle.

Open, as for the other gates: `-P '!api-compatibility'`, a child's configuration of the guard's own executions, an execution of the child's own, of build-helper or another plugin, that sets `soliscode.api.unreleased` after the helpers (the guard can read an execution only by an id it knows), and a `none` or an old baseline where a newer release exists, which a review looks for.

### The categories

It runs in the pre-merge and pre-release categories. The iteration category binds it, its guard, `soliscode-api-baseline` and the helper executions to `none`; `soliscode-architecture`, which binds the gate itself, does the same in its own `soliscode-iterate` profile. `release.sh` and `deploy.sh` run it.

## 2. The SBOM

In the profile `soliscode-publish`, `org.cyclonedx:cyclonedx-maven-plugin` 2.9.3 (Apache-2.0), execution `soliscode-publish-sbom`, goal `makeAggregateBom`, at `package`, before the signature at `install`. It writes one CycloneDX 1.6 JSON file for the whole library, attached to the root project as `<artifactId>-<version>-cyclonedx.json`, and so signed and uploaded with it.

- `skip`, `skipAttach`, `classifier`, `outputFormat` and the settings below are literals.
- **`-Dcyclonedx.skip` still wins over the literal**: the plugin reads that property from the JVM before its own configuration (found by `publish-profile`), and so it does `maven.deploy.skip`, `skipPublishing` and `skipNexusStagingDeployMojo`, which leave a module out. The profile's guard, `soliscode-guard-publish`, refuses all four on the command line and in the JVM's properties (`guard-publish-sbom-finding`). In a module's POM the last three stay allowed: that is how a module says it is not deployed.
- `outputReactorProjects` is `false`: one SBOM, on the root, not one more in each module.
- `includeProvidedScope` and `includeTestScope` are `false`: it lists what the library brings to its users.
- A module that is not deployed is left out by the plugin's own check (tried: `soliscode-performance-fixtures` and `soliscode-parent-it`).
- It works in a clean build of a version never installed, though the root is built first (tried).
- With a fixed timestamp it is the same file each time (tried).

It is not a gate: a child gets it when it deploys with the profile, and nothing in `verify` needs it. The goal writes one for the root alone, so a deploy that leaves the root out (`-pl`, `-rf`) has none: a deploy builds the whole reactor. **`deploy.sh`'s bundle check** requires it, with its signature, for the root artifact alone. A child's deploy script does the same (section 5).

## 3. Reproducible builds

**The timestamp.** `project.build.outputTimestamp` is given on the command line by `release.sh` and `deploy.sh`: the commit time, in UTC, of the commit the release was verified on. That is `HEAD` for `release.sh` and for a dry run of `deploy.sh`, and the tag's parent for a deploy, so a release and its deploy use the same one. It is not in the POM: a child would inherit the parent's. The release's entry in `RELEASES.md` records it, so that anyone can rebuild the tag.

**The check.** After `release.sh` has built and installed the release, it builds the same commit again in a temporary worktree and compares:

```text
mvn -B -Drevision=X.Y.Z -Dproject.build.outputTimestamp=<time> -DskipTests -P '!soliscode-merge,!soliscode-iterate' -pl '!soliscode-parent-it' -Dcompare.fail=true clean package artifact:compare
```

- `maven-artifact-plugin` 3.7.0 is managed by the parent. `compare` looks in the local repository first, where the first build put its files, and fails on any that differ.
- Another directory, so a path written into a file shows.
- The second build skips the tests and stops at `package` (the user's decision): the first is the one tested and installed.
- It compares each POM and jar. Sources, Javadoc and signatures are made by the deploy alone and are not compared.

It runs before the tag, so a release that differs is never tagged. In the trials every file matched, in the same directory and in another.

**The baseline.** The commit that takes `main` back to `1.3-SNAPSHOT` also sets `soliscode.api.baseline` to the new release in the three modules that are published and have code, whatever it was. The fixtures' `none` stays.

- That commit now changes POMs, so the pre-commit hook builds, between the tag and its push. If it fails, the message says how to make the commit by hand, the baselines included.
- `performance_needed` (`scripts/lib/records.sh`) ignores a line that holds the property alone, in the two performance modules' POMs that this commit changes, and nowhere else (`git diff -I`, git 2.30 or later). Otherwise every release would find those POMs changed since the last tag and run the `performance-*` child projects, against the user's decision on #33.
- Until the user clicks Publish, the release is only in the releasing machine's local repository, so another clone of `main` fails at the gate. If the deployment is dropped for good, because the tag itself is at fault, the baseline goes back to the last published release until the next one.

A child's own release script does what it chooses: the parent gives it the managed plugins.

## 4. This repository

- `soliscode-performance-api` and `soliscode-performance-maven-plugin` name `1.1.0`; the second shows the gate on a `maven-plugin` module; `soliscode-performance-fixtures` says `none`, since it is never released.
- `soliscode-architecture` has no `src/main/java`, so its POM binds the gate itself, as it does for SpotBugs, with `1.1.0`.
- None of the three jars has changed its API since 1.1.0 (tried).
- The property is in each module's POM, never the root's, which children inherit.

Child projects. Every one with main code sets the property, `none` in most.

| Project | Shows |
|---|---|
| `setup-api-release` | none: installs a small library as `1.0.0`, for the others to compare with |
| `api-compatibility-finding` | a removed method, with every switch set and the child's own execution setting `soliscode.api.unreleased` to `true` at `generate-sources`: fails |
| `api-compatibility-source-finding` | a new abstract interface method alone, which breaks source and not binary compatibility: fails |
| `api-compatibility` | none: a new class, method and default method, a change in an `internal` package and one in a listed package. Success |
| `api-compatibility-major` | none: the same break at `2.0-SNAPSHOT` with `none`. Success |
| `api-baseline-finding` | not set, not a version, the wrong major, the version being built: each fails at the guard; a release that does not exist fails at the gate |
| `guard-api-compatibility-finding`, `-property-finding`, `-repeated-finding` | version, phase, a narrowing setting, a `systemPath`, a wildcard exclude, a changed helper execution, settings written with hyphens, and settings moved out of place, a self-closed `parameter` among them; a property from each source; a second `skip`, and a second `parameter` |
| `guard-publish-sbom-finding` | a deploy with each of the four properties section 2 names, and one from the JVM: each fails at the profile's guard |
| `passing`, `category-iterate` | extended: the gate and its guard run in a merge's build, and are left out of the iteration category |
| `publish-profile` | extended: the SBOM is in the bundle, lists the runtime dependency, and not the test one |

`scripts/tests/test-release.sh` is new: `release.sh` against a stub `mvn` in a scratch repository. It checks the timestamp, the second build, that a difference stops before the tag, the new baselines, the message when the last commit fails, and that a moved baseline alone does not need the `performance-*` projects. `test-deploy.sh` gains the timestamp, for a tag and a dry run, and the SBOM.

## 5. What a child does when it moves

1. Sets `soliscode.api.baseline` where it sets `mutation.minimum.score`: its last release on Central, or `none`.
2. If a package it does not export has changed, lists it, with the user's approval.
3. Moves the property after each release, and pushes that once the release is on Central: until then only the releasing machine can resolve it.
4. If its deploy script checks the bundle, requires the root's `-cyclonedx.json` and its signature. soliscode-test's and soliscode-common's refuse the file today.
5. Adds the approval list's entries to its `CLAUDE.md`.

## 6. The approval list and the hook

For the user's approval, in the session: a `japicmp.*` property or `soliscode.api.unreleased`; `-Dsoliscode.api.baseline` on the command line; `-P '!api-compatibility'`; `-Dcompare.fail` and `-Dcyclonedx.skip`; and, which the hook cannot see, a baseline set to `none` or to an older release than the last, an entry in the gate's `excludes`, and an execution of a child's own that sets `soliscode.api.unreleased`.

## 7. What else changes

`CLAUDE.md` (the gates table, the approval list, the document table), `build-and-test.md` (the gate, what a child adds and cannot change, "Releases"), `architecture.md`, `constitution.md`, `categories.md`, `dependency-management.md` (four plugins), `maven-central.md` (the SBOM, the bundle), `claude-plugin.md`'s hook table, `maven_timings.py`, the `release` skill, `scripts/lib/records.sh`, `RELEASES.md`, and the user guide: a page for the gate, setting up, moving to a new release, publishing.
