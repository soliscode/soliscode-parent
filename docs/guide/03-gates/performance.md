# Performance

This page helps you turn the performance gate on in a module, run it, read what it says, record a baseline, and add its check to your release.

**Since 0.1.11:** the performance gate is new. A library on 0.1.10 or earlier does not have it.

## What it checks

The performance gate measures a module's [benchmarks](../04-everyday-work.md#benchmarks) (and any scenarios, which [build-and-test.md](../../design/reference/build-and-test.md#performance) describes) and compares each result with limits you write and with a [baseline](../09-glossary.md#baseline): the results of an earlier run on the same kind of machine. It fails when a check fails:

| Check | Written as | It fails when |
|-------|------------|---------------|
| An allocation bound | `@AllocationBound(bytesPerOp = 0.5)` on a benchmark | The benchmark allocates more bytes per operation than the bound |
| A factor | `@Factor(reference = "noop", max = 1000.0)` on a benchmark | The benchmark is more than `max` times slower than its reference, measured in the same run |
| A threshold | `src/performance/thresholds.json`, per [host key](../09-glossary.md#host-key) ([its format](../../design/performance/design.md#123-how-26-builds-the-comparison-the-results-baselines-and-fixtures), under "Thresholds") | A result is past the limit written for that machine |
| A regression | The module's baseline for this machine | A result is worse than its baseline by more than the tolerance (10% for a time, by default; [`@Tolerance`](../../design/performance/design.md#62-tolerances-r-33-r-38) on a benchmark changes it, up to a ceiling), and again when it is measured a second time |

Unlike the other gates, it is not part of `mvn verify`. A benchmark needs a quiet machine, which a full build is not, so the gate runs on its own command. It is enforced when you release: the release check (below) fails unless each module's latest full run on your machine passed.

A benchmark with a factor and an allocation bound, from the parent's `performance-run` [child project](../09-glossary.md#child-project):

```java
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.infra.Blackhole;

import com.soliscode.performance.AllocationBound;
import com.soliscode.performance.Factor;

/// Two benchmarks the gate measures: one that spins, and one that does nothing, with an allocation bound.
public class ProbeBenchmark {

    /// Spins for a few hundred nanoseconds.
    @Benchmark
    @Factor(reference = "noop", max = 1000.0)
    public void spin() {
        Blackhole.consumeCPU(100);
    }

    /// Does nothing, and allocates nothing.
    ///
    /// @param blackhole JMH's sink
    @Benchmark
    @AllocationBound(bytesPerOp = 0.5)
    public void noop(final Blackhole blackhole) {
        blackhole.consume(1);
    }
}
```

## Turning it on

In each module whose benchmarks it should gate:

1. Write JMH benchmarks in `src/test/java`, as [Everyday work](../04-everyday-work.md#benchmarks) shows.
2. Add an empty file named `.performance` to the module's root, beside its `pom.xml`. It turns on the parent's `performance` profile, which adds the gate's API jar (`com.soliscode:soliscode-performance-api`, for `@Factor`, `@AllocationBound` and `@Tolerance`) to your test dependencies, and the gate's plugin to your build.
3. Optionally, configure the plugin in the module's POM, without a version. Without it, each benchmark runs as JMH's average time in ns, in 3 forks of 4 warmup and 5 measured iterations of 1 s each, on 1 thread, and that is a good start. The `performance-run` child project uses much shorter settings, which suit a test and not a real measurement:

   ```xml
   <plugin>
     <groupId>com.soliscode</groupId>
     <artifactId>soliscode-performance-maven-plugin</artifactId>
     <configuration>
       <jvmOptions>
         <jvmOption>-Xmx256m</jvmOption>
       </jvmOptions>
       <defaults>
         <forks>1</forks>
         <warmupIterations>1</warmupIterations>
         <measurementIterations>5</measurementIterations>
         <time>50ms</time>
       </defaults>
     </configuration>
   </plugin>
   ```

4. If you work with Claude Code, add two entries to your `CLAUDE.md`'s approval list: changing a baseline under `src/performance/baselines/` by any means (the `baseline` command, an edit, `git rm`, `git checkout`), and `-P '!performance'` ([Recording a baseline](#recording-a-baseline)).
5. Commit all of it. The gate judges only a clean tree.

Don't give the plugin a version, dependencies or an execution of your own, or the API jar a version: the [gate guard](../09-glossary.md#gate-guard) fails the build if you do.

## Running it

From the library's root (in a library of one module, `<module>` is `.`):

```bash
mvn -B soliscode-performance:run                    # every module with .performance
mvn -B -pl <module> -am soliscode-performance:run   # one module, with the modules it depends on built first
```

The command builds the module up to `test-compile`, so the gate guard, the enforcer, Checkstyle, the licence gate and ErrorProne run first; no test runs. Then it waits for a quiet machine (up to 30 minutes), and runs each benchmark in a JVM of its own. Close what you can, and keep the machine on mains power and awake.

A run from the `performance-run` child project. It measured on a real machine, with only its wait for a quiet machine simulated, which the warning left out here says:

```
[INFO] --- soliscode-performance:0.1-SNAPSHOT:run (default-cli) @ performance-run ---
…
[INFO] soliscode-performance: performance-run: measured 2 cases; the runner's output is in …/performance-run/target/soliscode-performance/raw
[INFO]   com.soliscode.it.ProbeBenchmark.noop[mode=avgt,threads=1] score = 0.2435 ± 0.01277 ns (5 samples)
[INFO]   com.soliscode.it.ProbeBenchmark.noop[mode=avgt,threads=1] gc.alloc.rate.norm = 2.916e-05 ± 5.451e-06 B/op (5 samples)
[INFO]   com.soliscode.it.ProbeBenchmark.spin[mode=avgt,threads=1] score = 124.5 ± 1.153 ns (5 samples)
[INFO] soliscode-performance: performance-run: com.soliscode.it.ProbeBenchmark.noop[mode=avgt,threads=1]: bound @AllocationBound(bytesPerOp = 0.5): passed
[INFO] soliscode-performance: performance-run: com.soliscode.it.ProbeBenchmark.spin[mode=avgt,threads=1]: factor @Factor(reference = "noop", max = 1000.0): passed
[INFO] soliscode-performance: performance-run: no baseline for host arm64-apple-m5-pro-18c-64g-macos-27-jdk25-g1-8671f04b: no regression was checked; record one from a passed full run on a clean tree with mvn soliscode-performance:baseline -pl . -Dsoliscode.performance.baseline=record
[INFO] soliscode-performance: performance-run: the result, report and CSV are in …/performance-run/target/soliscode-performance/20261119T200350Z-75bf
[INFO] soliscode-performance: performance-run: run record …/performance-run/.git/soliscode/performance/runs/20261119T200350Z-75bf.json
[INFO] soliscode-performance: performance-run: PASSED
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
```

The result is in `target/soliscode-performance/<run id>/`: `report.md` to read, `result.json` and `result.csv` for tools. Each run in a git working copy also leaves a run record in your clone's `.git` directory, which the release check reads and which is never committed. `mvn -B soliscode-performance:host-key` prints the host key of your machine without measuring anything.

For a quick look, `-Dsoliscode.performance.include=<regex>` measures only the benchmarks whose name matches, and is compared with the baseline for those alone. `-Dsoliscode.performance.forks=1` (or another JMH setting on the command line) makes the run `NOT CHECKED`. Neither is a full run, and neither counts for a release.

## When to run it

**From the next release:** you run the gate before a release, not before every merge, and only on the modules the release check names.

- **Before a merge**, no run is needed. While you work on a change to performance, run what shows its effect: one module, or the benchmarks it touches, with `-Dsoliscode.performance.include=<regex>`.
- **Before a release**, run the release check ([below](#the-release-check)). It names each module that needs a new run. A module's last passing run keeps counting until something under `src/main/` changes, in that module or any other, since one module's benchmarks often measure another's code, or until one of the module's own baselines changes other than by the `baseline` command from that run. A change to a benchmark or another test source, a POM, `.mvn/`, `.performance` or a document does not make a new run necessary. Run the gate on the modules the check names. A new or changed benchmark is best measured, and its baseline recorded, when you add it, though no merge requires it.

## The three outcomes

The module's last line is its outcome:

| Outcome | What it means | The build |
|---------|---------------|-----------|
| `PASSED` | Every check passed; an earlier line says so when no baseline was compared | Succeeds |
| `NOT CHECKED (<causes>)` | The timings could not be trusted, so they were recorded but not judged. Allocation bounds are still checked. The causes include a busy machine (`noisy machine`), battery or low-power mode, a machine that slept, uncommitted changes or untracked files (`dirty tree`), JMH settings given on the command line (`overrides`), and a benchmark whose results varied too much (`too-noisy cases`) | Succeeds; run it again when the cause is gone |
| `FAILED (<checks>)` | A check failed; each failure is printed before it, with the command that measures that benchmark alone | Fails |

A regression, from the `performance-regression-finding` child project:

```
[INFO] soliscode-performance: performance-regression-finding: re-measuring com.soliscode.it.Bench.get, which regressed
[WARNING] soliscode-performance: performance-regression-finding: failed (regression): com.soliscode.it.Bench.get[mode=avgt,threads=1] score = 131.0 ns, limit 110.0 ns from its baseline src/performance/baselines/arm64-fixture-cpu-8c-16g-fixture-os-1-jdk25-g1-34e5bcf5.json; re-run it alone: mvn soliscode-performance:run -pl . -am -Dsoliscode.performance.include='^com\.soliscode\.it\.Bench\.get$'
…
[WARNING] soliscode-performance: performance-regression-finding: FAILED (regression)
[INFO] ------------------------------------------------------------------------
[ERROR] BUILD FAILURE
```

A busy machine, from the `performance-noisy` child project, which waited the full 30 minutes:

```
[WARNING] soliscode-performance: performance-noisy: the machine stayed noisy for 30 minutes (load 6.000 of 8 cores, a quarter 2.000), so it is measured anyway, and the run is not checked
…
[INFO] soliscode-performance: performance-noisy: NOT CHECKED (noisy machine)
```

Both of these child projects measure on stand-in data, so their host keys name a `fixture` machine; yours names your own.

## Recording a baseline

A baseline is a file under `src/performance/baselines/`, one per host key, that you commit. The first time, in this order:

1. Commit `.performance` and the benchmarks, so the tree is clean.
2. Run the gate: `mvn -B soliscode-performance:run -pl <module> -am`. It must pass, with no include or JMH setting on the command line.
3. Record the baseline from that run: `mvn -B soliscode-performance:baseline -pl <module> -Dsoliscode.performance.baseline=record`.
4. Review the new file, and commit it.
5. Run the gate again. This run is compared with the baseline, and it is the one the release check needs.

**From the next release:** after an `update` from a run that was compared with the baseline for every benchmark and metric, you need not run again. The `baseline` command notes which run it wrote the file from, and committing that file, and nothing under `src/main/`, keeps that passed run counting for the release check. After a `record` the run had no baseline to compare with, and after an `accept` it failed, so neither counts: run again, as in step 5. A baseline you edit by hand, or write from another run, never keeps a run counting.

Use `update` in place of `record` when the file exists, and `accept` after a run that failed only because it regressed against the baseline (when the slower code is what you want). Then commit, and run again, as in steps 4 and 5. `remove`, with `-Dsoliscode.performance.hostKey=<key>`, deletes one. Each prints every value it changes. An `accept`, from the `performance-baseline-accept` child project:

```
[INFO] --- soliscode-performance:0.1-SNAPSHOT:baseline (default-cli) @ performance-baseline-accept ---
[INFO] soliscode-performance: performance-baseline-accept: com.soliscode.it.Bench.get[mode=avgt,threads=1] score: 100.0 -> 131.0 ns
[INFO] soliscode-performance: performance-baseline-accept: accept: wrote src/performance/baselines/arm64-fixture-cpu-8c-16g-fixture-os-1-jdk25-g1-34e5bcf5.json from run 20261119T200242Z-931d; review it, and commit it
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
```

**Only with approval.** A baseline decides what counts as a regression, so changing one is like changing a test's expected value. Record, update, accept or remove one, or edit, delete or check out a baseline file, only with the approval of whoever owns the library, and review the change before you commit it. If you work with Claude Code, the approval-list entry you added (step 4 of [Turning it on](#turning-it-on)) says so, and the shared plugin's approval hook asks you before a `baseline` command, an edit of a file under `src/performance/baselines/`, and a shell command that writes to that directory by name ([Claude Code](../10-claude-code.md)). It does not see every command that could change one (`git checkout <commit>`, say): the rule holds for those too.

## The release check

Add the check to your library's release script, after its verify and before it changes the version:

```bash
mvn -B soliscode-performance:release-check
```

Run it from the library's root, with every module (no `-pl`), on a clean tree: an uncommitted change or an untracked file fails every module. For each module with `.performance`, it fails unless the module's latest full run on this machine passed, was compared with its baseline for every benchmark and metric, ran on a clean tree with this version of the plugin, was not followed by a failed or unfinished run (one you stopped), and was made on the code being released (no change under `src/`, to a POM or to `.mvn/` since).

**From the next release:** "the code being released" means the main code: the run keeps counting after a change to a test source, a POM or `.mvn/`, and fails only after a change under `src/main/`, in any module, or to the module's baselines that the `baseline` command did not write from that run.

From the parent's `performance-release-check` child project:

```
[INFO] soliscode-performance: release-check: alpha: record alpha-1 (2026-01-01T00:00:00Z, commit 651afa4074d2)
[INFO] soliscode-performance: release-check: beta: record beta-1 (2026-01-01T00:00:00Z, commit 651afa4074d2)
[INFO] soliscode-performance: release-check: PASSED (2 modules)
```

A module that fails is named with the reason and the command that makes a new record:

```
[WARNING] soliscode-performance: release-check: changed: step 5: since the record's commit 1e3d60b34064, changed/src/main/resources/note.txt changed, so it is not the release's code; make a record with: mvn soliscode-performance:run -pl changed -am
…
[WARNING] soliscode-performance: release-check: baseline-edited: step 5: since the record's commit 91ae5a626fd6, baseline-edited/src/performance/baselines/host.json changed, and the baseline goal did not write it from the run baseline-edited-1: run the module again, and update its baseline from that run; make a record with: mvn soliscode-performance:run -pl baseline-edited -am
…
[ERROR] Failed to execute goal com.soliscode:soliscode-performance-maven-plugin:0.1-SNAPSHOT:release-check (default-cli) on project performance-release-check-finding: soliscode-performance: release-check: FAILED (8 of 9 modules) -> [Help 1]
```

In a library with no `.performance` file, the check passes with nothing to check, so you can add the call before you turn the gate on.

## What stays open

These are not blocked by the build, and are against the [ground rules](../07-ground-rules.md):

- **Turning the profile off**, `-P '!performance'`. Never use it.
- **Changing a baseline without approval** (above).
- **Releasing without the release check.** A release script that does not call it is not checked.
- **A benchmark or a limit changed since the last run.** From the next release, the last passing run keeps counting after a change to test sources or a POM, so a new or changed benchmark is not measured until main code changes. Run the module when you change one, and record its baseline.

## See also

- [Everyday work, Benchmarks](../04-everyday-work.md#benchmarks): writing a JMH benchmark.
- [build-and-test.md, "Performance"](../../design/reference/build-and-test.md#performance): every command, setting and cause in full, scenarios, and the A/B comparison, `compare`, a report beside the gate.
- [design.md](../../design/performance/design.md): how the gate is built, and why.
