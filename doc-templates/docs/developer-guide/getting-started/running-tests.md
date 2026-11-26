# Running tests

## Run everything

```sh
scripts/verify.sh
```

The full build from clean: every test and every gate, with the coverage check last. It records a green build for the tree, which a release needs. Run it before you say a change is done. `mvn -B verify` runs the same build without the record.

No CI runs the tests. They run on your machine, and the record shows they passed.

## Test suites

<!-- GUIDANCE: One row for each kind of test the library has. Delete the rows it does not have. -->

| Suite | Command | Location | Needs |
|---|---|---|---|
| Unit | `mvn -B test` | `src/test/java` | Nothing |
| Integration | `mvn -B verify` | `src/test/java`, classes named `*IT` | Nothing; tagged `release`, a release's run only; tagged `on-demand`, `-P soliscode-on-demand` only | <!-- OPTIONAL: delete if the library has no integration tests -->
| {{SUITE}} | `{{SUITE_COMMAND}}` | `{{SUITE_DIR}}` | {{SUITE_NEEDS}} | <!-- OPTIONAL -->
| Benchmarks | `mvn -B test-compile exec:exec@soliscode-benchmark` | `src/test/java`, classes named `*Benchmark` | A quiet machine | <!-- OPTIONAL: delete if the library has no benchmarks -->

Surefire runs the classes named `*Test`, and no others. Failsafe runs the classes named `*IT` after them, by their JUnit tag: untagged before every merge, `@Tag("release")` before a release, `@Tag("on-demand")` only when asked. Integration tests do not count for coverage. The [parent's categories](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/design/reference/categories.md) say which run when.

## Running a subset

```sh
mvn -B -Dtest='{{TEST_CLASS}}' test                  # one class
mvn -B -Dtest='{{TEST_CLASS}}#{{TEST_METHOD}}' test  # one method
```

Stop at `test`. At `verify`, the coverage check would measure only the tests you ran. In a library with several modules, add `-pl <module>`, or `-Dsurefire.failIfNoSpecifiedTests=false`, since a module with no test of that name fails ([parent's guide, "One test"](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/04-everyday-work.md#one-test)).

## Coverage

```sh
mvn -B verify
```

The report is `target/site/jacoco/index.html`<!-- GUIDANCE: in a library with several modules, each module's own target/site/jacoco/index.html -->. The coverage gate fails the build below the module's `jacoco.minimum.coverage`. What it expects is in [Testing standards](../contributing/testing-standards.md#coverage).

<!-- OPTIONAL: delete if the library has no benchmarks -->
## Benchmarks

The JMH benchmarks run on their own, never in the build:

```sh
mvn -B test-compile exec:exec@soliscode-benchmark
mvn -B test-compile exec:exec@soliscode-benchmark -Djmh.args='-foe true -f 1 -wi 0 -i 1 -r 100ms {{BENCHMARK_CLASS}}'
```

The second is a quick check of one benchmark. In a library with several modules, install the others first (`mvn -B -DskipTests install`), then add `-pl <module>`. The [parent's guide](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/04-everyday-work.md#benchmarks) shows how to write and run one.

<!-- OPTIONAL: delete if no module has a .performance file -->
## The performance gate

A module with a `.performance` file has its benchmarks gated against their limits and a baseline. It runs before a release, not before each merge:

```sh
mvn -B soliscode-performance:run                    # every module with .performance
mvn -B -pl <module> -am soliscode-performance:run   # one module
```

It waits for a quiet machine, so close what you can, and keep the machine on mains power and awake. Recording a baseline needs the maintainer's approval. The [parent's performance page](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/performance.md#running-it) says how to run it, when, and what its outcomes mean.

## Debugging tests

{{DEBUGGING_TIPS}} <!-- GUIDANCE: e.g. how to attach a debugger with -Dmaven.surefire.debug, or where the test reports are (target/surefire-reports/) -->

## See also

- [Testing standards](../contributing/testing-standards.md)
- [CI and the Javadoc site](../maintainers/ci-cd.md)
