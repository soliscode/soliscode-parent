# Performance framework and gate: design

The design of #21, written on #23 from [requirements.md](requirements.md) (R-*nn*, M*n*, D-*n* are that document's). Partly built (#25): the API jar and its runner (sections 4.1 to 4.4, 5.1), the plugin's `run` goal (section 3) with its refusals (4.1, the unknown property of 6.2), the `performance` profile and the guard (sections 2 and 11), and the stale-module check (9.1), as a warning. Partly built (#26): the results (5.2), the comparison and the outcome (6), baselines and the `baseline` goal (7.1, 7.2), the fixtures and the child projects of 12.2 but the release check's, on seams for the host key, the machine state and the effective options that #27 fills; the quiet wait and its clock, the recorded factors and the sleep check stay #27's (section 12.3). The rest is designed, and #26 to #30, child tasks of #21 split from #24, build it, on #20's management of JMH. Where #25 departs from this design, it says so in place. Each section names the requirements it meets; section 14 traces every **must** to a section, and section 13 maps each capability of soliscode-market's harness to what replaces it.

The user's decisions for this design, 2026-11-18, are D-15 to D-21 (section 15).

## 1. Overview

The gate is a Maven plugin, run on a command of its own (D-1), never in the build's phases. A module turns it on with an empty `.performance` file (R-60). The plugin forks a JVM of its own on the module's test class path. In it, the runner from the API jar runs the module's JMH benchmarks and scenarios and writes what they measured. The plugin then reads that output, computes the host key, compares each metric with the module's limits and its baseline for that host key, and writes the result, a report and a run record. A child's `release.sh` calls the plugin's release check, which reads the run records.

```mermaid
graph LR
  child[a child module with .performance]
  plugin[soliscode-performance-maven-plugin]
  fork[forked JVM on the test class path]
  api[soliscode-performance-api runner]
  jmh[JMH benchmarks and scenarios]
  base[src/performance/baselines]
  out[target/soliscode-performance]
  rec[git common dir soliscode/performance/runs]
  rel[the child's release.sh]
  child -- mvn soliscode-performance:run --> plugin
  plugin -- starts --> fork
  fork -- runs --> api
  api -- runs --> jmh
  api -- raw output --> plugin
  plugin -- reads --> base
  plugin -- result, report, CSV --> out
  plugin -- run record --> rec
  rel -- soliscode-performance:release-check --> rec
```

## 2. Where each part lives

| Part | Where | What | Requirements |
|------|-------|------|--------------|
| `com.soliscode:soliscode-performance-api` (jar) | a new module here, `soliscode-performance-api/` | The benchmark annotations (`@Factor`, `@AllocationBound`, `@Tolerance`, section 4.2), the scenario SPI (`PerformanceScenario`, section 4.3), the A/B configuration SPI (`ComparisonConfiguration`, section 10), and the runner (`com.soliscode.performance.runner.Main`) that the forked JVM runs. Depends on `jmh-core` alone, at compile scope | R-01, R-04 to R-07, R-34, R-56 |
| `com.soliscode:soliscode-performance-maven-plugin` (maven-plugin) | a new module here, `soliscode-performance-maven-plugin/` | The goals `run`, `baseline`, `compare`, `release-check` and `host-key`; the host key; the machine state; the comparison; baselines; the result, report and CSV; the run records. Jackson on its own class path | R-02, R-20 to R-23, R-30 to R-56, R-62 |
| The API jar's version | the parent POM's `dependencyManagement` | `com.soliscode:soliscode-performance-api` at `${revision}`, written in place, so that the API jar soliscode-test brings (section 12.1) is the parent's in every child, and `dependencyConvergence` holds. The API changes only compatibly within a minor version; a change that is not is recorded in `RELEASES.md` | R-63 |
| The `performance` profile | the parent POM | Activated by `.performance` in a module: the API jar as a test dependency (its version from `dependencyManagement`), the plugin in `<build><plugins>` with no execution, and the guard execution `soliscode-guard-performance` (section 11) | R-60, R-38 |
| The test-side library | soliscode-test, package `com.soliscode.test.performance` (D-16) | Histograms on HdrHistogram, the open-loop pacer, sweeps, the allocation assertion, multi-process scenarios, stage taps, the heap-slope soak (section 12). Filed in soliscode-test on the user's word, as #24 says | R-08 to R-14, R-65 |
| `com.soliscode:soliscode-performance-fixtures` (jar) | a new module here, `soliscode-performance-fixtures/` | The fixture readers for this project's child projects alone, a `FixtureSource` service the plugin loads when the jar is its dependency; never installed outside `target/it-repo` (section 12.2) | R-67 |
| Approval-hook rules | `claude-plugin/hooks/` | The hook asks before the `baseline` goal and before an Edit or Write under `src/performance/baselines/` (section 7.3) | R-32a |
| The child projects | `soliscode-parent-it/src/it/performance-*`, `guard-performance-*` | The gate shown passing, failing and not checked (section 12.2) | R-61, R-67 |
| What stays in soliscode-market | soliscode-market | Its FIX scenarios, topologies and venues, rewritten on the framework in a task there (D-2) | section 5 of the requirements |

Java here is only what implements the gate (R-68, constitution section 4.2): the API jar is what the gate runs and reads, and the plugin is the gate. The A/B comparison is not part of the gate's outcomes (D-14) but is a goal of the plugin, since it is the gate's comparison over other runs (D-18); the constitution's section 4.2 names it beside the gate when #24 builds it.

### 2.1 The reactor and the self-build

The reactor's order becomes: the parent, soliscode-build-tools, soliscode-architecture, soliscode-performance-api, soliscode-performance-maven-plugin, soliscode-performance-fixtures (the fixture readers for this project's child projects alone, never installed outside `target/it-repo`, section 12.2), soliscode-parent-it (which depends on the three new modules, so that the invoker installs them into `target/it-repo`, as it does the rules jar).

- The API jar and the plugin have `src/main/java`, as the fixtures module does, so they get every gate a child's module gets: Checkstyle, Javadoc, ErrorProne and NullAway (each has a `.errorprone`), coverage (each sets `jacoco.minimum.coverage`, 0.90 for the plugin's logic; the runner's process glue is covered by the child projects, which do not count for JaCoCo, so the API jar's minimum is set from what its unit tests reach, at least 0.70), the licence gate, and the architecture gate (its rules on their classes: no standard streams, since the plugin logs through Maven's `Log` and the runner writes files only; no generic exceptions).
- None of the three has `.performance`, so none runs the `performance` profile, which would make the API jar depend on itself (as `architecture` would make the rules jar: [architecture.md](../system/architecture.md), section 3).
- Nothing in soliscode-build-tools or soliscode-architecture reads either module, so both still build without the jars they build.
- The plugin module is `maven-plugin` packaging, built with maven-plugin-plugin, against `maven-plugin-api`, `maven-plugin-annotations` and `maven-core` at `provided` scope (D-17).

## 3. The commands

All are goals of `com.soliscode:soliscode-performance-maven-plugin`, prefix `soliscode-performance`, resolved from the parent's `pluginManagement` and the profile's `<build><plugins>` (#24 checks the prefix resolves from a child's root, where the profile is not active; if it does not, the root of a multi-module child adds the plugin, without a version, and "What a child adds" says so).

| Command | What | Requirements |
|---------|------|--------------|
| `mvn -fae soliscode-performance:run` | Every module with `.performance`, each a full run (a module without the file is skipped, saying so); `-fae` so that a failed module does not stop the others | R-02 |
| `mvn soliscode-performance:run -pl <module> -am` | One module, with the modules it depends on built first (`-am`, section 9.1) | R-02 |
| `mvn soliscode-performance:run -Dsoliscode.performance.include=<regex>` | The benchmarks whose name matches, a filtered run, which is not full (section 9.2) | R-02, R-37 |
| `-Dsoliscode.performance.mode=`, `.forks=`, `.warmupIterations=`, `.measurementIterations=`, `.time=`, `.threads=`, `.timeUnit=` | JMH overrides for a quick run, each of R-05's settings (mode, warmup, measurement, forks, threads, time unit); each override given is recorded in the result (`run.overrides`) and makes the run not checked (R-39), so it is never compared with a baseline | R-05 |
| `mvn soliscode-performance:host-key` | Prints this host's key for each module with `.performance`, its readable name and every factor, and writes it to `target/soliscode-performance/host-key.json`; measures nothing | R-43 |
| `mvn soliscode-performance:baseline -Dsoliscode.performance.baseline=record\|update\|accept\|remove` | Writes the module's baseline for this host key from its latest run (section 7.2); the approval hook asks first | R-32, R-32a, R-36 |
| `mvn soliscode-performance:compare -Dsoliscode.performance.configurations=a,b -Dsoliscode.performance.runs=N` | The A/B comparison (section 10), a report only | R-56 |
| `mvn soliscode-performance:release-check` | From the root, for a release: an aggregator goal, run once, over the reactor's modules (section 9) | R-62 |

`run` and `compare` declare `@Execute(phase = TEST_COMPILE)`: Maven builds the module through `test-compile` first, so the benchmarks are compiled with every gate that runs up to that phase (the guard, Checkstyle on main and test sources, the enforcer, the licence gate, and ErrorProne on the main sources) (R-01). JaCoCo's `prepare-agent`, bound at `initialize`, runs too and sets `argLine`, which nothing in the gate reads: the plugin builds the fork's command line itself (section 4.4). No Surefire or Failsafe goal runs. `baseline`, `release-check` and `host-key` compile nothing.

## 4. Writing benchmarks

### 4.1 JMH benchmarks (R-01, R-05, M1)

A module writes JMH benchmarks in `src/test/java` (or in a module of its own, holding only test sources), with `jmh-core` and the annotation processor as #20 provides them. They are not JUnit tests, so Surefire's `default-test` and the architecture gate's execution never run them (R-03). JMH's settings are the benchmark's own annotations; where it sets none, the plugin's defaults apply, for each of R-05's settings: `Mode.AverageTime`, 3 forks, 4 warmup iterations of 1 s, 5 measurement iterations of 1 s, 1 thread, nanoseconds. A case then takes about 30 s with its forks' start, so a module of 20 cases takes about 10 minutes, within D-9's 20 (R-55). A module may set other defaults in its plugin configuration (`<defaults><forks>…`), which are not overrides: overrides are only the command line's (R-05, R-39). A metric needs at least 5 samples (forks × measurement iterations) for its error to mean anything: JMH's error is the 99.9% Student-t half-width, which JMH reports as `NaN` at 2 samples or fewer (at 2 the t-quantile would be 636.6), and which is still many standard deviations wide at 3 or 4. Defaults or annotations that give a case fewer than 5, or forks 0 (which would run the case in the runner's own JVM, against R-04), are refused as a configuration error, and the run fails naming the case. An override may go below the sample minimum, since an overridden run is not checked anyway, but never to forks 0: at least one fork is required from every source, overrides included, so that no case ever runs in the runner's JVM (R-04).

### 4.2 What a benchmark declares (R-06, R-07, R-33, R-34)

Annotations from the API jar, on a benchmark method or its class:
- `@Factor(reference = "getAcquire", max = 1.2)`: this benchmark's score is at most 1.2 times the score of the named benchmark method of the same class, in the case with the same mode, threads or group, and `@Param` values, in the same run. On a rate metric, at least `1 / max` times. JMH `@Group` benchmarks and thread counts are cases like any other, so a factor holds under contention too (R-06). A reference that is not a case of a full run (misspelt, renamed, removed) is a configuration error, and the run fails naming it, so that no factor drops silently (R-38); in a filtered run that leaves the reference out, the factor is reported not evaluated.
- `@AllocationBound(bytesPerOp = 1.0)`: `gc.alloc.rate.norm` from JMH's `gc` profiler is below the bound. The runner turns the `gc` profiler on for every benchmark that declares one, and a missing metric fails (R-07, M2).
- `@Tolerance(time = 0.05, allocation = 0.005, loss = 0.2)`: this benchmark's tolerances, stricter or looser than the module's, up to the ceilings (section 6.2).

The runner reads the annotations by reflection and writes them beside JMH's output (section 5.1), so the plugin needs no class of the module's.

### 4.3 Scenarios (R-08 to R-10, R-12, M4, M6, M13)

A scenario is a measured case that is not a JMH benchmark: a paced load, a latency test, a multi-process topology. It implements `PerformanceScenario` from the API jar:

```java
public interface PerformanceScenario {
    /** The scenario's name, and its parameter points (a sweep); one case per point. */
    String name();
    List<Map<String, String>> points();
    /** Runs one point once and returns its metrics, each with a kind and a unit, and any bounds. */
    ScenarioResult run(ScenarioContext context, Map<String, String> point) throws Exception;
    /** How long one run of the point takes, for the time estimate (section 8.3). */
    Duration estimate(Map<String, String> point);
    /** How many times each point is run; at least 5, 10 by default. */
    default int repeats() { return 10; }
}
```

Scenarios are listed in `src/test/resources/META-INF/services/com.soliscode.performance.PerformanceScenario` and found with `ServiceLoader`. The runner runs each point in a fresh JVM of its own (R-04, M11): it starts `java` with the module's declared JVM options and the test class path, and the child JVM runs one point and writes its `ScenarioResult`. `ScenarioContext` gives the declared JVM options and the scratch directory, for a scenario that starts processes of its own (R-12, through soliscode-test's launcher). A scenario's metrics are named (`p99`, `rate`, `loss`) and typed with a kind (section 6.1); its declared limits are the same as a benchmark's, returned with the result (a factor names another case of the same scenario), and it may also return a **bound** on any metric (a heap slope under 0.5 MB/min), which holds on every host, as `@AllocationBound` does (section 6.3 rule 5). Each point is run `repeats()` times, each in a fresh JVM, at least 5 (a smaller value is refused, as in section 4.1), 10 by default; a metric's value is the mean over the repeats and its error the 99.9% Student-t half-width over them, as JMH computes it. At 10 repeats that half-width is 1.51 standard deviations, so a metric whose repeats vary by a standard deviation of 6.6% of its mean or less is within the 10% default, and of 16.5% or less within the 25% ceiling; a scenario noisier than that is reported too noisy (R-52), and raises its repeats.

The histograms, the pacer, the sweeps and the launcher are soliscode-test's (section 12); the API jar holds only the contract the runner and the plugin read.

### 4.4 JVM options (R-04, M12)

A module declares its benchmarks' JVM options once, in the plugin's configuration in its POM (`<jvmOptions><option>-XX:+UseZGC</option>…`). The plugin starts the runner's JVM with them; the runner passes them to every scenario JVM, and runs each JMH benchmark with Options of its own, whose `jvmArgsAppend` is the declared options followed by the benchmark's own `@Fork(jvmArgsAppend = …)`, and whose `jvmArgs` is set explicitly to the benchmark's own `@Fork(jvmArgs = …)`, or empty, so that a fork does not also inherit the runner JVM's input arguments; the runner reads the annotations by reflection (a Runner option replaces the annotation's value rather than adding to it, so the runner joins them itself). Each fork's actual arguments, from JMH's JSON (`jvmArgs`), are recorded with its case. The plugin builds the fork's command line itself, from the test class path: no `argLine`, no `@{argLine}`, no JaCoCo agent. The runner reads its own JVM's input arguments and those of each JMH fork (JMH reports them), and a `-javaagent` naming JaCoCo makes the run not checked (R-39).

## 5. Results (R-20 to R-23, M14, M15)

### 5.1 What the runner writes

The runner writes `target/soliscode-performance/raw/`: JMH's JSON output (`-rf json`), each scenario's `ScenarioResult` as JSON, and `declarations.json` (each case's annotations and JVM options). It writes JSON with a small writer of its own, so the API jar needs no JSON library on a child's test class path. The plugin reads it with Jackson.

### 5.2 The result file

`target/soliscode-performance/<run-id>/result.json`, the run id being the start time in UTC and a random suffix (`20261118T142233Z-3f9a`):

```json
{
  "format": 1,
  "run": { "id": "…", "start": "…", "end": "…", "module": "core", "plugin": "0.1.10",
           "full": true, "include": null, "overrides": {}, "fixtures": [] },
  "tree": { "commit": "5600a79…", "clean": true, "tree": "<git tree hash>" },
  "host": { "key": "arm64-apple-m5-pro-18c-64g-macos-27-jdk25-zgc-3f9a1c2e",
            "factors": { "cpu.arch": "aarch64", "cpu.model": "Apple M5 Pro", … },
            "recorded": { "jvm.patch": "25.0.1", "container": "none", … } },
  "machine": { "before": {…}, "samples": […], "after": {…}, "awake": true },
  "jmh": "1.37",
  "cases": [
    { "id": "com.soliscode.common.MapBench.get[mode=avgt,threads=1,size=1024]", "kind": "jmh",
      "params": { "size": "1024" }, "jvmOptions": […],
      "metrics": [ { "name": "score", "kind": "time", "unit": "ns/op", "value": 4.21,
                     "error": 0.05, "samples": 15, "baseline": 4.18, "limit": 4.598,
                     "limitSource": "src/performance/baselines/…json", "verdict": "passed" } ],
      "checks": [ { "type": "factor", "reference": "…getAcquire[mode=avgt,threads=1,size=1024]", "max": 1.2,
                    "actual": 1.07, "verdict": "passed" } ],
      "verdict": "passed", "remeasured": null } ],
  "outcome": { "value": "passed", "comparedWithBaseline": true, "causes": [],
               "missingFromBaseline": [], "staleInBaseline": [] }
}
```

A case's id is the benchmark's (or scenario's) full name, its JMH mode and thread count (or group), and its parameters in name order, so that a benchmark run in two modes (`AverageTime` and `SampleTime`) is two cases with a baseline entry each. Each metric's value and error are written in its kind's canonical unit (`time` in ns, `rate` in ops/s, `allocation` in B/op, `loss` in percentage points), converted from JMH's or the scenario's unit, which is recorded beside them; so a benchmark whose `@OutputTimeUnit` changes from ns to µs is compared like for like. A baseline entry whose kind differs from the metric's (a mode changed from `AverageTime` to `Throughput` in place) is a changed case (section 6.4). The time, the commit, whether the tree is clean (`git status --porcelain`, ignoring `target/`), the tree hash (as `scripts/lib/records.sh` computes it, the index and untracked files included), the load average before and after, the JMH version and the overrides are recorded, not keyed (R-21). Beside it the plugin writes `report.md`, a table per case of each metric's value, baseline, change, limit and verdict, and the run's outcome first (R-22), and `result.csv`, one row per metric (`case,metric,kind,unit,value,error,baseline,limit,verdict`) (R-23). It prints the report's summary to the build log, the outcome line last before Maven's own summary. `target/soliscode-performance/latest` names the latest run id, for `baseline`.

## 6. The comparison

### 6.1 Metric kinds

| Kind | Better | Examples | Tolerance default, ceiling (D-5) |
|------|--------|----------|----------------------------------|
| `time` | lower | JMH `AverageTime`; `SampleTime`'s score and its percentiles; a scenario's p50 to max | 10%, 25%, relative |
| `rate` | higher | JMH `Throughput`, a scenario's achieved rate | 10%, 25%, relative |
| `allocation` | lower | `gc.alloc.rate.norm`, B/op | +0.01 B/op, +0.1 B/op, absolute |
| `loss` | lower | a scenario's loss ratio, in percentage points | +0.5, +2 points, absolute |
| `count` | none | samples, GC counts | recorded, never compared |

JMH reports an error for a benchmark's score, but none for `SampleTime`'s percentiles (`scorePercentiles`). The plugin computes each percentile per measurement iteration from JMH's `rawDataHistogram`, and takes its value and error over the iterations as for any metric.

### 6.2 Tolerances (R-33, R-38)

A tolerance is taken from the case's `@Tolerance`, else the module's plugin configuration (`<tolerances><time>0.08</time>…`), else the parent's default. The defaults and the ceilings are constants in the plugin's code, not parameters: a tolerance above its ceiling, from a POM, a property or an annotation, fails the run as a configuration error naming it. The plugin has no `skip` parameter and no switch that turns a comparison off; a property it does not know under `soliscode.performance.` fails the run, so a misspelt switch does not pass silently.

### 6.3 Rules, for each metric of each case

With `v`, `e` the run's value and error, `b`, `eb` the baseline's, and `t` the tolerance:
1. **Too noisy** (R-52): fewer than 5 samples, or an error that is not finite; or, on a relative kind, `e / v > t`; on an absolute kind (allocation, loss), `e > t`. The case is too noisy: its metrics are not compared with the baseline, its factors are not judged, and the run is not checked. Its bounds (rule 5) are still checked.
2. **Regression** (R-33, D-5): on `time`, `v > b × (1 + t)` and `v − e > b + eb` (worse past the tolerance, and the two error intervals apart). On `rate`, the mirror: `v < b × (1 − t)` and `v + e < b − eb`. On `allocation` and `loss`, the same in absolute form: `v > b + t` and `v − e > b + eb`.
3. **Re-measure** (R-53): a case that regresses is run again once, alone, in the same run; it fails only if the second measurement regresses too. The report shows both.
4. **Factor** (R-06, R-34): `v ≤ max × v(reference)` on a lower-is-better metric, the reference measured in the same run; no baseline needed, on every host. If the reference case is too noisy, so is the factor.
5. **Bound** (R-07, R-34): `v < bound`; a missing metric fails. An allocation bound is checked on every run, whatever its outcome (D-10); a scenario's bound on another metric (section 4.3) is checked on every host where timings are judged (6.4).
6. **Absolute threshold** (R-35): from `src/performance/thresholds.json`, each a case, a metric, a limit and the host keys it applies to; on another host it is not applied, and the report says so. A limit that depends on a parameter (soliscode-market's `20 + N/2` ms) is written per parameter value.

A failed check names the case, the metric, its value, the limit and the limit's source (the baseline file, the factor's reference, the bound's annotation, the threshold file), and the command that re-runs that case alone (`mvn soliscode-performance:run -pl core -am -Dsoliscode.performance.include='^…MapBench\.get$'`) (R-37).

### 6.4 The outcome (R-36, R-36a, R-39, D-10)

- The run is **failed** if any check that applies failed (an allocation bound, a factor, a threshold, or, where timings are judged, a regression).
- Else it is **not checked** if any cause applies: the machine was noisy before, during or at the end, or its load could not be measured in a window (`load not measured`) (section 8.2), the tree was dirty, a module of the build came from outside the reactor (a stale module, section 9.1: the dirty tree's case in another form, since the code measured is not the commit's), overrides were given, the coverage agent was present, or a case was too noisy. For the machine, the tree, a stale module, the overrides and the agent, the run's timings are recorded but not judged (no regression, factor or threshold check), and only allocation bounds are checked; for too-noisy cases alone, the other cases' timings are judged.
- Else it is **passed**, and says whether a baseline was compared.

With no baseline for the host key, the run is compared with nothing, passes if its other checks pass, and says `no baseline for host <key>: no regression was checked`, with the `baseline` command that records one (R-36, D-4). Coverage is per comparable metric, not per case (every kind but `count`, which is recorded and never compared, section 6.1): a case, or a comparable metric of a case (a scenario that starts reporting `p99`), with no entry in the baseline; an entry for a case or metric that no longer exists; and a case whose effective JVM options differ from its entry's (section 8.1) are each named in the result and the report, with the same command (R-36). A changed case is not compared with its entry, since that was measured under other options. A run with any such case or metric is not "compared with a baseline for every case and metric" and does not count for a release (section 9.2). Only failed exits non-zero (the goal throws `MojoFailureException`); passed and not checked end the build in success. The outcome is the module's last line before Maven's summary: `soliscode-performance: <module>: PASSED|FAILED (<checks>)|NOT CHECKED (<causes>)` (section 12.3).

## 7. Baselines

### 7.1 Where and how (R-30, R-31, R-43)

A module's baselines are `src/performance/baselines/<host-key>.json`, one file per host key, named by the key's readable name (section 8.1). Each file holds the key's full factor list and, per case and metric, the value, the error, the sample count, and the run id, commit and date it was taken from; Jackson writes it with sorted keys, one metric per line, so that a change shows in a diff as one line per metric. A run is compared only with the file whose key equals its own (R-30). Baselines are under `src/`, so the release check's tree rule covers them (section 9).

### 7.2 Recording and updating (R-32, R-36, D-12)

`baseline` reads the module's latest run (`target/soliscode-performance/latest`) and writes the baseline file for its host key:
- `record`: no file exists for the key; the run is passed, full and on a clean tree. Writes every case.
- `update`: the file exists; the same conditions. Writes each case's values, adds the cases missing from it, removes the stale ones.
- `accept` (D-12): the run is full, on a clean tree, and failed only on baseline comparisons (its factors, bounds and thresholds passed), with no not-checked cause but too-noisy cases. Writes the new values of the regressed cases and the others, and none for a too-noisy case.
- `remove`: deletes the file for the key named by `-Dsoliscode.performance.hostKey`.

A baseline written from a run that used fixtures (section 12.2) says so (`"fixtures": […]` in the file), and a run that used none refuses to be compared with it: the run fails, naming the file. Each prints every metric's old and new value. No gate run writes a baseline (R-32). The change is then a commit the user reviews.

### 7.3 Approval (R-32a, D-8)

- The plugin's approval hook (`claude-plugin/hooks/approval-flags.py`) asks the user before a command that runs the `baseline` goal, by its prefix or its full coordinates, and a new `PreToolUse` rule asks before an Edit or Write of a path under `src/performance/baselines/`. Both get tests in `claude-plugin/tests/`.
- `CLAUDE.md`'s approval list gains two entries: recording, updating or removing a baseline under `src/performance/baselines/`, by the goal or any other means (an edit, `git rm`, `git checkout`), here and in each child (D-8); and deactivating the gate's profile, `-P '!performance'`, as for the other gates' profiles (D-20). The approval hook asks before the second too. Each child's `CLAUDE.md` gets the entry in a task there, on the user's word; `RELEASES.md` tells a child to add it. The fixtures of this project's child projects are not baselines in this sense (R-67).

## 8. The host key and the machine

### 8.1 The host key (R-40, R-40a, R-41, R-43 to R-45)

The plugin computes the key in its own JVM for the OS and the hardware, and from the runner's report for the JVM (which may differ from Maven's: the runner's JVM is the `java` of the toolchain or `JAVA_HOME` the plugin starts). The factors and their sources:

| Factor | macOS | Linux |
|--------|-------|-------|
| `cpu.arch` | `os.arch`, `aarch64` written `arm64` and `amd64` or `x86_64` written `x86-64` | the same |
| `cpu.model` | `sysctl -n machdep.cpu.brand_string` | `model name` in `/proc/cpuinfo`; on arm64, where it has none, `lscpu`'s `Model name` |
| `cpu.logical`, `cpu.physical` | `sysctl -n hw.logicalcpu`, `hw.physicalcpu` | `nproc --all`; the distinct (`physical id`, `core id`) pairs in `/proc/cpuinfo`, or `lscpu -p=core,socket` where those are absent (arm64) |
| `memory` | `sysctl -n hw.memsize`, in GiB rounded | `MemTotal` in `/proc/meminfo`, in GiB rounded |
| `os.name`, `os.version` | `os.name`; the major of `sw_vers -productVersion` | `ID` and `VERSION_ID` in `/etc/os-release`, and the kernel's major.minor from `uname -r` |
| `jvm.vendor`, `jvm.feature` | the runner's `java.vendor`, `Runtime.version().feature()` | the same |
| `jvm.options` | the module's declared options that affect performance: GC, heap (`-Xms`, `-Xmx`, `-Xmn`), every `-XX:` flag, `ActiveProcessorCount`; in the order given, since a later flag overrides an earlier one | the same |
| `jvm.gc` | the GC the runner's JVM chose (its `GarbageCollectorMXBean` names), so that a key with no GC flag still names its GC | the same |
| the project's own | declared in the plugin's configuration as name and value (`<hostFactors><idleMode>spin</idleMode>…`), not on the command line (R-41) | the same |

**Each case's own JVM.** A benchmark's `@Fork(jvmArgs, jvmArgsAppend, jvmArgsPrepend)` can change its fork's GC or heap past the module's declared options. So, beside the host key, each case carries its **effective options**: the performance-affecting options of the fork's actual command line, from JMH's JSON (`jvmArgs`), in order, and the GC that fork's JVM chose (the runner's mark per case; a scenario JVM reports its own). They are stored with the case's baseline entry, and a case whose effective options differ from its entry's is a changed case: not compared, named, and re-baselined by `update` with approval (section 6.4). The host key stays the module's, so the release check reproduces it from the declared options alone (section 9.2); the cases' options are in `src/`, which the release check's step 5 holds unchanged since the record.

Each command is run with a 10 s timeout. A factor that cannot be read is `unknown`, and is kept in the key (R-40a). The key's canonical form is the factors sorted by name, `name=value` per line; its readable name is the arch, the model's words, the logical cores (`18c`), the memory, the OS and major, the JDK feature and the GC, lower-case and hyphenated, followed by the first 8 hex digits of the canonical form's SHA-256, so that two keys differing in a factor the readable part leaves out (an option, a project factor, an `unknown`) never share a file (R-43). Recorded, not keyed: the JVM's full version (R-45), the container or VM (`sysctl -n kern.hv_vmm_present`; `systemd-detect-virt` and the cgroup's `cpu.max`) and the CPU limit it sees (R-44), and the machine state below.

Factor detection reads command outputs through one interface, so its unit tests run against captured outputs of each command on macOS arm64 and x86-64 and Linux x86-64 and arm64, kept in the plugin module's test resources (R-64). #24 runs it on real hardware on macOS arm64, this machine, and on the others where a host exists.

### 8.2 A quiet machine (R-42, R-50, R-50a, R-51, D-6)

The machine state is read before measuring, every 60 s during the run, and at the end (the load by the runner's sampler, below; the rest in the plugin's JVM, while it waits for the runner): the load (below), the power source (`pmset -g batt`; `/sys/class/power_supply/*/online` of a mains supply, none listed meaning mains), low-power mode (`pmset -g` `lowpowermode`; `powerprofilesctl get` = `power-saver`, where present), the governor (`scaling_governor`, recorded) and the thermal state (`pmset -g therm`; `thermal_zone*/temp`, recorded). It is noisy when the load is above a quarter of the logical cores, on battery, or in low-power mode (D-6).

The load is read in two ways (D-19). Before measuring, it is the load average (`getSystemLoadAverage`), as D-6 says: nothing of the run's is running yet. During the run and at its end, it is the **foreign CPU**: the CPU the whole system used over the window since the last sample, less the CPU the run's own processes used, both in cores. The run's own CPU is read cumulatively, so that a process that ended in the window still counts (`ProcessHandle.info()` returns nothing once a process has exited): Maven's own JVM through `getProcessCpuTime()`, and the runner and its descendants (JMH's forks, which JMH's `Runner` starts and waits for in the runner's JVM, and the scenario JVMs, which the runner waits for) as follows, so that a process that exits between two samples is neither lost nor counted twice:
- **Each process's exit-inclusive total.** For a process, its own CPU time plus that of every child it has reaped, which the OS keeps after the child is gone: on Linux `utime + stime + cutime + cstime` in `/proc/<pid>/stat`; on macOS `ri_user_time + ri_system_time + ri_child_user_time + ri_child_system_time` from libproc's `proc_pid_rusage(pid, RUSAGE_INFO_V2, …)`, whose child fields hold the time of the process's terminated children, converted from Mach time units with `mach_timebase_info`. (`ps -S` does not do this on macOS: in Apple's `ps` source, `adv_cmds/ps/print.c`, the code that adds exited children's time sits under `#if FIXME`.) The macOS calls are made through Java's Foreign Function API (final since Java 22) from the runner's JVM, which the plugin starts with `--enable-native-access=ALL-UNNAMED`, an option of the runner's own command line, never of a JMH fork or scenario JVM; #24 checks the child fields against a fork it starts and reaps. A child's CPU is therefore never lost when it exits, whether it lived for 10 s or for less than a sample's interval: once its parent has reaped it, it is in its parent's total.
- **A sample.** Samples are taken by a daemon thread in the runner's JVM, at its start, every 60 s, and as its last act, and written to its raw output, which the plugin reads (so a runner that dies leaves its last windows unmeasured, below). A sample, in this order:
  1. reads the system's cumulative CPU counters;
  2. lists the runner's live descendants (`ProcessHandle.descendants()`);
  3. reads the runner's and each descendant's exit-inclusive total, noting its reaped-children part (`cutime + cstime`; `ri_child_user_time + ri_child_system_time`);
  4. lists the descendants again, and reads each listed process's reaped-children part again;
  5. reads the system's counters again.

  If the two lists differ, or any process's reaped-children part changed between steps 3 and 4 (a child was reaped while the sample was read, even one that started and ended inside the sample), the sample is read again, at most 5 times. What a consistent sample can still miss is a process that started after step 4 and was reaped before step 5, a span of under a millisecond, whose CPU is bounded by that span. The run's own CPU is the runner's total plus each live descendant's total; no process is counted twice, since a live child is not yet in its parent's total. Maven's own JVM, which only waits, is not subtracted: its CPU counts as foreign, which leans toward noisy and is small.

  A window is the interval between two samples; its system CPU is the difference of the cumulative busy counters at its two ends, and its own CPU the difference of the run's totals, so both are measured over the same interval. Each counter is unwrapped (made monotonic, adding 2^32 at each wrap of a 32-bit counter, macOS's `cpu_ticks`) before anything is computed from it; a sample's endpoint is then the mean of its two unwrapped reads. The system's counters are cumulative ticks: on Linux the per-processor `cpuN` lines of `/proc/stat`, summed for the busy CPU and each checked for freshness; on macOS the per-processor ticks of `host_processor_info(mach_host_self(), PROCESSOR_CPU_LOAD_INFO, …)`, summed, through the Foreign Function API as above, and not `host_statistics64`, which XNU rate-limits for callers outside Apple and then answers from a cache with a successful status. Either way, a sample's counters must be fresh: the total ticks (busy and idle) of every processor must have advanced since the last sample by at least 90% of the elapsed time at the OS's tick rate (`sysconf(_SC_CLK_TCK)` on Linux; on macOS 100 Hz, `CLK_TCK`, which #24 confirms); a window whose counters did not is unmeasured. No rate an API computes over a period of its own (`getCpuLoad()`) is used.
- **An unmeasured window.** A window either of whose end samples is missing, could not be read consistently in 5 tries, or could not read its counters at all, is **unmeasured**: the run is not checked, with the cause `load not measured`, since a quiet machine was not shown. #24 measures how often it happens; it should not.

The runner's first sample is taken before its first case starts, and its last after reaping every child, so a run that ends before the first 60 s sample (a 30 s module) is still measured over its whole length, as one window. The accounting is tested in the plugin's unit tests against a simulated process table and clock: a fork reaped between two samples, a fork that lives entirely between two samples, a scenario JVM's child that it reaps while it still runs, a process that exits during a sample (read again), a child that starts and is reaped entirely inside a sample (read again), a counter that wraps between the two reads of one sample, a cached answer whose ticks did not advance (unmeasured), a sample that fails 5 times and a missing end sample (unmeasured, not checked), and a run shorter than the sampling interval, on each OS's readers. The child projects fix the machine state, so they do not test it; #24 runs it on real hardware (R-64), including a macOS fork that starts and exits between two samples. So the run's own threads, however many a case uses, never make it noisy, and on a small host a single-threaded benchmark does not either.

Before measuring, the plugin waits for a quiet machine, reading it every 30 s, at most 30 minutes (D-9); if it stays noisy, the run is measured anyway and is not checked, so that its allocation bounds are still checked. A sample during or at the end that is noisy makes the run not checked (R-50a).

To keep the machine awake (R-51), on macOS the plugin starts `caffeinate -i -w <runner pid>`; on Linux `systemd-inhibit --what=sleep` around the runner where it exists. Everywhere, it compares the wall clock's and the monotonic clock's elapsed time across the run; a gap over 5 s means the machine slept, and the run is not checked.

Optional pinning on Linux (R-54): `<cpuSet>2-5</cpuSet>` in the configuration starts the runner under `taskset -c`, and is recorded.

### 8.3 Time (R-55, D-9, D-13)

Before measuring, the plugin estimates the module's time from each case's settings (forks × (warmup + measurement) plus 1 s per fork, times the `@Param` points; a scenario's `estimate(point)` × its repeats, plus 1 s per JVM, for each point), and when it is over 20 minutes warns, naming the five longest cases. The run goes on, and its outcome is unchanged. The quiet wait is not counted.

## 9. Run records and the release check (R-62, R-62a, D-11)

### 9.1 Run records

Built (#25): the stale-module check, which names each stale module as a warning; #26 makes it a not-checked cause and #28 writes the records. Every `run` writes a run record: `<git common dir>/soliscode/performance/runs/<module path>/<run id>.json`, beside `verify.sh`'s records (`scripts/lib/records.sh`), so that it outlives `mvn clean` and is shared by a clone's worktrees, and is never committed. It holds the run id, start and end, the module's path, the host key, whether the run was full, the outcome, whether a baseline was compared for every case and metric (none missing from it, none stale in it, none changed: section 6.4), the plugin's version, the commit, whether the tree was clean, the tree hash, and the fixtures used. Outside a git working copy, no record is written, and the run says so.

**What was measured is the commit's code.** In a multi-module child, a benchmark module's class path may hold a sibling module's classes. The plugin checks where each dependency that is a module of the same build came from: from the reactor (its `target/classes` built in this build), or from the local repository or an output directory older than its sources (`-pl core` without `-am`, or a forked lifecycle that resolved the sibling elsewhere). A run with any of the latter is not checked (`stale module <id>: run with -am`), so its record never counts. #24 tries this first, in a child project with a benchmark module that depends on a sibling, before building the rest.

### 9.2 The release check

`mvn soliscode-performance:release-check`, from the child's root on the release's tree, after its verify and before any step that edits a POM or `src/` (a version bump), which step 5 would otherwise find. It is an aggregator goal: it runs once, at the root, and reads each module of the reactor. For each module with `.performance`:
1. It computes the release host's key, as `run` does for the module; the JVM factors come from a short JVM started with the module's declared options on the plugin's own copy of the API jar's runner, which needs nothing of the module's compiled. It reads no fixture: the key is always this host's.
2. It reads that module's records with that key, and keeps the full runs. The latest of them by start time is the module's record. A filtered or overridden run never becomes it (R-62).
3. The record must be passed, compared with a baseline for every case and every metric (section 6.4), from a clean tree, made by this version of the plugin (D-21: after moving to a new parent, each module is run again), and with no fixture.
4. No run of the module with that key, full or not, started after the record and failed. A later full run that was not checked takes the record's place in step 2, and then fails step 3 (D-10, intended).
5. The record's commit is the release's `HEAD`, or no path matching `(^|/)src/`, `(^|/)pom\.xml$` or `^\.mvn/` differs between the record's commit and `HEAD` (`git diff --name-only <commit> HEAD`), and the release's tree is clean. Since the baselines are under `src/`, that covers them; since the cases are in `src/` too, the record's cases are the module's (D-11).

It fails, listing each module and the step it failed, with the command that makes a record (`mvn soliscode-performance:run -pl <module> -am`), and succeeds naming each module's record. A child with no module with `.performance` passes, saying so. Each child's `release.sh` calls it (R-62a); `RELEASES.md` tells a child to add the call, in a task in each child, on the user's word. A release that does not call it skips the gate, a route that stays open (R-66).

## 10. The A/B comparison (R-56, D-14, D-18)

`compare` runs the module's cases under two configurations it declares, `ComparisonConfiguration` classes in its test sources, named in its plugin configuration (`<configurations><configuration><id>feed</id><class>…FeedOn</class>…`). A configuration has `start(ComparisonContext)`, `stop()`, and optional `freeze()` and `resume()` with the times into each measurement they are called at (soliscode-market's `kill -STOP` of its broker for 20 s). The runner calls them around and during each run. The plugin interleaves the configurations, A B A B, over N runs each (`-Dsoliscode.performance.runs`, at least 3), tolerates a run that does not complete and reports it, and compares each metric's median under B with its median under A by rules per kind, D-5's defaults and ceilings unless the module declares others (`<comparisonRules>`, such as `feed-sla-gate.sh`'s p99 `max(base × 1.10, base + 0.25 ms)` and rate 90% of base); a metric with fewer completed runs than the minimum is "not measured". The report, `target/soliscode-performance/compare/<id>/report.md` with its JSON, ends with a verdict. It writes no run record and no baseline, and its verdict enters neither the gate's outcomes nor the release check (D-14). Its configurations may differ in project factors of the host key (R-41), and the report shows both keys.

## 11. Keeping the gate a gate (R-38, R-39, R-66)

- No property, `-D`, profile or parameter raises a tolerance past its ceiling or removes a declared bound or factor (section 6.2); those are in code and in the benchmark's source, which changes only by a commit.
- Overrides, a dirty tree and the coverage agent make a run not checked, which never counts for a release (R-39).
- The guard execution `soliscode-guard-performance`, in the `performance` profile, at `validate`, fails a module that sets the plugin's version, gives it plugin dependencies (but `soliscode-performance-fixtures` at the parent's version, which only this project's child projects can resolve, section 12.2), binds an execution of it to a phase (which would run it inside the build, where a quiet machine cannot be had), or sets the API jar's version (in `dependencies` or `dependencyManagement`), compared with the installed parent's literals as the other guards do ([architecture.md](../system/architecture.md), section 5). Since `run` builds the module through `test-compile`, the guard runs first. Built (#25), with two differences: it refuses every execution of the plugin, bound or not, since none of its goals has a phase of its own and a child needs none; and it refuses every plugin dependency, until #26 adds the fixtures jar and allows it.
- A plugin invoked by full coordinates at another version escapes the guard; its records carry its version, and the release check, which the parent's version runs, refuses a record from another (section 9.2, D-21).
- What stays open: not running the gate between releases; a plugin dependency of a child's own declared as the fixtures jar with `system` scope (section 12.3), which the guard's match on `Dependency.toString()` cannot tell apart; a child release that does not call the check; deactivating the profile (`-P '!performance'`, on the approval list, D-20); a child's configuration of the guard's own execution, as for the other gates; a run record written by hand into the git directory, which the release check reads as given, as `release.sh` reads `verify.sh`'s record. Since #25, `run` refuses a skipped compile (`maven.test.skip`, `maven.main.skip`, the compiler's `skip` or `skipMain`) and classes older than their sources; a compile a child's POM unbinds (`<phase>none</phase>` on `default-compile` or `default-testCompile`) stays open, and measures an earlier build's classes only where no source is newer, such as a deleted benchmark's. The release check itself reads no fixture (section 9.2), so it always judges this host's records.

The docs mark it in #24 (R-66), each as Built, #24:
- `CLAUDE.md`: a row in "The gates a child gets" ("Performance: … run with `mvn soliscode-performance:run`, not in the build; enforced by the release check"), the paragraph's list of what stays open, the approval-list entries (the baseline goal and files, `-P '!performance'`), "Where things are" for the two modules.
- `constitution.md`: goal 2 and 3 (a gate outside the build's phases, enforced at release), section 4.2 (the three modules, and `compare` with them), section 7.
- `architecture.md`: the modules, the reactor order, the profile; `build-and-test.md`: a "Performance" section (the commands, the outcomes, what fails it, baselines and approval, the release check), "What a child adds", "What a child cannot change", the child projects; `dependency-management.md`: the new versions.
- The user guide: a page for the gate (turning it on, running it, the three outcomes, recording a baseline with approval, the call a child's release adds), and the guide's index.
- `RELEASES.md` `## Unreleased`: the gate, `.performance`, the release check call and the approval-list entry a child adds.
- In each child that turns it on, its own docs say so in a task there.

## 12. The test-side library and this project's tests

### 12.1 soliscode-test (R-08 to R-14, R-65, D-16)

Package `com.soliscode.test.performance` in soliscode-test, on HdrHistogram 2.2.2 (D-17). It has no dependency on the gate, but on `soliscode-performance-api` for `ScenarioResult`, declared without a version (the parent manages it, section 2), so that soliscode-simulator, which is not on the parent, can use it without the gate (R-65; it then names the API's version itself). A child that pins an older soliscode-test gets the parent's API jar in place of the one soliscode-test was built with, which the API's compatibility rule (section 2) makes safe:
- `LatencyRecorder`: records nanoseconds into a pre-sized `Histogram`, recording allocation-free, and reports p50, p90, p95, p99, p99.9 and max as `time` metrics (R-08).
- `OpenLoopPacer`: a fixed rate for a duration after a discarded warmup, each operation timed from its scheduled send, the achieved rate reported (R-09, M4).
- `Sweep`: the points of a parameter matrix (threads 1, 4, 8; subscribers × rates), each a case (R-10, M6).
- `AllocationAssertion`: an operation run N and 10N times on one thread, under a bound, from `com.sun.management.ThreadMXBean`; JUnit's `assumeTrue` skips it where the JVM cannot measure (R-11).
- `ProcessTopology`: processes from a jar with options, in order, ready on a log pattern or a health check within a timeout, logs kept, SIGTERM then SIGKILL, freeze and resume (`kill -STOP`/`-CONT`), sidecars with `-XX:ActiveProcessorCount` and `nice` (R-12, M9, M10).
- `StageTaps`: per-stage latency correlated by an id, with a minimum share of samples (R-13, M5).
- `HeapSoak`: samples a process's live heap (`jcmd GC.heap_info`) every 60 s and fits its slope against a limit (R-14, M18).

It is a task in soliscode-test, filed there on the user's word, released before #24 closes (#24's first criterion).

### 12.2 This project's child projects (R-61, R-67, D-9)

**Each `performance-*` project is a git repository of its own.** The invoker clones the projects into `soliscode-parent-it/target/it/`, inside this repository's working copy, where git would answer for soliscode-parent: its tree state and its `.git`. So each project has a `prebuild.groovy` (the hook this build already names, `<preBuildHookScript>prebuild</preBuildHookScript>` in `soliscode-parent-it/pom.xml`, as `license-finding` uses) that runs `git init`, writes and commits a `.gitignore` of `target/`, `build.log` and `.flattened-pom.xml` (which the invoker and flatten write after the commit), commits the cloned project, and, where a project needs one, makes a second commit (a change under `src/` for the release check's step 5) or writes run records into the project's own `<git dir>/soliscode/performance/runs/`, as a release would find them (R-62: records supplied as given). The records carry this machine's real host key: the hook first runs `<maven.home>/bin/mvn -o -B -s <the invoker's settings, src/it/settings.xml> -Dmaven.repo.local=<the test repository> soliscode-performance:host-key` in the cloned project, with the Maven of the outer build's `maven.home` and the settings the invoker gives each project, so that it sees what the project's own build sees (the invoker runs one project at a time, so this build runs alone; `-o` relies on `invoker:install` having put the plugin and its runtime dependencies, Jackson and the API jar, into the test repository) and reads `target/soliscode-performance/host-key.json`. Git commands in the project then answer for it alone: its tree is clean or dirty as the project makes it, and its records are its own. The hook runs git apart from the user's configuration (`GIT_CONFIG_GLOBAL=/dev/null`, `GIT_CONFIG_NOSYSTEM=1`, `-c commit.gpgsign=false`, `-c core.hooksPath=/dev/null`) and sets the author's and the committer's name and date, so that the commits are the same on every machine.

The plugin reads the other fixtures, named by `soliscode.performance.fixture.*` properties (the host key's factors, the machine-state readings and a clock, the runner's raw output), only through a jar that no child has: **`com.soliscode:soliscode-performance-fixtures`**, a third new module here, which holds the fixture readers (a `FixtureSource` service the plugin finds with `ServiceLoader` on its own class path; without it the plugin has only its real sources, and a fixture property fails the run). The module sets `maven.install.skip` and `maven.deploy.skip`, so neither `mvn install`, a release nor a deploy puts it in `~/.m2` or a remote repository; only the invoker installs it, into `target/it-repo`, for the child projects, at the build's version, the snapshot in `verify.sh` and `0.1.N` in `release.sh`'s run of the same projects, so fixtures work at both. (#26 checks that `invoker:install` installs a module whose own install is skipped; if it does not, a setup project installs it from the reactor's `target/`.) The child projects that use fixtures add it as the plugin's dependency; the guard (section 11) refuses every other plugin dependency and allows that one, which no child can resolve, short of building this repository's module itself or declaring a jar of its own as it at `system` scope (section 11). And a run that reads a fixture still gains nothing: a run that used a fixture says so in its result (`fixtures`) and record, a record from one never counts for the release check, and a baseline written from one is never compared with a real run (section 7.2). The release check reads no fixture at all (section 9.2): its projects' records carry the real host key, which the hook computes with `host-key`. A run from fixtures gets its outcome by the rules of section 6.4, its timings judged against the fixtures' baseline. Each project's `verify.groovy` asserts its outcome line and the finding's message.

| Project | Fixtures | Expected |
|---------|----------|----------|
| `performance-passing` | all; results within the baseline | Success, `PASSED`, compared with a baseline, the result, report and CSV written |
| `performance-no-baseline` | all; no baseline file | Success, `PASSED`, `no baseline for host`, the `baseline` command |
| `performance-regression-finding` | a case 30% slower than its baseline, both measurements | Failure, `FAILED`, naming the case, metric, value, limit, the baseline file and the re-run command |
| `performance-factor-finding` | a case 2× its reference, `max = 1.2` | Failure on the factor |
| `performance-allocation-finding` | 24 B/op against a 1.0 bound, and a case with the metric missing | Failure, naming both |
| `performance-noisy` | load 3× a quarter of the cores throughout, the clock past 30 minutes | Success, `NOT CHECKED (noisy machine)`, allocation checked |
| `performance-noisy-failed` | noisy, and an allocation bound broken | Failure: failed wins |
| `performance-too-noisy` | one case's error over its tolerance, another regressed | Failure on the other case; the first reported too noisy |
| `performance-overrides` | `-Dsoliscode.performance.forks=1` | Success, `NOT CHECKED (overrides)` |
| `performance-forks-zero-finding` | `-Dsoliscode.performance.forks=0` | Failure, refusing forks 0 |
| `performance-time-unit-finding` | a baseline entry of 100 ns/op; the case now reports 0.2 µs/op under `@OutputTimeUnit(MICROSECONDS)`, in both measurements | Failure, the regression shown as 100 ns/op against 200 ns/op |
| `performance-baseline-cases` | a case missing from the baseline and a stale entry | Success, `PASSED`, both named |
| `performance-tolerance-finding` | `<tolerances><time>0.30</time>` | Failure, naming the ceiling |
| `performance-unknown-property-finding` | `-Dsoliscode.performance.skip=true` | Failure, naming the property |
| `performance-baseline-accept` | a run failed only on baseline comparisons, then `baseline -D…=accept` | Success, the file rewritten with old and new values |
| `performance-dirty-tree` | all; a file changed after the hook's commit | Success, `NOT CHECKED (dirty tree)` |
| `performance-stale-module` | two modules, the benchmark module run with `-pl` alone after its sibling changed | Success, `NOT CHECKED (stale module …)` |
| `performance-release-check` | none; records written by the hook with the real host key: a passed full run per module of two, on the hook's commit | Success, naming each module's record |
| `performance-count-metric` | all; a scenario case reporting `p99` and a `count` metric, the baseline holding `p99` alone | Success, `PASSED`, compared with a baseline for every case and metric, the `count` metric not named as missing |
| `performance-modes` | all; one benchmark in `AverageTime` and `SampleTime`, with a baseline entry for the first only | Success, `PASSED`, the `SampleTime` case named as missing from the baseline |
| `performance-release-check-finding` | none; records with the real host key: one module's latest full run not checked, one voided by a later failed filtered run, one followed by the hook's second commit changing its `src/`, one from a fixture run, one from another plugin version, one passed but with a metric missing from its baseline | Failure, naming each module and its step |
| `performance-changed-options` | all; a case whose baseline entry was taken under `-XX:+UseSerialGC`, now under `@Fork(jvmArgsAppend = "-XX:+UseParallelGC")`, and a scenario case whose baseline lacks its new `p99` | Success, `PASSED`, not compared for every case and metric, the changed case and the missing metric named |
| `performance-fixtures-finding` | a `soliscode.performance.fixture.*` property, without the fixtures jar as the plugin's dependency | Failure, a fixture property without the fixtures jar |
| `guard-performance-fixtures-finding` | the fixtures jar as the plugin's dependency at `0-it` (installed by `setup-performance-other`) | Failure on the guard |
| `performance-real` | the machine state only; real JMH cases `spin` (`Blackhole.consumeCPU(1000)`), `sleep` (`Thread.sleep(1)`) and `noop` | Success: `noop`'s `@AllocationBound(bytesPerOp = 0.5)` met, `spin`'s `@Factor(reference = "sleep", max = 0.5)` met (spin takes microseconds, sleep a millisecond, on any machine), the outcome `PASSED`, or `NOT CHECKED` with too-noisy cases as its only cause; the groovy asserts the bound line, and the factor line as met or too noisy, never absent |
| `performance-real-finding` | as `performance-real`, with `sleep` declaring `@Factor(reference = "spin", max = 1.0)` and a case allocating 1 KiB against a 1.0 bound | Failure, `FAILED`, on the allocation bound on any machine (a bound is checked whatever the noise); the factor reported failed, or too noisy, never absent |
| `guard-performance-finding` | a plugin dependency, an execution bound to `verify`, the API jar at `0-it` (installed by `setup-performance-other`) | Failure on the guard, a message for each |
| `guard-performance-version-finding` | the plugin at `0-it`, installed by `setup-performance-other` | Failure on the guard, naming the version |
| `setup-performance-other` | none: it installs `com.soliscode:soliscode-performance-maven-plugin:0-it`, `soliscode-performance-api:0-it` and `soliscode-performance-fixtures:0-it` into the test repository, as `setup-architecture-other` does for the rules jar | Success |

The real projects use one fork, one warmup iteration and ten measurement iterations of 50 ms, set in the module's defaults (not overrides), and `@Tolerance(time = 0.25)`: with 10 samples the error is 1.51 standard deviations, so a case is within the tolerance while its iterations vary by 16.5% or less, which `consumeCPU` and `sleep(1)` do on a quiet machine. Each case takes under 2 s, so the gate's projects together add under 5 minutes to the full verify (D-9), which #26 measures and records. The plugin's unit tests cover the comparison rules, the outcome, the host key against captured outputs (R-64), the baseline writer and the release check's steps.

### 12.3 How #26 builds the comparison, the results, baselines and fixtures

#26 builds sections 5.2, 6, 7.1, 7.2 and the fixtures of 12.2, with the child projects of 12.2 but the two release-check projects (#28). The user's decision on #26 (2026-11-18): #26 builds the seams the outcome reads for the host key, the machine state and each case's effective options, and the fixture readers for them; #27 puts the real readers of section 8 behind the same seams. What that, and the rest of #26, makes concrete:

- **The host key's seam.** A `HostKey` is its factors (a sorted map), its canonical form (`name=value` per line, sorted), and its readable name (section 8.1: the arch, the model's words, `<logical>c`, `<memory>g`, the OS name and major, `jdk<feature>`, the GC; a factor that is `unknown` is left out of the readable part, never out of the canonical form; lower case, each run of other characters one `-`; then the first 8 hex digits of the canonical form's SHA-256). Until #27, the real factors are those Java gives without a command: `cpu.arch` (`os.arch`, written as 8.1 says), `cpu.logical` (`availableProcessors` in the plugin's own JVM, which the module's declared options, `ActiveProcessorCount` among them, do not touch), `memory` (the total physical memory, in GiB rounded), `os.name` (`os.name`, lower case), `jvm.vendor`, `jvm.feature`, `jvm.gc` (the runner's collectors, named `g1`, `zgc`, `parallel`, `serial`, `shenandoah` or `epsilon`), `jvm.options` (the declared options that affect performance, joined by a space) and the module's `<hostFactors>`; `cpu.model`, `cpu.physical` and `os.version` are `unknown`. When #27 reads them, every host's key changes, and a baseline recorded before it is for another key: none exists in a child yet, since no child has turned the gate on.
- **The machine state's seam.** A run's machine state is a list of readings, each `before`, `during` or `after`, with the load, the host's logical cores (the plugin's JVM's, as for the key), whether on battery, whether in low-power mode, and whether it was measured. It is noisy if any reading's load is above a quarter of the cores, or on battery, or in low-power mode (D-6), and its load is not measured if any reading is not. Until #27, the real source reads the load average before measuring and reports the end as not measured, since only #27's foreign CPU can read it without counting the run's own threads (D-19): so every real run is not checked (`load not measured`) until #27, which can only make a run stricter, never let one pass. The quiet wait, the clock, the sleep check and the time estimate are #27's (section 8.2, 8.3); `performance-noisy`'s clock past 30 minutes comes with the quiet wait.
- **Each case's effective options.** The options of a JMH case's fork's actual command line (JMH's `jvmArgs`), and of a scenario case the declared options, kept where they affect performance (every `-XX:` option, `-Xms`, `-Xmx`, `-Xmn`), in order; stored with the case's result and baseline entry, and compared as section 8.1 says. The GC each fork chose is added in #27.
- **A tree outside git.** A module whose directory is not in a git working copy has no commit to measure: its run is not checked, with the cause `dirty tree (not a git working copy)`, a form of the dirty tree. The tree is clean when `git status --porcelain --untracked-files=all` lists no path but under a `target/` directory; the tree hash is `scripts/lib/records.sh`'s (`read-tree HEAD`, `add -A` and `write-tree` in a temporary index). The tree is read before the first launch, and its commit and whether it is clean again after the last: a working copy that changed while the run measured it (clean before and dirty after, or another commit) fails the run, since what was measured is neither tree.
- **Units.** A `time` metric is converted to ns from `ns`, `us` (or `µs`), `ms`, `s`, `min`, `hr`, `day`, with or without `/op`; a `rate` to ops/s from `ops/ns`, `ops/us`, `ops/ms`, `ops/s`, `ops/min`, `ops/hr`, `ops/day`; an `allocation` is in `B/op`; a `loss` in `points` or `%` (the same number); a `count` keeps its unit. A unit not listed for its kind is a configuration error naming the case. JMH's primary metric is a `rate` in `thrpt` and a `time` in the other modes; `gc.alloc.rate.norm` is an `allocation`. A `SampleTime` case also has the metrics `p50`, `p90`, `p99` and `p99.9`, each computed per measurement iteration from `rawDataHistogram` and taken over the iterations (section 6.1). Of JMH's secondary metrics only `gc.alloc.rate.norm` is kept, and taken as 0 B/op where JMH 1.37's `gc` profiler reports `gc.alloc.rate` as zero and leaves the norm out, as it does for an iteration that allocated nothing (where `gc.alloc.rate` is missing too, the profiler did not run, and the metric is missing); `gc.count` and the others the `gc` profiler reports are not read, so a JMH case has no `count` metric (a scenario's may).
- **Tolerances.** Each of `time` (relative, for `time` and `rate`), `allocation` and `loss` from the case's `@Tolerance`, else `<tolerances>`, else the default; one above its ceiling, below zero, or not a finite number (`<time>NaN</time>`) fails the run, naming its source and the ceiling, before the runner starts where it is the module's; an `@Tolerance` element left at its default is the annotation's own "not set".
- **Too noisy, on a value of zero.** On a relative kind, `e / |v| > t`, and a zero value with a non-zero error is too noisy. A case is too noisy when any of its compared metrics is (every kind but `count`).
- **The re-measure.** Each benchmark (or scenario) with a regressed case, by its name anchored, is run once more in a launch of its own, into `raw-remeasure-<n>/`: once per name, however many of its cases regressed. That launch measures every mode, thread count and point of it, which departs from rule 3's "alone" (JMH's options can narrow a launch to one mode and one point, but not a scenario's); only the regressed cases' second measurements are used, the rest discarded. A regressed case that its re-measure did not measure, or whose second measurement lacks a metric of the first or reports it as another kind, fails the run (the runner's failure, not an outcome), so no case is decided without its second measurement. A second measurement goes through rules 1 and 2 again, rule 1 over every metric of it, as rule 1 is case-wide: too noisy, it makes the case too noisy (a not-checked cause, never passed); regressed again, the case fails; else it passes. The result keeps both (`remeasured`), and `report.md` shows the second beside the first.
- **A bound, and a threshold,** is checked on a re-measured case's second measurement too, since that is what a baseline records; whether it is an allocation bound, checked on every run, goes by its metric's kind, not its name. **A bound's metric missing** fails on every run, whether or not timings are judged, since its kind, and so whether the bound is an allocation's, cannot be known.
- **Factors.** A benchmark's `@Factor` applies to its primary metric, `score`; a scenario's to the metric it names, against the point it names. A factor between metrics of two kinds (a scenario's `latency` a time at one point and an allocation at the other) is a configuration error, on every run, as a missing reference is. Both are judged where timings are judged (section 6.4).
- **A filtered run.** It names no baseline entry stale (only a full run does), and reports a factor whose case or reference, or a threshold whose case, it did not measure as not evaluated.
- **Thresholds.** `src/performance/thresholds.json` is `{"thresholds": [{"case": <id>, "metric": <name>, "limit": <canonical unit>, "hostKeys": [<readable names>]}]}`. A file of another shape, or a threshold without a case, a metric, a numeric limit and a non-empty array of host keys, or with another key, is a configuration error, and so is a threshold for a case or metric that a full run did not measure, as a factor's reference is; one for another host is reported not applied.
- **The baseline file.** `{"format": 1, "hostKey": <readable name>, "factors": {…}, "fixtures": […], "cases": {<id>: {"jvmOptions": […], "metrics": {<name>: {"kind", "value", "error", "samples", "run", "commit", "date"}}}}}`, keys sorted, two-space indentation, each metric's object on one line. A `count` metric is not written (section 6.4). `accept` keeps a too-noisy case's old entry. A baseline whose stored host key or factors are not the run's (a file copied from another host under this key's name) fails the run as a configuration error, as does a baseline with fixtures met by a run with none, before the comparison and whatever the run's not-checked causes; no child project can show it before #27, since a real run's key is this machine's, so the plugin's unit tests cover it (`GateRunTest`, "A real run refuses a baseline recorded from fixtures").
- **The properties each goal knows.** `run`: `include`, the JMH overrides, and `fixture.host`, `fixture.machine`, `fixture.raw`; `baseline`: `baseline` and `hostKey`. Each refuses any other under `soliscode.performance.`, as section 6.2 says.
- **The outcome line.** `soliscode-performance: <module>: PASSED`, `NOT CHECKED (<causes>)`, or `FAILED (<the kinds of check that failed>: `regression`, `factor`, `bound`, `threshold`)`, after one line per failed check (6.3's message) and per case named for the baseline; a passed run with no baseline says so on a line of its own, with the `baseline` command. The result's `outcome` also holds `baselineFound` (a file for the host key exists), `comparedWithBaseline` (some metric was compared with it: not on a run whose timings are not judged, nor where every case changed), `changedFromBaseline` (the changed cases) and `comparedForEveryMetric` (a baseline compared, some metric compared with it, the run full and passed, none missing from it, none stale in it, none changed, as section 6.4 says), which #28's records read.
- **The fixtures jar.** The plugin's public package `com.soliscode.performance.plugin.fixture` holds the service contract, `FixtureSource`, and the values it returns: host factors, machine readings, and a `RawFixture` that writes a launch's raw output in place of the runner. The plugin finds sources with `ServiceLoader` on its own class loader. `soliscode-performance-fixtures` implements it, against the plugin and Jackson at `provided` scope, so that as the plugin's dependency it brings nothing else. Its files, each a path relative to the module: `fixture.host`, a JSON object of factors that replaces the real ones; `fixture.machine`, `{"readings": [{"when", "load", "logicalCores", "onBattery", "lowPower", "measured"}]}`; `fixture.raw`, a directory whose `first/` is copied into the raw directory in place of the runner's first launch, and whose `remeasure/` (or `first/`, without one) in place of each re-measure's. The runner is not started for a launch the raw fixture writes; the request is still written. A run that read a fixture says so in a warning naming each, before its measurements, so that its log never reads as a real run's.
- **Each `performance-*` project a git repository.** The prebuild hooks share one script, `soliscode-parent-it/src/it-lib/performance-git.groovy`, which the invoker names to them as the script variable `itLib`. `performance-run` and `performance-stale-module` (#25) get one too: `performance-run` stays a real run, not checked (`load not measured`) until #27, and `performance-stale-module` takes the machine and the raw fixtures, so that its run with `-am` passes and its run without it is not checked for the stale module alone (its real measurements, 5 iterations of 20 ms with no warmup, are too noisy to be judged). The stale-module check reads the class path, not the measurement, so it runs as before.
- **The guard** allows one plugin dependency, `com.soliscode:soliscode-performance-fixtures` at the parent's `revision`, with the type `jar`, and refuses every other (section 11). It matches Maven's `Dependency.toString()`, which holds no classifier, scope or `systemPath`, so the fixtures jar with a classifier, or a jar of a child's own declared as it with `<scope>system</scope>` and a `systemPath`, passes too: the first resolves nowhere, since the jar is published nowhere, and the second stays open (section 11), on the approval list as a `system`-scope dependency and a gate plugin's dependency; a run from it still says it used fixtures, never counts for a release, and is never compared with a real baseline.
- **The `baseline` goal before #30.** Its approval rules (section 7.3) are #30's, as the user's split of #24 set out: until then the goal, `remove` included, runs without the hook's prompt. No child has a baseline file before it turns the gate on, which waits for the user's word, and no real run can record one before #27.
- **What #26 writes for #27's parts.** `host.recorded` is empty, `machine.awake` is `null`, and `machine.readings` holds the seam's readings, in place of 5.2's `before`, `samples` and `after`.
- **A configuration error** (a tolerance past its ceiling, a unit not of its kind, a missing factor reference or threshold case, a factor between metrics of two kinds, a baseline from fixtures met by a real run, a baseline whose stored host key or factors are not the run's, an unknown property) prints no outcome line: the run ends on `soliscode-performance: <module>: configuration error: <message>`, and the build fails.
- **What a child sees until #27** (`RELEASES.md`, `## Unreleased`, replacing #25's "nothing it measures fails a build"): a run can fail, on an allocation bound and on a configuration error (a tolerance past its ceiling, a unit not of its kind, a factor's or threshold's case missing), and every real run is otherwise `NOT CHECKED (load not measured)`, so no baseline can be recorded from one.

## 13. soliscode-market's harness, mapped

| Capability | What replaces it |
|------------|------------------|
| M1 JMH from the build, overrides, score, unit, error, `@Param` | `run` and the runner (sections 3, 4.1); JMH's JSON read by the plugin (5.1) |
| M2 allocation from the `gc` profiler, missing metric fails | `@AllocationBound` (4.2, 6.3 rule 5) |
| M3 absolute ns/op budgets, ratios between cases | thresholds (6.3 rule 6), `@Factor` (4.2) |
| M4 open-loop paced load, correlated, p50 to max, coordinated omission | soliscode-test's `OpenLoopPacer`, `LatencyRecorder` (12.1) in a scenario (4.3) |
| M5 per-stage taps with a coverage ratio | `StageTaps` (12.1) |
| M6 throughput sweeps, rates, back-pressure, loss | `Sweep`, scenario points (4.3, 12.1), the `rate` and `loss` kinds (6.1) |
| M7 thresholds as data, formulas, minimum ratios, absolute limits held back on a noisy host | `thresholds.json` per host key (6.3 rule 6), per parameter value; a minimum sample ratio as a scenario's own `loss`-kind metric; not-checked timings on a noisy host (6.4) |
| M8 A/B over interleaved runs, medians, minimum runs, rules per kind, report | `compare` (10) |
| M9 fault injection, external metric | `ComparisonConfiguration.freeze`/`resume` (10), `ProcessTopology` (12.1); an external metric as a scenario metric |
| M10 multi-process topologies, sidecars with CPU limits | `ProcessTopology` (12.1) |
| M11 in-JVM topologies, a fresh JVM per test class | a fresh JVM per JMH fork and per scenario point (4.3) |
| M12 one JVM option set for every JVM, no coverage agent, off by default | `<jvmOptions>` (4.4); the gate runs only on its command (3) |
| M13 a standalone runner with scenarios, JSON or CSV | `run` with scenarios (4.3), `result.json`, `result.csv` (5.2) |
| M14 a structured result file | `result.json` (5.2) |
| M15 run metadata | the host key and the recorded factors (8.1), the machine state (8.2), the tree (5.2) |
| M16 history, comparison with earlier runs, a re-run policy | baselines (7), run records (9.1), the re-measure (6.3 rule 3) |
| M17 noise control: quiet wait, awake, pinning, idle mode, development against reference hardware | 8.2; the idle mode as a project factor (8.1); hardware told apart by the host key |
| M18 a long soak with a verdict a release can require | `HeapSoak` in a scenario (12.1): its slope is a metric with a scenario bound, held on every host (4.3, 6.3 rule 5), and the module's run, which the release check requires, includes it |

## 14. The requirements, traced

| Requirement | Section |
|-------------|---------|
| R-01 | 4.1, 3 (`test-compile` with the gates) |
| R-02 | 3 |
| R-03 | 4.1, 4.4 |
| R-04 | 4.3, 4.4 |
| R-05 | 3, 4.1 |
| R-06, R-07 | 4.2, 6.3 |
| R-08 to R-14 (R-08 must; the rest should) | 4.3, 12.1 |
| R-20, R-21, R-22 | 5 |
| R-30, R-31 | 7.1 |
| R-32 | 7.2 |
| R-32a | 7.3 |
| R-33 | 6.2, 6.3 |
| R-34 | 6.3 rules 4, 5 |
| R-36, R-36a, R-37 | 6.3, 6.4 (R-36a's causes, with a stale module as a form of the dirty tree, 9.1) |
| R-38 | 6.2, 11 |
| R-39 | 4.4, 6.4, 11 |
| R-40, R-40a, R-41, R-42, R-45 | 8.1, 8.2 |
| R-50, R-50a, R-52, R-55 | 8.2, 6.3, 8.3 |
| R-56 | 10 |
| R-60 | 2, 15 ("What a child adds") |
| R-61, R-67 | 12.2 |
| R-62, R-62a | 9 |
| R-63 | 16 |
| R-64 | 8.1, 12.2 |
| R-66 | 11 |
| R-68 | 2 |

The shoulds are met too: R-09 to R-14 (12.1), R-23 (5.2), R-35 (6.3), R-43, R-44 (8.1), R-51, R-54 (8.2), R-53 (6.3), R-65 (12.1).

## 15. What a child adds, and the decisions

To turn the gate on in a module, a child adds:
- an empty `.performance` file in the module (R-60);
- its benchmarks in `src/test/java`, with JMH as #20 says, and any scenarios with their `META-INF/services` file;
- optionally, in the module's POM, the plugin's configuration: `jvmOptions`, `defaults`, `tolerances` (up to the ceilings), `hostFactors`, `configurations`, `comparisonRules`, `cpuSet`; and `src/performance/thresholds.json`;
- its baselines, recorded with the user's approval, under `src/performance/baselines/`;
- the release check's call in its `release.sh` (R-62a), and the approval-list entry in its `CLAUDE.md` (R-32a), each in a task in that child.

None is required of a child that does not turn the gate on, so moving to the release that has it needs nothing.

Decided by the user on 2026-11-18, on #23:

| Id | Question | Decision |
|----|----------|----------|
| D-15 | The gate's shape | A Maven plugin here, with an API jar here, turned on by `.performance` |
| D-16 | The test-side library's home | soliscode-test, `com.soliscode.test.performance` |
| D-17 | New dependencies | HdrHistogram 2.2.2, Jackson databind 2.x, the Maven plugin API (build only) (section 16) |
| D-18 | The A/B comparison's home | A goal of the plugin, `compare` |
| D-19 | How D-6's load is read during a run, where the run's own threads would make it noisy | Before measuring, the load average; during the run and at its end, the foreign CPU, the system's less the run's own processes' (section 8.2) |
| D-20 | `-P '!performance'` | On `CLAUDE.md`'s approval list, as the other gates' profiles are |
| D-21 | A record made by another version of the plugin | Does not count for a release: after moving to a new parent, each module is run again (stricter than D-11) |

## 16. Dependencies (R-63, D-17)

Each version is a property of the parent; #24 takes the current release on Maven Central when it adds each, and records the date.

| Dependency | Licence | Scope, and who uses it |
|------------|---------|------------------------|
| JMH, `org.openjdk.jmh:jmh-core` and `jmh-generator-annprocess` (#20) | GPL-2.0 with the Classpath exception (`GPL-2.0-only` by `license-merges.txt`, #8) | the API jar, compile; a child, test, through the profile's API dependency and #20's processor |
| HdrHistogram, `org.hdrhistogram:HdrHistogram` 2.2.2 | CC0 1.0 or BSD-2-Clause, its POM naming both; #24 checks the licence gate maps the names, and adds a merge if not | soliscode-test, compile; a child that uses the library, test |
| Jackson, `com.fasterxml.jackson.core:jackson-databind` 2.x (with `jackson-core` and `jackson-annotations`) | Apache 2.0 | the plugin, compile: on the plugin's class path in Maven, never on a child's |
| `org.apache.maven:maven-plugin-api`, `maven-core`, `org.apache.maven.plugin-tools:maven-plugin-annotations`; `maven-plugin-plugin` | Apache 2.0 | this project's plugin module only, `provided`; the plugin plugin in this project's build |

`maven-core` brings Guice, Sisu, Plexus, Guava and others at `provided` scope, which the licence gate (every scope), `dependencyConvergence` and `banDuplicateClasses` check in the plugin module. #24 lists their licences and any convergence or duplicate-class finding before adding them; a licence entry, an exception or an exclusion any of them needs is a change to a gate, and goes to the user. JMH is at compile scope in the API jar, and through it in soliscode-test: #19's planned rule for shipped scopes, if built, must treat a test library's compile scope as the test scope it reaches children at, as #20 notes for JMH.
