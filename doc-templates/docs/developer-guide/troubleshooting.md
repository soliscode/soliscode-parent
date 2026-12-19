# Troubleshooting the development environment

<!-- GUIDANCE: Add an entry whenever a contributor gets stuck. Organise by symptom. For a gate's failure,
     link to the parent's troubleshooting page rather than explaining the gate again. -->

## First steps

```sh
java -version              # 25
mvn -version               # 3.9 or later
mvn -B clean
scripts/verify.sh
```

## Setup

### Maven cannot find `com.soliscode:soliscode-parent:{{PARENT_VERSION}}`

**Cause:** Maven could not download the parent from Maven Central: the build ran offline (`-o`), your Maven settings send every download to a mirror without Central's artifacts, or the version is before 1.1.0, the first release deployed to Central.
**Fix:** build once with the network and a mirror that has Central, and keep `<parent>` at 1.1.0 or later. A parent before 1.1.0 is installed as its guide says, in [Installing a release on another machine](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/08-maintainers.md#installing-a-release-on-another-machine).

### `verify.sh` refuses to run

**Cause:** `MAVEN_ARGS` is set, or a `-D` is set in `MAVEN_OPTS`, `JAVA_TOOL_OPTIONS`, `_JAVA_OPTIONS` or `JDK_JAVA_OPTIONS`, which would change the build without showing it.
**Fix:** unset the variable it names, and run it again.

## Build

### A gate fails the build

**Cause:** the code breaks one of the parent's rules.
**Fix:** find the gate's message in the output. The parent's [Troubleshooting](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/06-troubleshooting.md) page explains each one, and how to fix it. Don't turn the gate off: there is no switch that does, and the build refuses a change to a gate.

### `mvn validate` cannot resolve a sibling module

**Cause:** in a library with several modules, a module's licence check needs the jar of a module it depends on, which `validate` has not built.
**Fix:** run `mvn -B compile` instead ([the parent's page](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/06-troubleshooting.md#mvn-validate-cannot-resolve-a-sibling-module)). <!-- OPTIONAL: delete for a library with one module -->

### The pre-commit hook fails, or two builds clash

**Cause:** the hook starts Maven. Two Maven builds at once share `target/` and `~/.m2`, and break each other.
**Fix:** wait for the other build to end, then commit again.

### {{SYMPTOM}}

**Cause:** {{CAUSE}}
**Fix:** {{FIX}}

## Tests

### `-Dtest` fails with "No tests matching pattern"

**Cause:** in a library with several modules, a module with no test of that name fails.
**Fix:** add `-pl <module>`, or `-Dsurefire.failIfNoSpecifiedTests=false` ([Running tests](getting-started/running-tests.md#running-a-subset)).

### The build refuses Surefire's `argLine`

**Cause:** a plain `<argLine>` in Surefire's configuration would replace JaCoCo's agent, and the coverage check would then pass without measuring anything. The build refuses one at `validate`.
**Fix:** put extra JVM flags in the `argLine` property, or after `@{argLine}` ([the parent's page](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/04-everyday-work.md#extra-jvm-flags-for-your-tests)).

## Docs build

### A class or method is missing from the API reference

Check that it is public or protected, and has a comment. See [Documentation standards](contributing/documentation.md#the-api-reference). Build the Javadoc with `mvn -B site`, and look in `target/site/en/apidocs/`.

## Still stuck?

Ask in an [issue](https://github.com/{{GITHUB_REPO}}/issues), with the output of `java -version`, `mvn -version` and the failing build.

## See also

- [Development environment](getting-started/dev-environment.md)
- [Building](getting-started/building.md)
