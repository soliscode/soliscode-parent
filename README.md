# SolisCode Parent

The shared build of the SolisCode Java libraries: a parent POM, `com.soliscode:soliscode-parent`, the jar of files its gates read, `com.soliscode:soliscode-build-tools`, and the architecture gate's ArchUnit rules, `com.soliscode:soliscode-architecture`. A library that inherits the parent builds with Java 25, the same plugin and library versions as the others, and every gate: Checkstyle, Javadoc, ErrorProne and NullAway, a coverage check, the Maven enforcer, a licence check, and shared architecture rules.

Releases are `1.1.N`, from 1.1.0 on, deployed to Maven Central by hand: the parent, build-tools, the architecture rules and the performance gate's API jar and Maven plugin, always together at one version, so a library needs no local install of them ([RELEASES.md](RELEASES.md)). The current release is 1.1.0; the releases before it, `0.1.1` to `0.1.19`, were installed into `~/.m2` alone and are not on Central. Since 0.1.8, each release's tag also holds the Claude Code plugin the SolisCode libraries share, `soliscode`, and is pushed to GitHub so a library can pin the plugin to it ([Claude Code: the shared plugin](docs/guide/10-claude-code.md)).

The Javadoc of the architecture rules and the performance gate's API and plugin is published at <https://soliscode.github.io/soliscode-parent/latest/>, and the newest three releases each at `https://soliscode.github.io/soliscode-parent/<version>/` (since 0.1.19; older ones leave the site, #41).

**New here? Read the [user guide](docs/guide/README.md)**: how to put a library on the parent, what each check does, and how to fix a build that fails.

## Using it

In the library's root POM (the release, `1.1.N`, which Maven downloads from Central):

```xml
<parent>
  <groupId>com.soliscode</groupId>
  <artifactId>soliscode-parent</artifactId>
  <version>1.1.0</version>
  <relativePath/>
</parent>
```

Then add what every library adds: a `.mvn/jvm.config` for ErrorProne, an empty `.errorprone` file, a `jacoco.minimum.coverage` and, from the next release, a `mutation.minimum.score` and a `soliscode.api.baseline` in each module with main code, its own `revision`, `.flattened-pom.xml` in its `.gitignore`, and its own `<url>` and `<scm>`. The guide's [Getting started](docs/guide/02-getting-started.md) walks through each; [build-and-test.md](docs/design/reference/build-and-test.md), "What a child adds", is the reference.

## Building it

Java 25 and Maven 3.9 or later.

```bash
scripts/verify.sh --iterate  # the iteration category, while coding: the fast checks and the child project passing alone, unrecorded
scripts/verify.sh          # a merge's verify: the plugin's and scripts' tests alone where the branch changes only the plugin, scripts outside the build or documents, else the full verify
scripts/verify.sh --full   # the full verify: builds the child projects that show each gate pass or fail (the performance ones only with --release, when the performance gate's code changed since the last tag)
mvn -B install             # install 1.1-SNAPSHOT into ~/.m2
```

[CLAUDE.md](CLAUDE.md) is the guide to working on this repository; the design is under [docs/design/](docs/design/).

## Licence

Apache License 2.0 ([LICENSE.txt](LICENSE.txt)), copyright Evan Bergstrom ([NOTICE](NOTICE)). The build-tools jar bundles the JDK's Javadoc stylesheet, under the Universal Permissive License ([licenses/UPL-1.0.txt](licenses/UPL-1.0.txt)).

## Contributing

[CONTRIBUTING.md](CONTRIBUTING.md) says how to propose a change. Every outside contribution needs a signed [contributor licence agreement](CLA.md) ([who has signed](CLA-SIGNATURES.md)).
