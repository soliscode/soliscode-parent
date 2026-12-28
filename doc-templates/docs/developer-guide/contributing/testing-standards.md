# Testing standards

For how to *run* the tests, see [Running tests](../getting-started/running-tests.md).

## What must be tested

| Change | Tests it needs |
|---|---|
| Bug fix | A test that fails without the fix |
| New feature | Tests of its behaviour, through the public API |
| Public API change | Tests for every new or changed public class and method |
| Refactoring | The existing tests pass unchanged |
| A code sample in the docs | Compiled and run by hand before the merge, or kept as a test | <!-- GUIDANCE: say which the library does -->

## Coverage

The coverage gate fails the build when a module's line coverage is below its `jacoco.minimum.coverage`, or when any method misses more than 3 of its complexity ([the parent's coverage page](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/coverage.md)).

{{PROJECT_NAME}}'s minimum is **{{COVERAGE_MINIMUM}}**, set in `pom.xml`. <!-- GUIDANCE: for several modules, give each module's minimum, as its POM sets it. -->

- Don't lower the minimum to make a change pass. Changing it is the maintainer's decision.
- A new or changed class should not lower the coverage.
- Coverage is a guide, not the goal. A meaningful assertion is worth more than a line run without one.
- Never pass `-DskipTests`, `-Dmaven.test.skip.exec=true` or `-Djacoco.skip=true` to a build you rely on: without tests, the coverage check passes without checking ([Ground rules](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/07-ground-rules.md#dont-skip-the-tests-or-the-coverage-check)).

## Mutation score

The mutation gate changes the main code a piece at a time and fails the build when the tests notice too few of the changes: fewer than the module's `mutation.minimum.score`, set in `pom.xml`. Before a merge it measures the changed lines alone. <!-- OPTIONAL: only on a parent release after 1.1.0, which has the gate -->

- Answer a missed change with a better assertion, not a lower minimum.
- Leaving a change or a test out (`mutastic.yaml`, `.mutastic/ignores.yaml`, `@DoNotMutate`) is the maintainer's decision, with a reason.

## Test organisation

- Tests are in `src/test/java`, in the same package as the class they test.
- A test class ends in `Test`, and only a test class does: Surefire runs no other. An abstract base class of tests starts with `Abstract`.
- A test method's name is plain camelCase, with no underscores. Checkstyle fails one with an underscore. Put the readable sentence in `@DisplayName`.
- JUnit 6 and AssertJ, at the versions the parent manages. {{OTHER_TEST_LIBRARIES}} <!-- OPTIONAL -->
- Fixtures and test data: `{{FIXTURES_DIR}}` <!-- OPTIONAL -->

```java
@Test
@DisplayName("{{BEHAVIOUR_IN_A_SENTENCE}}")
void {{TEST_METHOD}}() {
    assertThat({{ACTUAL}}).isEqualTo({{EXPECTED}});
}
```

## Writing good tests

- **One behaviour per test**, named after that behaviour.
- **Deterministic:** no reliance on the clock, the network or an unseeded random source.
- **Fast:** a unit test takes milliseconds. Measure speed in a benchmark, not a test.
- **Isolated:** no mutable state shared between tests.

## Mocks and test doubles

{{MOCKING_POLICY}} <!-- GUIDANCE: for example "Mock only at the edges of the system (the file system, the clock). Prefer a real object or a small fake." -->

## Flaky tests

A flaky test is a bug. Open an issue for it, and fix it before the next release. Don't disable it without an issue that says why.

<!-- OPTIONAL: delete if the library has no benchmarks -->
## Benchmarks

A JMH benchmark is in `src/test/java`, named `*Benchmark`, never `*Test`. The build checks its code but never runs it. Where a module has `.performance`, the [performance gate](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/performance.md) checks its results against limits and a baseline before a release. Changing a baseline needs the maintainer's approval.

## See also

- [Running tests](../getting-started/running-tests.md)
- [Coding standards](coding-standards.md)
