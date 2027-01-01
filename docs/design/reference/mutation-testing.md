# Mutation and property testing

Built (#48). Coverage says which lines a test runs; mutation testing says whether a test would fail if the code were wrong. This document is the mutation gate's design, and where property tests run. The tools are the user's choice on #48 (2026-12-28), after the trial recorded there: Mutastic (`io.mutastic:mutastic-maven-plugin`) and Proptastic (`io.proptastic:proptastic`), both Apache-2.0.

## 1. The gate

The profile `mutation`, active in a module with `src/main/java`, declared after `architecture`, so that at `verify` every other gate has its say first. It has:

- `soliscode-mutation`, the execution of `mutastic:run` at `verify`. The score is caught mutants over all scored ones, those no test reaches included; under the threshold the build fails.
- `soliscode-mutation-minimum`, an enforcer execution at `validate`: the module sets `mutation.minimum.score`, a whole number from 0 to 100. There is no default, as for `jacoco.minimum.coverage`.
- `soliscode-guard-mutation` and `soliscode-guard-mutation-full`, the gate guard (section 3).

The execution's configuration. What it sets wins over a child's plugin-level configuration; a parameter it leaves out would be merged in from there, so the guard refuses those by name (section 3):

| Setting | Value | Why |
|---|---|---|
| `threshold` | `${mutation.minimum.score}` | the module's own floor |
| `skip` | `${skipTests}` | a build must be able to run without tests, and a full run takes minutes; unset, it is false (tried). `-Dmaven.test.skip.exec=true` does not skip this gate. A full verify passes neither |
| `suite` | `test` | the unit tests, not Failsafe's |
| `failOnNew` | `false` | the minimum decides, not a baseline file |
| `confirmCatches`, `forceCoverage` | `false` | their defaults, fixed |
| `reports` | `json,html` | under `target/mutastic/` |

The log's format is not fixed: Mutastic writes one for a coding agent, whose verdict is `mutastic: PASS` or `FAIL`, and one for a person, which ends in a `Score` line. The child projects set `MUTASTIC_FORMAT=agent`, so that their scripts read one of them.

`mutastic:run` forks the lifecycle to `test-compile`, so the gates up to there run a second time. The goal declares the fork, and a POM cannot remove it.

## 2. The categories

| Category | What runs |
|---|---|
| Iteration, `-P soliscode-iterate` | nothing: the gate's executions are bound to `none` |
| Pre-merge, `-P soliscode-merge` | the changed lines only: `<since>${soliscode.mutation.base}</since>`, the lines changed since the merge-base with that branch, uncommitted and new files included. They must reach the module's `mutation.minimum.score` (the user's decision on #48) |
| Pre-release, a plain `mvn verify` | every mutant |

- `soliscode.mutation.base` is `main` in the parent. A child whose default branch is `master` (soliscode-market) sets it to that; the guard accepts those two values alone.
- With no mutant on a changed line there is no score, and the gate passes without running a test. A build outside a git repository, or without the base branch, fails: the gate could not tell what changed.
- On a small change one missed mutant can fail the merge (one of two is 50%). The answer is a better test or a recorded ignore, not a lower minimum.
- **Open at merge:** a branch that only removes or weakens tests changes no main line, so the merge measures nothing. The release's full run finds it, and until then review does.
- Cost, measured on common-collection (4,034 mutants, 5,436 tests): 50 s for a one-statement change, 44 s of it the coverage pass; 36 min in full.

**A release runs it once** (the user's decision on #48): in the recorded pre-release verify. `release.sh` and `deploy.sh`, which refuse to start without that record for the same tree, pass `-P '!mutation'`; every other gate runs in them as before. It is safe because this repository's record names its category and both scripts require `category=release`. A child's does not yet (section 6, step 4).

**While coding**, Mutastic's goals run with the iteration category, which has no mutation guard to refuse their properties. The version comes from the parent's `pluginManagement`:

- `mvn -P soliscode-iterate mutastic:run -Dmutastic.since=main -Dmutastic.threshold=<the module's minimum>`, from the root, for everything changed (`since=master` where that is the base). A goal run from the command line does not read the gate's execution, so without a threshold it holds Mutastic's own, 80;
- `mvn -P soliscode-iterate mutastic:verify -Dmutastic.mutant=<id> -pl <module>`, or `mutastic:run -Dmutastic.at=<file>:<line> -pl <module>`, for one mutant or line. Without `-pl` a module that does not hold the file fails; a module that needs its siblings needs them installed (`mvn -DskipTests install`).

## 3. The guard

Mutastic reads `-Dmutastic.<name>` over the POM's configuration, literals included: in the trial `-Dmutastic.threshold=0` passed a module with no tests. So `soliscode-guard-mutation` refuses, each with the gate's name in its message:

- any `mutastic.*` property on the command line (`session.userProperties`, `.mvn/maven.config` included), in the POM's properties, or in the JVM's (`session.systemProperties`);
- the environment variables `MUTASTIC_ARID` and `MUTASTIC_BUILD_ARGS`, which change what is mutated and how the build is read;
- another version of the plugin, or dependencies added to it (an operator or filter could come in with one);
- in the execution, a value other than the parent's for `threshold`, `skip`, `suite`, `failOnNew`, `confirmCatches`, `forceCoverage` or `reports`, one of them given twice or (#53) inside another element, or another phase. `skip` is compared with `\Q${skipTests}\E`, interpolated as the setting is, so that `-DskipTests` is not taken for a change;
- `skipTests` as a property in the POM, which would satisfy that comparison and skip this gate alone, where Surefire's own configuration sets it back. Set in a plugin's configuration, as soliscode-market does, it is not refused;
- in the execution or at plugin level, `jdk` and `testsFrom`. The goal runs `<jdk>/bin/java` and trusts its exit code: a stub that exits 0 passed a module with no tests (tried);
- a `soliscode.mutation.base` other than `main` or `master`;
- a change to the minimum's own rule, `soliscode-mutation-minimum`: its settings, its expression or its phase.

`since` needs an execution of its own, since a rule the merge profile added to the guard's list would replace the first by position ([categories.md](categories.md), section 2.2). `soliscode-guard-mutation-full` refuses any `since`, and is bound to `none` under `-P soliscode-merge`, where `soliscode-guard-merge` checks that it is the base, given once. That guard runs in every module, with main code or not, and can: `soliscode-merge` itself declares the execution `soliscode-mutation` with its `since`, so the expression has a value everywhere (tried). Without main code the execution has no goal, and nothing runs.

`mutation.minimum.score` on the command line lowers the gate as `jacoco.minimum.coverage` does. It is on the approval list, not in the guard, as that one is.

**Also open:** a toolchains file with a JDK of 25 or later, which Mutastic prefers to Maven's own and which `.mvn/maven.config` can name with `-t`. The guard cannot read it, so it could name a stub as `jdk` could. And `-DskipTests` in `.mvn/jvm.config` or `.mvn/maven.config`, in a child whose Surefire configuration sets `skipTests` back: it skips this gate alone. The guard cannot refuse it there, since Maven shows it a command line's `-DskipTests`, which a child's install may use, in the same place. A review looks for it in both files.

**A path with a space** (found by `javadoc-automatic-module`, #48): the gate cannot run a module's tests where the module's path, or the local repository's, has a space. JaCoCo then puts its agent's argument in quotes, and Mutastic 1.5.3 splits Surefire's `argLine` at every space, quoted or not (its `ModuleSetup.jvmArgs`). The build fails, with `mutastic can't run the tests` and `Could not find or load main class "-javaagent:…`; it never passes for this reason. A second execution of JaCoCo's `prepare-agent` after the tests, writing to a path without a space, would avoid it for the module's path, but not for the local repository's. It is not used: it adds a guarded execution to every child for a case that fails loudly. A module with nothing to mutate is not affected.

**The files a child may have**, with the user's approval (the user's decision on #48):

| File | Read from | A child may use |
|---|---|---|
| `mutastic.yaml` | the nearest at or above the module, up to the git root | `rules:` and `exclude-tests:`, whose entries Mutastic refuses without a reason |
| `.mutastic/ignores.yaml` | the directory Maven was started in | ignores of single mutants, each with a reason. Kept at the root, where the gate's builds start |

The other keys of `mutastic.yaml` narrow the gate with no reason asked: `operators:` (fewer kinds of mutant), `timeout-ceiling:` (a timed-out mutant counts as caught), `plugins:` (code of its own) and `extends:` (another file, under any name). Each needs the user's approval on its own account. The build cannot tell whether an entry was approved, so an unapproved one is the gate's open side, as a hand-edited performance baseline is.

A test that cannot pass on the class path needs an `exclude-tests:` entry: Mutastic runs tests there, never on the module path. soliscode-common has two, which check module encapsulation.

**The approval list** gains (the user's decision on #48), here and in a child:

- a `mutastic.*` property that skips or narrows the gate, `-Dmutation.minimum.score`, `-Dsoliscode.mutation.base` (a base at `HEAD` leaves nothing changed), and `-P '!mutation'` outside `release.sh` and `deploy.sh`;
- an edit of either file, and `mutastic ignore`, as the Maven goal or the command, but a proposal (`propose`), which counts for nothing until accepted;
- `@DoNotMutate`, `@CoverageIgnore` or `@Generated` on hand-written code, which Mutastic skips by the annotation's simple name. The hook cannot see these; a review looks for them.

**The approval hook** (`approval-flags.py`), with tests, asks for: `-Dmutastic.skip`; `threshold` and `since`, other than in a command with `soliscode-iterate`; `testsFrom`, `jdk`, `failOnNew`, `suite`, `operators` and `excludeTests`; `-Dmutation.minimum.score`; `-Dsoliscode.mutation.base`; `-P '!mutation'`; an edit of, or a shell command that writes, the two files; and the ignore goal and command. It does not ask for section 2's commands. It is one of the agent's own guardrails, so its edit is made with the user present, out of auto mode (`CLAUDE.md`).

## 4. Property tests

The parent manages Proptastic's version. A child declares it with `<scope>test</scope>`. A property is a plain `@Test` with `forAll(...)`, so it needs no engine.

| Where | Tries | Seed |
|---|---|---|
| Unit tests (Surefire), in every category | each property's own: `.tries(...)`, or Proptastic's default (100; more for a stateful one) | `0x0` |
| Integration tests (`*IT`), pre-merge | the same | `0x0` |
| Integration tests, pre-release, those tagged `release` included | ten times each property's own (Proptastic's profile `nightly`) | random, printed on a failure |
| Under mutation testing | each property's own | `0x0`, for every mutant |

- **No `proptastic.tries` anywhere.** It wins over a test's `.tries(...)`, so it would cut a property that asks for more, and Mutastic clears it. Left out, a property runs the same tries at merge and under mutation.
- **The seed** is `proptastic.seed` in `systemPropertyVariables`, which Mutastic reads from Surefire's configuration too. `.seed(...)` in a test wins over it.
- **The corpus is off** (`proptastic.corpus=off`) in every build. It is a git-ignored cache, so replaying it would make a build differ from one machine to the next. The record of a find is its pin (the user's decision on #48, in place of the criterion's replay of a kept corpus).
- **Where they are set:** for Surefire in `pluginManagement`, so a child's own value wins; for Failsafe in the execution `soliscode-integration-test`, `nightly` there and the seed with the profile `local` under `-P soliscode-merge`, which win over a child's plugin-level values. They are settings, not a gate.
- A long model-based or linearizability run is an `*IT` class tagged `release`, with its own `.tries(N)`, which `nightly` makes 10 × N. It never runs under mutation. Unit-test properties draw the same inputs every time, so a library also puts its key properties in such a class, where they meet new ones; the guide says so.

**Fuzzing** is a command, not part of a build, run once per target before a release: `mvn -P soliscode-iterate,soliscode-fuzz proptastic:fuzz -Dproptastic.for=30m -Dproptastic.only=<property> -pl <module>`. Its plugin works only as a build extension, and then rewrites Surefire's and Failsafe's configuration, so it is declared, with `<extensions>`, in the profile `soliscode-fuzz` alone. That profile goes with `soliscode-iterate` alone: its own guard, `soliscode-guard-fuzz`, fails the build at `validate` unless the Javadoc gate is bound to `none`, as only the iteration category binds it. So a pre-merge or pre-release build that activates it, from `.mvn/maven.config` say, is refused and never runs its tests with the changed configuration (tried). The module's tests run first (`mvn -P soliscode-iterate verify`), since the search takes its properties from what a run registered under `target/`; a property that is only in an `*IT` class needs a run with Failsafe first. In a library with several modules, the search needs `-pl`, since a module without properties stops it, and so its siblings installed first (tried). A find is pinned before a `clean`, which deletes the saved counterexample. `property-tests` runs its tests, then a short search. A library with a parser, or another reader of outside input, names its targets in its own release steps.

**A failure is pinned before the release goes on**: a random-seed or fuzzing find becomes an `.example(...)` in the test, which then runs first in every category.

**In git:** the pins, in the test source, and `.proptastic/.gitignore`, which Proptastic writes. Not the corpus or the kept fuzz inputs.

## 5. This repository

`soliscode-performance-api`, `soliscode-performance-maven-plugin` and `soliscode-performance-fixtures` have main code, so they get the gate and set a minimum two points under a measured full run (section 6, step 3): 75 of 77.5%, 80 of 82% and 84 of 86.4%. The first takes about 7 minutes, the second about 19 on a quiet machine. A `mutastic.yaml` of this project's own goes in one of those modules, never at the root, where the child projects under `target/it/` would read it. The rules jar has no `src/main/java` and does not.

Every child project with main code sets `mutation.minimum.score`. They build in git-ignored directories, so one that shows the merge category needs a git repository of its own, made by the script the performance projects use. New ones:

| Project | Shows |
|---|---|
| `mutation-finding` | covered code whose test asserts nothing, with `<skip>true</skip>` and `<threshold>0</threshold>` at plugin level: the coverage gate passes, the mutation gate fails |
| `mutation-minimum-finding` | no `mutation.minimum.score`: fails at `validate` |
| `mutation-merge`, `mutation-merge-finding` | a reactor whose root and one module have no main code, in the pre-merge category, on changed lines alone: an old missed mutant is not counted; a new one fails, and so does a build with no base branch |
| `guard-fuzz-profile-finding` | `soliscode-fuzz` alone and with `soliscode-merge`, one build each, both refused |
| `mutation-excluded` | `mutastic.yaml` leaving out a test, with its reason |
| `guard-mutation-property-finding` | `mutastic.*` on the command line, in the POM and in the JVM's properties, and `MUTASTIC_ARID`, one build each, all refused |
| `guard-mutation-version-finding`, `guard-mutation-dependency-finding`, `guard-mutation-repeated-finding`, `guard-mutation-phase-finding` | a child's own version, plugin dependency, second element and phase, each refused |
| `guard-mutation-config-finding` | `threshold` in an execution of the gate's id, `jdk`, `testsFrom`, `since`, `skipTests` as a POM property, and another expression in the minimum's rule, one build each, all refused |
| `property-tests` | section 4: the tries and seed a property gets in Surefire, in Failsafe by category (the same inputs in two merge builds, others in two release builds) and under mutation, a `.tries(...)` kept in each; and a short fuzz search |

`passing` runs the gate with every other one, and `category-iterate` shows it left out.

Don't start another build of this repository while a full run goes on: the performance modules' tests share JMH's machine-wide lock, and fail. Stopping Maven does not stop the run: Mutastic's own process (`mutastic-maven-plugin` in `ps`) and its workers go on until they are stopped too.

## 6. What a child does when it moves

1. Leaves out, with the user's approval, each test that needs the module path: until then the run stops before it scores anything.
2. Sets `soliscode.mutation.base` if its default branch is `master`.
3. Runs `mvn verify` with `mutation.minimum.score` at 0 in each module with main code, reads each score, and sets each minimum two points under it. Two runs of the same code can differ: Mutastic leaves out of the score a mutant whose tests passed without meeting it, and which those are varies. The rules jar scored 84.4% and 82.6% in two runs (76 caught of 90, and of 92).
4. Splits its verify before its release scripts skip this gate. Until then every merge runs every mutant. A child must do all three together, or a release can go out with only changed lines measured:
   - its merge verify runs `-P soliscode-merge`, and a pre-release verify runs without it;
   - its record names which one ran;
   - its `release.sh` and `deploy.sh` require the pre-release record before either passes `-P '!mutation'` or `-DskipTests`.

   A child that has not done this keeps the full gate in its deploy.

Mutastic promises that a patch release never lowers a score and that a minor one may. A minor or major update in the parent says so in `RELEASES.md`, and a child measures again when it takes it.

## 7. What else changes

- `CLAUDE.md`: the gates table, the approval list, this document. `build-and-test.md`: the gates table, "What a child cannot change", "What a child adds" (`mutation.minimum.score`), "Flags never to use", the release scripts.
- `architecture.md` section 5's table, and its "What stays open", which lists `skipTests` as a POM property; the profile `soliscode-fuzz` and its guard there and in `categories.md` section 2, with its limit: a child that declares `proptastic-maven-plugin` as an extension in its own POM is outside it, as with any build extension; `categories.md` sections 1, 2.1 and 2.2; `dependency-management.md` (Mutastic, Proptastic and its Maven plugin); `claude-plugin.md`'s hook table.
- `maven_timings.py`: the gate's name, so that the timing report shows it.
- `scripts/release/release.sh` and `deploy.sh`, with their tests.
- The plugin's shared rules and `soliscode:proceed`: property tests at a release, and pinning a find.
- The user guide: the gate's page in `docs/guide/03-gates/`, property tests in the everyday chapter, and `RELEASES.md` with what a child must do.
