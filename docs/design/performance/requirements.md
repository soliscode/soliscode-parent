# Performance framework and gate: requirements

The requirements of #21, gathered on #22: a performance testing framework every SolisCode project can use, and a performance gate on it that a child gets from the parent. The design (#23, [design.md](design.md)) is written from this document, and must meet every **must**; the build is #24, on #20's management of JMH, in #25 to #30, which built the gate here (design.md marks each part; the test-side library is soliscode/soliscode-test#69).

Each requirement has an id, a level (**must** or **should**) and its sources:

- **U**: the user's requirement of 2026-11-18, on #21 (baselines kept per host architecture and configuration).
- **M*n***: capability *n* of soliscode-market's harness (section 2, "What a replacement must provide").
- **C**, **Q**, **S**, **W**, **T**: soliscode-common, soliscode-quant, soliscode-simulator, soliscode-webui, soliscode-test (section 3).
- **P**: this project's constitution (`docs/design/system/constitution.md`) and `CLAUDE.md`.
- **D-*n***: the user's decisions, in section 6.
- The soak suite and the hosts named in sections 2.1 and 3.

## 1. Terms

- **Benchmark**: one measured case, a JMH benchmark method (with its `@Param` values) or a scenario of the framework's own (a paced load, a latency test).
- **Metric**: one number a benchmark gives: a score (ns/op, ops/s), a latency percentile, a rate, an allocation per operation, a loss ratio.
- **Host key**: the identity of the machine and configuration a result was measured on (section 4.4). A result is compared with a baseline only if their host keys are equal. An A/B comparison (R-56) compares two configurations on one machine, whose keys may differ in a project's own factors (R-41).
- **Baseline**: the accepted value of each metric for one host key, kept in the project's repository.
- **Run**: one execution of a project's benchmarks, producing a result file. A gate run has one of three outcomes: passed, failed or not checked (R-36a); an A/B comparison (R-56) gives a report instead.

## 2. soliscode-market's harness

`market-perf-tests` in soliscode-market (HEAD `331e2bc6`, on parent 0.1.9), with the soak suite and the cluster spike. Paths are relative to that repository.

### 2.1 Inventory

| Part | What it measures | How it is run | Pass/fail | Output, host data |
|------|------------------|---------------|-----------|-------------------|
| Module wiring (`market-perf-tests/pom.xml`) | | ITs skipped unless `-Dskip.perf.tests=false` (`:22`, `:190`); Surefire off (`:180`); Failsafe `forkCount=1`, `reuseForks=false`, one JVM per IT class (`:196-197`); `argLine` without JaCoCo's agent, ZGC, `AlwaysPreTouch`, `UseLargePages`, `Xms`=`Xmx` 4g, `-Xshare:off`, `-Dagrona.disable.bounds.checks=true`, preview, add-opens (`:201-215`); `jacoco.minimum.coverage` 0.00; the ITs' class comments name `-Djacoco.check.skip=true` for a run (`MarketDataLatencyIT.java:54`) | | |
| JMH 1.37 benchmarks (`src/main/java/.../perf/alloc/`): `BrokerPathBenchmark`, `MatchingThreadHotPath`, `MdFanOutIsolationBenchmark` (`@Param listenerParkMicros` 0, 1000, with a pump thread), `OrderLifecycleAllocationBenchmark`, `RelayDrainThreadHotPath` | ns/op of the matching broker's fan-out, the market-data channel's send, an order lifecycle, a relay decode | Only through JUnit ITs calling JMH's `Runner` API; benchmarks in main code, since the processor is added to the main compile (`:158-173`); `AverageTime`, 3×1 s warmup, 3×1 s measurement, 1 fork | | |
| `BrokerPathLatencyIT`, `MdFanOutIsolationIT` | JMH score per benchmark and `@Param` | Failsafe | Absolute ns/op budgets (50,000, 2,000), hard-coded; a ratio between two `@Param` values < 10 | `PERF ...` log lines only |
| `HotPathAllocationProfilingIT` | `gc.alloc.rate.norm` from JMH's `gc` profiler | Failsafe | < 1.0 B/op per benchmark; fails if the metric is missing | log lines |
| `SustainedThroughputIT` (and copies for topology B and multi-JVM) | FIX order-entry round trip p50–max, cross-to-fill, cancel, cancel-replace; achieved rate | Failsafe; in-JVM Spring Boot venue, FIX clients over loopback; open-loop `parkNanos` pacing at `market.perf.rate` for `market.perf.duration`, with a warmup rate and time, warmup discarded | p99 < `market.perf.p99-threshold-ms` (5 ms, 30 ms multi-JVM), overridable | log lines |
| `LatencyTaps` (`market-matching`) | Per-stage latency, six stages correlated by `ClOrdID` | `-Dmarket.perf.latency-taps=true` | A stage with under 90% of samples is `DROPPED` | log lines |
| `MarketDataLatencyIT` (and copies for B, B-relay, C) | Snapshot round trip, subscribe to first snapshot, book change to push | Failsafe | p99 < 50, 100, 20 ms; more than 50% of samples paired | log lines |
| `MarketDataThroughputIT` (and copies) | Achieved rate per subscriber, back-pressure, loss, over subscribers {1, 2, 4} × target rates | Failsafe; busy-spin pacing, warmup, drain and settle windows | None: report only | log lines |
| `MassOperationsLatencyIT`, `SessionLifecycleLatencyIT`, `AdminEventLatencyIT` (and copies) | Mass cancel and status tails, logon and test-request round trips, admin command to effect | Failsafe | p99 limits, some as formulas (`20 + N/2` ms), minimum report ratios (≥ 85%) | log lines |
| Multi-JVM harness (`TopologyBMultiJvmPerfBase`) | | Spawns three role JVMs from a boot jar with a generated overlay, in order; boot found in the log with a 60 s timeout; SIGTERM then SIGKILL | | per-process logs |
| `EventFeedLoadExtension` | A sidecar's lag, sampled every 100 ms | Spawns a feed JVM under `nice -n 10`, `-XX:ActiveProcessorCount=2`; health check | | log line |
| `BenchmarkMain`, `BenchmarkConfig` | FIX round trip and achieved rate for three scenarios (single and multi session, multi instrument) | `exec:exec` (exec-maven-plugin 3.1.0, pinned in the module), `-Dbenchmark.ops`, `.warmup`, `.duration`, `.instruments`, `.sessions`, `.format`, `.output` | None | `benchmark-results.json` (`timestamp`, `config`, `scenarios[]` with `name`, `targetOps`, `actualOps`, `totalOrders`, `latencyMs` p50, p95, p99, p999, max) or CSV (`scenario,targetOps,actualOps,totalOrders,p50Ms,p95Ms,p99Ms,p999Ms,maxMs`); no host data; nothing reads it |
| `feed-sla-gate.sh`, `parse-feed-sla.py` | The six topology-B gates with and without the event feed, and with the broker frozen for 20 s (`kill -STOP`) | `scripts/feed-sla-gate.sh [runs-per-mode]`: interleaved base and feed runs, each a separate `mvn verify -Dit.test=... -Djacoco.check.skip=true` (`:47`), failures tolerated; parses the logs with regular expressions | A/B rules in the script: p99 ≤ max(base × 1.10, base + 0.25 ms); rate ≥ 90% of base; loss ≤ base + 0.5 points; allocation < 1.0 and ≤ base + 0.01; at least 3 runs per mode, else "not measured"; absolute limits not applied (the user's decision there, 2026-10-01) | `report.md`; `batch.txt` with `sysctl` CPU, cores, memory and `uptime` |
| `MatchingClusterLatencyBenchmark` (`market-cluster`) | Ack latency through Aeron, one process against a three-member cluster; bytes allocated per command; GC counts | JUnit, excluded by tag; multi-process | Every order acknowledged | p50, p90, p99, p99.9, max from the scheduled send time (corrects coordinated omission) |
| `HeapSoakIT`, `soak-suite.sh` (`market-soak-tests`) | Live-heap slope over 20 or 390 minutes | A release's boot jar in its own JVM; `jcmd` every 60 s; waits for a quiet machine (load under half the CPUs), runs under `caffeinate -i` | Alive, trades > 0, no rejects, slope < 0.5 MB/min; `release.sh --public` needs a pass within 10 commits | `run.properties` (Java version, OS name, version and arch, CPUs), `load.csv`, `result.properties`, kept under the git directory |

Gaps the harness's own docs name: `benchmark-spec.md` asks for `Mode.SampleTime`, HdrHistogram, coordinated-omission correction, CPU pinning, the performance governor, a report with the hardware, GC flags and JMH settings, and results stored with the commit; none is built. HdrHistogram is not used (percentiles come from a sorted `long[]`). The development host's fingerprint is hand-written in `performance-targets.md:257-270`.

### 2.2 What a replacement must provide

M1 JMH run from the build, benchmarks in test sources or a module, through JMH's `Runner` with overrides of iterations, time, forks and JVM arguments, reading score, unit, error and `@Param` values. M2 an allocation check from JMH's `gc` profiler, failing when the metric is missing. M3 absolute ns/op budgets and ratios between cases. M4 an open-loop paced load (rate, duration, warmup rate and time) with send and receive correlated per request, p50 to max, optionally corrected for coordinated omission. M5 per-stage taps with a coverage ratio. M6 throughput sweeps over a parameter matrix, with rates, back-pressure and loss. M7 thresholds as data, including formulas and minimum sample ratios, and absolute limits that can be held back on a noisy host while relative ones apply. M8 A/B comparison over interleaved runs with medians, a minimum run count, tolerance rules per metric kind, and a report with a verdict. M9 fault injection mid-run (freeze an external process) and sampling an external metric. M10 multi-process topologies: role JVMs from a jar, ordered start, readiness, logs, teardown, sidecars with CPU limits. M11 in-JVM topologies, one fresh JVM per test class. M12 one JVM option set for the forked test JVM, a standalone runner and JMH's forks, without the coverage agent, off by default. M13 a standalone runner with scenarios and JSON or CSV output. M14 a structured result file, not scraped log lines. M15 run metadata: CPU, cores, memory, OS, JVM and its options, GC, load, commit, time. M16 history: results kept, compared with earlier runs, a re-run policy. M17 noise control: wait for a quiet machine, keep it awake, optional pinning on Linux, the spin or park mode recorded, development hardware told apart from reference hardware. M18 a long soak with heap-slope tracking and a verdict a release can require.

## 3. The other projects

| Project | Today | What it needs |
|---------|-------|---------------|
| soliscode-common (parent 0.1.9) | Hand-timed JUnit benchmarks (`SeriesBenchmark`, `ConcurrentSeriesBenchmark`: `System.nanoTime`, median of 5, one JVM per subject because shared call sites skewed results 4×, adapters so the old code on `main` can be run in a worktree); allocation test design for `ConcurrentIntObjectArrayMap` (N against 10N calls under 1 KB, a negative control); `ContentionCoordinator` from soliscode-test | Factors against a baseline case in the same run: `get` within 1.2× of `AtomicReferenceArray.getAcquire`, single-threaded and with a writer (#42); "no slower than `TreeMap`", "within 3×", constant from 1k to 1M points (`series.md:247-251`); re-run when the reference case drifts over 10% between runs; results with machine and JMH settings recorded |
| soliscode-quant (parent 0.1.8) | Allocation-free unit tests (100,000 lookups under 1,024 bytes, `assumeTrue` where the JVM cannot measure); #31 designs `quant-benchmarks` | Goal 2: a benchmark gate "failing a run slower than the baseline for its machine type by more than the stated margin", results keyed by CPU model, cores and JDK, kept in the repository, a baseline recorded when none exists; "a baseline alone meets nothing: it guards a target once met"; `-prof gc` for allocation-free paths; scaling on 1, 4 and 8 threads |
| soliscode-simulator (not on the parent) | `ScaleMeasurementTest` (multi-process, `-Dscale.run=true`, CSV per run, report only); an allocation test with a 16 KB bound | End-to-end scenario runs that report; overhead comparisons (metrics on against off, #110; FIXP against FIX 4.4, #138); lock hold and wait times; CPU and heap per run |
| soliscode-webui (parent 0.1.9) | Nothing in Java; `perf.spec.ts` skipped by default, its ratio varying over 4× between runs minutes apart (#224) | Absolute SLOs (p95, p99, rates) evaluated against a load model in CI (#26); JMH for the view engine, the conflation map, the codec, command routing and CEL (#33), "regression-tracked, informational not gating"; a soak; startup times |
| soliscode-test (parent 0.1.9) | `ContentionCoordinator`, `AssertNoDeadlocks`, the `@Slow`, `@VerySlow`, `@ConcurrencyTest` tags | Nothing of its own; a likely home for test-side helpers |

Hosts: this machine is an Apple M5 Pro, arm64, 18 cores, 64 GB; soliscode-market's and soliscode-simulator's figures were taken on an Intel i9-8950HK (6 cores, 12 threads) under macOS 15.6. No project but soliscode-webui has CI, and its runners' hardware is unstated. Noise the projects name: other sessions' builds (load average 15 to 35), the machine sleeping, the JaCoCo agent (about 3× slower).

## 4. Requirements

### 4.1 Writing and running benchmarks

| Id | Requirement | Level | Sources |
|----|-------------|-------|---------|
| R-01 | A child writes JMH benchmarks in its test sources, or in a module of its own, with the versions the parent manages (#20), and every gate on. | must | M1, C, Q, W |
| R-02 | Benchmarks run with one command from the project root, for the whole project or one module, and for one benchmark by name. | must | M1, M13 |
| R-03 | A benchmark never runs in a gate's ordinary test run (Surefire's `default-test`, the architecture gate's execution), and never with the coverage agent. | must | M12, C, Q, S |
| R-04 | Each benchmark runs in a JVM of its own (a JMH fork, or a fresh process per scenario), with the JVM options the project declares for its benchmarks applied to every such JVM, and the options recorded with the result. | must | M11, M12, C |
| R-05 | JMH's settings (mode, warmup, measurement, forks, threads, time unit) are the benchmark's own, with project-wide defaults, and an override on the command line for a quick run that is never compared with a baseline. | must | M1 |
| R-06 | A benchmark can declare cases measured in the same run and the factor each must stay within relative to a named reference case (for example `get` ≤ 1.2 × `AtomicReferenceArray.getAcquire`), including under contention (JMH `@Group` or thread counts). | must | M3, C (#42, `series.md`), S (#110, #138) |
| R-07 | Allocation per operation from JMH's `gc` profiler is a metric like any other; a benchmark can require it below a bound (for example 1.0 B/op), and a missing metric fails. | must | M2, C, Q, S |
| R-08 | Latency distributions: a test or scenario can record per-operation latencies into a histogram and report p50, p90, p95, p99, p99.9 and max, without allocating on the measured path. | must | M4, W, S |
| R-09 | Open-loop paced load at a fixed rate for a duration, after a discarded warmup, measuring from the scheduled send time (coordinated omission corrected), and reporting the achieved rate. | should | M4, W |
| R-10 | Parameter sweeps (thread counts 1, 4, 8; subscribers × rates) reported per point. | should | M6, Q, C |
| R-11 | An allocation assertion for unit tests: an operation run N and 10N times on one thread allocates under a bound, skipped (not passed) where the JVM cannot measure it. Today three projects copy this code. | should | C, Q, S |
| R-12 | Multi-process scenarios: start processes from a jar with options, wait for readiness, keep their logs, stop them, and freeze or resume one mid-run. | should | M9, M10, S |
| R-13 | Per-stage latency taps, correlated by an id, with a minimum share of samples. | should | M5 |
| R-14 | A long soak that tracks the live heap's slope and gives a verdict. | should | M18, W |

### 4.2 Results

| Id | Requirement | Level | Sources |
|----|-------------|-------|---------|
| R-20 | Every run writes one structured, machine-readable result file (JSON), with each benchmark's metrics, units, error or confidence interval, sample count and parameters. Nothing is scraped from logs. | must | M14, M13 |
| R-21 | The result file records the run's metadata: the host key (section 4.4) and, beside it, what is recorded but not part of the key: the git commit and whether the tree was clean, the time, the load average before and after, the JMH version, and the command's overrides. | must | M15, U, C, Q |
| R-22 | A human-readable report (Markdown) of each run, with every metric's value, its baseline, the change, and a verdict per benchmark and for the run. | must | M8, C |
| R-23 | CSV export of a run, for spreadsheets. | should | M13 |

### 4.3 Baselines and the gate

| Id | Requirement | Level | Sources |
|----|-------------|-------|---------|
| R-30 | A baseline is kept for each host key, and a result is compared only with the baseline of its own host key. | must | U, Q |
| R-31 | Baselines live in the child's repository, as text a review can read, with each host key's baseline readable apart from the others, so that a change to one is a reviewed commit. | must | Q, M16 |
| R-32 | A baseline in a child's repository is recorded only by an explicit command, from a passed run (R-36a) on a clean tree, and updated the same way, or, to accept a regression on purpose, from a run on a clean tree that failed only on its baseline comparisons (its factors, absolute thresholds and allocation bounds passed), with no not-checked cause but a too-noisy benchmark, and no value written for a too-noisy benchmark (D-12); never as a side effect of a gate run. The change shows each metric's old and new value. | must | Q ("a baseline alone meets nothing"), M16, U (D-12) |
| R-32a | A baseline in a child's repository is never recorded, updated or removed without the user's approval in the current session (D-8). The command that records, updates or removes one is one the plugin's approval hook recognises (a Maven goal, or a script the hook inspects), and the hook asks the user before it runs. A change to a baseline file by other means (an edit, `git rm`, `git checkout`) is put on `CLAUDE.md`'s approval list, here and in each child; the plugin asks before an Edit or Write under the baseline path, and a shell command that changes one relies on the list. The entry in each child's `CLAUDE.md` is a change in that child, made on the user's word. Fixtures in the parent's own tests (R-67) are not baselines in this sense. | must | U (D-8), P |
| R-33 | The gate fails a run in which a metric changes for the worse past its tolerance and outside its measured error (D-5). Tolerances are per metric kind, with the parent's default, and a value a child sets per project or per benchmark, at most the parent's ceiling. | must | Q, M8, U (D-5) |
| R-34 | The gate fails a run that breaks a relative factor (R-06) or an allocation bound (R-07). These need no baseline and apply on every host. | must | C, M2, M3 |
| R-35 | Absolute thresholds (an SLO such as p99 < 5 ms) can be declared, and apply only on the host keys they name, since a limit for one machine means nothing on another. | should | M7, W, M17 |
| R-36 | When no baseline matches the host key, the run still applies R-34 and R-35, passes if they pass, and says plainly that no regression was checked, with the command that records a baseline (D-4). The same holds for each benchmark case that has no entry in an existing baseline (a new benchmark or `@Param` value): the run names each such case, and adding its entries is a baseline update, under R-32 and R-32a. A baseline entry for a case that no longer exists is named by the run too, and removing it is a baseline update under the same rules. | must | U (D-4), Q |
| R-36a | A gate run has one of three outcomes (D-10). **Passed**: every check applied and none failed; it says whether a baseline was compared. **Failed**: a check failed. **Not checked**: the run was taken on a noisy machine (R-50, R-50a), on a dirty tree, with JMH overrides (R-05), or with the coverage agent, or a benchmark in it was too noisy (R-52); it says which. The outcome is failed if any check that applies failed, else not checked if any cause applies, else passed. Only failed exits non-zero. Allocation bounds (R-07), which noise does not move, are checked on every run. When the cause is the machine, the tree, overrides or the coverage agent, timings are recorded but not judged; when it is only that some benchmarks were too noisy, the other benchmarks' timings are judged, and can fail the run. A run from fixtures (R-67) gets its outcome by these same rules, its timings judged against the fixtures' values. Only a passed run compared with a baseline counts for a release (R-62). | must | U (D-10), M7, P |
| R-37 | A failed run says which benchmark and metric failed, its value, the limit and where the limit came from (baseline file, factor, bound), and the command that re-runs only that benchmark. | must | P (`CLAUDE.md`: every gate's finding names what failed) |
| R-38 | No property, `-D`, profile or switch a child can set raises a tolerance above the parent's ceiling (D-5), raises or removes a bound or factor a benchmark declares, or turns a comparison off while still reporting passed. A child's own tolerance can be stricter than the parent's default, or looser up to the ceiling. This holds within a run; whether a run happens at all is enforced at release (R-62, R-66). | must | P (goal 3, "The gates stay gates") |
| R-39 | A run with JMH overrides (R-05), with the coverage agent, or on a dirty tree is not checked (R-36a). | must | P, M12 |

### 4.4 The host key

| Id | Requirement | Level | Sources |
|----|-------------|-------|---------|
| R-40 | The host key is computed, not hand-written, from: the CPU architecture, the CPU model, the number of logical and physical cores, the memory size, the OS name and major version, the JVM vendor and feature version, and the JVM options that affect performance (GC, heap size, `-XX` flags, `ActiveProcessorCount`) (D-3). Each factor is read from the source in R-40a. | must | U (D-3), Q, M15 |
| R-40a | Where each factor comes from, on macOS and on Linux. A factor that cannot be read is recorded as `unknown` and kept in the key, so a key with an unknown factor matches only a key with the same unknown, never a known one. | must | U |
| R-41 | A project can add factors of its own to the key (for example a spin or park idle mode, a transport, a topology), declared in its build, not on the command line. | must | U, M17 |
| R-42 | Factors that change performance but are not stable (load average, power source, low-power mode, the Linux CPU frequency governor, thermal state) are recorded with each run, not made part of the key; those D-6 names make a run not checked (R-50). | must | U (D-6), M17, W (#224), S |
| R-43 | The key is readable (a short name such as `arm64-apple-m5-pro-18c-64g-macos-27-jdk25-zgc`, with the full factor list beside it), so that a reviewer sees which machine a baseline is for. | should | U |
| R-44 | A run in a container or VM records that, and the CPU limits it sees. | should | W, M10 |
| R-45 | The JVM's patch version (25.0.1 against 25.0.2) is recorded, not keyed (D-3). | must | U (D-3) |

The sources for R-40a. The design may find better ones; it must say which it uses.

| Factor | macOS | Linux |
|--------|-------|-------|
| CPU architecture | `os.arch` | `os.arch` |
| CPU model | `sysctl -n machdep.cpu.brand_string` | `model name` in `/proc/cpuinfo` (on arm64, `lscpu`'s `Model name`) |
| Logical, physical cores | `sysctl -n hw.logicalcpu hw.physicalcpu` | `nproc --all`; distinct `core id` per `physical id` in `/proc/cpuinfo` |
| Memory | `sysctl -n hw.memsize` | `MemTotal` in `/proc/meminfo` |
| OS name, major version | `os.name`; `sw_vers -productVersion` | `os.name`; `ID` and `VERSION_ID` in `/etc/os-release`, with the kernel's major.minor |
| JVM vendor, feature version, options | `java.vendor`, `Runtime.version().feature()`, the forked JVM's input arguments | the same |
| Load average (recorded) | `getSystemLoadAverage` | the same |
| Power source (recorded) | `pmset -g batt` | `/sys/class/power_supply/*/online` for a mains supply; no supply listed means mains |
| Low-power mode (recorded) | `pmset -g` `lowpowermode` | the active `powerprofilesctl` profile (`power-saver`), where present |
| CPU governor (recorded) | none | `/sys/devices/system/cpu/cpu*/cpufreq/scaling_governor` |
| Thermal state (recorded) | `pmset -g therm` | `/sys/class/thermal/thermal_zone*/temp` |
| Container or VM (recorded) | `sysctl -n kern.hv_vmm_present` | `systemd-detect-virt`, the cgroup CPU limit |

### 4.5 Noise and time

| Id | Requirement | Level | Sources |
|----|-------------|-------|---------|
| R-50 | Before measuring, the gate checks the machine is quiet (D-6: load average at most a quarter of the logical cores, on mains power, low-power mode off; on Linux, low-power is the `power-saver` profile where one exists) and waits for it at most 30 minutes (D-9); if it stays noisy, the run is not checked (R-36a). | must | U (D-6, D-9), M17, S, W (#224), the soak suite (section 2.1) |
| R-50a | The same state is sampled during the run and at its end; a run that became noisy is not checked. | must | U (D-6), S |
| R-51 | The machine is kept awake for the run (`caffeinate` on macOS, its equivalent elsewhere, or a check that it did not sleep). | should | M17, S |
| R-52 | Each compared metric is measured over enough forks and iterations that its error is within its tolerance; a benchmark whose error is wider than its tolerance is reported as too noisy, and the run is not checked. | must | U (D-5), M8, C, W |
| R-53 | A regression past tolerance is re-measured once before it fails, and both measurements are reported. | should | M8, C (the 10% re-run rule) |
| R-54 | Optional CPU pinning and isolation on Linux. | should | M17 |
| R-56 | An A/B comparison, on a command of its own: the same benchmarks run under two configurations a project declares (for example with and without a sidecar process), interleaved over N runs each, each metric's median compared by rules the project declares per metric kind (D-5's defaults and ceilings unless it declares others; `feed-sla-gate.sh`'s are such rules), with a minimum run count before a metric is judged, a run that fails to complete tolerated and reported, and a report with a verdict. The verdict is a report: it enters neither R-36a's outcomes nor the release check (D-14). A configuration names steps the project supplies to start, stop, freeze and resume what it needs (soliscode-market's broker, its feed, `kill -STOP`), which the framework calls around and during the runs (D-2). | must | M8, M9, D-2, D-14 |
| R-55 | Before measuring, the gate estimates a module's run time from its benchmarks' settings, and warns, naming the benchmarks that take longest, when the estimate is over 20 minutes, the quiet wait apart (D-9); the run goes ahead, and its outcome is unchanged (D-13). The default settings keep a module of up to 20 benchmarks within the limit. | must | U (D-9, D-13) |

### 4.6 How a child uses it

| Id | Requirement | Level | Sources |
|----|-------------|-------|---------|
| R-60 | A child turns the gate on in a module by something it adds to that module, as for the other gates, and the list of what a child adds says what that is. | must | P (goal 2) |
| R-61 | The gate is shown passing and failing in child projects under `soliscode-parent-it/src/it/`, each failure by its own cause (a regression past baseline, a broken factor, an allocation bound), and the not-checked outcome by a noisy run, each asserting its outcome (R-36a). | must | P ("Every gate shown failing") |
| R-62 | The parent ships a release check a child's release calls: given the release's tree, it fails unless, for every module with the gate on, that module's latest full run (by time) on the release host's host key is a passed run compared with a baseline (R-36a), covering every benchmark case in the module, each compared with a baseline entry, with the release host's host key, on the release's tree or on a commit since which no file under any module's `src/main/` changed, and no baseline file of the module but one the `baseline` goal wrote from that run (D-11, narrowed by D-23 on #33: design.md, sections 9.2 and 15). Since D-23, "every benchmark case in the module" is every case at the record's commit: a case added or changed in test sources since is not covered (D-23), a route that stays open (R-66). A full run of a module is one with no filter (R-02) and no overrides (R-05), of every benchmark case in it; it may be a run of the module alone or part of a run of several. The latest full run is chosen from full runs only, so a filtered or overridden run never becomes a module's record, whatever it covers. Then, separately, any failed run of any part of the module on that host key after it voids the record. A later full run that is not checked (a noisy machine) also takes the place of an earlier passed one, so the release waits for a passed full run after it; this is intended (D-10). It applies to a child with the gate on in some module (R-60). It is tested here with run records supplied as fixtures, which the check accepts only in the parent's tests; a record supplied this way is read as given, and counts unless it says it came from a run that used fixtures (R-67). | must | U (D-1, D-4, D-11), M18 |
| R-62a | Each child's own `release.sh` calls the check: a task in each child, filed on the user's word, and `RELEASES.md` tells a child to add the call. A child whose release does not call it skips the gate, a route that stays open, as deactivating a gate's profile does. | must | U (D-1), P |
| R-63 | Every version the framework needs is managed by the parent; a new dependency (HdrHistogram, others) is the user's decision. | must | P |
| R-64 | The framework works on macOS arm64 and x86-64 and on Linux x86-64 and arm64. Factor detection (R-40a) is tested on each against captured outputs of its commands (by the user's decision on #27, macOS arm64's captured and the others' written by hand from each command's documented format, each marked so, where no such host is at hand); a run on real hardware is required on macOS arm64, the host there is, and on the others where a host exists. | must | the hosts in section 3 |
| R-65 | Projects not on the parent (soliscode-simulator) can use the test-side library, without the gate. | should | S |
| R-66 | The constitution (goals 2 and 3, sections 6 and 7), `CLAUDE.md`'s gates paragraph and table, `build-and-test.md` and the user guide (`docs/guide/`, a page for the gate: turning it on in a module, running it, the three outcomes, recording a baseline with approval, and the call a child's release adds) describe the performance gate as it is: run on a command of its own, not in the build, enforced by the release check (R-62); and they list what stays open (not running it between releases; a release that does not call the check; since D-23, a benchmark or limit added or changed in test sources, or a POM changed, after a module's record, which still counts until main code changes). | must | U (D-1), P |
| R-67 | The gate's own tests can fix the host key, the tree's state, the machine-state readings and, for the comparison, the measured results, from fixtures that the framework reads only in the parent's tests, so that the child projects of R-61 give the same outcome on every machine and at any load; a real measurement is shown by checks that hold on any machine (an allocation bound, a factor between a sleep and a no-op). A run that used any fixture says so in its result file and never counts for the release check (R-62). Together they add at most 5 minutes to this project's full verify (D-9). | must | P ("Gates that a child can turn off" in the review focus), U (D-9) |
| R-68 | Java code in this project is only what implements the gate (the comparison, the host key, the release check); the test-side library (R-08 to R-14) lives in another project, which the design names. | must | P (section 4.2) |

## 5. Not required

- Replacing soliscode-market's domain scenarios (its FIX clients, topologies, Spring Boot venues). The framework gives them the building blocks (R-08, R-09, R-12, R-13, R-20); the scenarios stay in soliscode-market, written on the framework, by D-2.
- Load tests against a deployed staging system and SLOs read from Prometheus (soliscode-webui #26): that is a deployed system's test, not a build's.
- A shared store of results across machines or developers, and CI: the gates run on the developer's machine (P, section 4.2).

## 6. Decisions

Decided by the user on 2026-11-18:

| Id | Question | Decision |
|----|----------|----------|
| D-1 | When does the gate run? | Its own command, not the full verify, since a quiet machine and minutes of measurement cannot be had in every verify; and a child's release refuses a tree with no passing run on record, as soliscode-market's soak gate does (R-62, R-62a, R-66). |
| D-2 | How much of soliscode-market's harness the framework itself provides | The generic parts (R-01 to R-14, results, baselines, the gate); soliscode-market's scenarios move onto them in a task of its own there. |
| D-3 | Which factors make the host key | R-40's list, with the JVM's feature version keyed and its patch version recorded only (R-45). |
| D-4 | A run on a host with no baseline | Passes its relative and absolute checks, and is reported as "no baseline for this host", with the command to record one; the release check requires a baseline for the release host. |
| D-5 | Tolerances | A tolerance t per metric kind: 10% by default on time and rate metrics, and a child may set any value up to a ceiling of 25%. A change fails only if it is beyond t and outside the measured error; a benchmark whose error is wider than t is too noisy (R-52). Allocation may rise by 0.01 B/op by default, at most 0.1 B/op; a loss ratio by 0.5 percentage points by default, at most 2. (Restated on the design review's finding that "10%, or the measured error if larger" had no bound.) |
| D-6 | What counts as a noisy machine | Load average above a quarter of the logical cores, on battery power, or low-power mode on. |
| D-7 | soliscode-quant#31, which designs the same gate for quant | Superseded by #21; quant's benchmarks and targets (its goal 2) are met on the shared gate in a quant task, filed on the user's word. |
| D-8 | Who may change a baseline | No baseline is recorded, updated or removed without the user's approval in the current session (R-32a). |
| D-9 | How long it may take | A default gate run of one module at most 20 minutes; the wait for a quiet machine at most 30 minutes; the gate's child projects at most 5 minutes added to this project's full verify. |
| D-10 | How a not-checked run ends | Three outcomes, passed, failed and not checked; only failed exits non-zero; not checked never counts for a release, and still checks allocation bounds (R-36a). |
| D-11 | Which run counts for a release | For each module with the gate on, its latest full run (no filter, no overrides) on the release host's host key, passed, not followed by a failed run of any part of it, compared with a baseline for every benchmark case in it, with the release host's host key, on the release's tree or on a commit since which no file under any module's `src/`, no POM, no baseline file and no `.mvn/` file changed; narrowed by D-23 (design.md, section 15, the user's decision on #33, 2026-11-21) to `src/main/` and the module's baselines not written from that run. Modules' runs may be separate and are combined (the user's decision on the design review's round 5); full runs only, and the voiding by a later failed run, from the reviews' rounds 6 and 7, for the user to confirm. A run that did not finish voids as a failed run does (D-22, design.md section 15, the user's decision on #28). |
| D-14 | Is the A/B comparison part of the gate? | No: it runs on a command of its own, and its verdict is a report that enters neither the gate's outcomes (R-36a) nor the release check (R-62). |
| D-12 | Accepting a regression on purpose | A baseline may be updated, with the user's approval (D-8), from a run that failed only on its baseline comparisons; the change shows the old and new values (R-32). |
| D-13 | A module whose run would exceed 20 minutes | The gate warns before measuring, and runs anyway (R-55). |
