# SolisCode Parent

The shared build of the SolisCode Java libraries: a parent POM, `com.soliscode:soliscode-parent`, and the jar of files its gates read, `com.soliscode:soliscode-build-tools`. A library that inherits the parent builds with Java 25, the same plugin and library versions as the others, and every gate: Checkstyle, Javadoc, ErrorProne and NullAway, a coverage check, the Maven enforcer, and a licence check.

Releases are local: `0.1.N`, installed into `~/.m2` ([RELEASES.md](RELEASES.md)).

## Using it

In the library's root POM:

```xml
<parent>
  <groupId>com.soliscode</groupId>
  <artifactId>soliscode-parent</artifactId>
  <version>0.1.1</version>
  <relativePath/>
</parent>
```

Then add what every library adds: a `.mvn/jvm.config` for ErrorProne, an empty `.errorprone` file and a `jacoco.minimum.coverage` in each module with main code, and its own `revision`. [build-and-test.md](docs/design/reference/build-and-test.md), "What a child adds", has each, with the exact `jvm.config`.

## Building it

Java 25 and Maven 3.9 or later.

```bash
scripts/verify.sh          # the full verify: builds fourteen child projects that show each gate pass or fail
mvn -B install             # install 0.1-SNAPSHOT into ~/.m2
```

[CLAUDE.md](CLAUDE.md) is the guide to working on this repository; the design is under [docs/design/](docs/design/).

## Licence

Apache License 2.0 ([LICENSE.txt](LICENSE.txt)).
