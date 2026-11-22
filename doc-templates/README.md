# {{PROJECT_NAME}}

<!-- GUIDANCE: Two badges only, on one line: the licence and the API reference. They are static shields.io
     images, since no pipeline builds the library. If the project is private, its Pages site is for members
     only, and the API reference link works only for them. -->
[![Licence: Apache-2.0](https://img.shields.io/badge/licence-Apache--2.0-blue)](LICENSE.txt)
[![API reference: Javadoc](https://img.shields.io/badge/API%20reference-Javadoc-informational)]({{PAGES_URL}}/latest/)

<!-- GUIDANCE: One sentence. What it is and who it is for. Avoid words a newcomer would not know. -->
**{{PROJECT_NAME}}** is a Java library for {{TARGET_AUDIENCE}} that {{CORE_BENEFIT}}.

<!-- GUIDANCE: Show it working: a code sample of at most 10 lines, with the imports left out.
     It must compile against the current release. -->
```java
{{SHORT_CODE_SAMPLE}}
```

## Why {{PROJECT_NAME}}?

<!-- GUIDANCE: 3 to 5 bullets. Lead with what the user gets, not how it is built. -->
- **{{FEATURE}}**: {{FEATURE_BENEFIT}}
- **{{FEATURE}}**: {{FEATURE_BENEFIT}}
- **{{FEATURE}}**: {{FEATURE_BENEFIT}}

<!-- OPTIONAL: stating the limits honestly saves a reader's time. -->
**Not a good fit if** {{WHEN_NOT_TO_USE}}.

## Installation

**You need:** Java 25 and Maven 3.9 or later, on macOS or Linux.

Before 1.0.0, no SolisCode release is deployed to a remote repository. You build it from its tag and install it into your local Maven repository, after the SolisCode parent it builds on. The [Installation guide](docs/user-guide/getting-started/installation.md) gives the steps. Then add it to your POM:

```xml
<dependency>
  <groupId>com.soliscode</groupId>
  <artifactId>{{ARTIFACT_ID}}</artifactId>
  <version>{{VERSION}}</version>
</dependency>
```

## Quick start

<!-- GUIDANCE: The smallest complete example that gives a visible result. It must run as written.
     Show what it prints. -->

```java
{{QUICKSTART_CODE}}
```

It prints:

```text
{{QUICKSTART_OUTPUT}}
```

Next: work through the [First steps tutorial](docs/user-guide/getting-started/first-steps.md).

## Documentation

| Guide | For |
|---|---|
| [User guide](docs/user-guide/README.md) | Installing, using and configuring {{PROJECT_NAME}} |
| [API reference]({{PAGES_URL}}/latest/) | The Javadoc of every public class and method, for the newest release |
| [Developer guide](docs/developer-guide/README.md) | Building from source, how the code is laid out, contributing |
| [Releases](RELEASES.md) | What changed in each release |

## Contributing

Start with [CONTRIBUTING.md](CONTRIBUTING.md). Every outside contribution needs a signed [contributor licence agreement](CLA.md).

## Getting help

- **Questions, bug reports and feature requests:** [open an issue](https://gitlab.com/{{GITLAB_PROJECT}}/-/issues). There is no forum or chat.
- **Security problems:** don't describe them in a public issue. Open a [confidential issue](docs/developer-guide/maintainers/security.md) instead.

## Licence

{{PROJECT_NAME}} is licensed under the [Apache License 2.0](LICENSE.txt) (`Apache-2.0`). See [NOTICE](NOTICE) for the copyright notice.

<!-- OPTIONAL -->
## Acknowledgments

{{ACKNOWLEDGMENTS}}

## See also

- [Documentation home](docs/README.md)
- [Upgrading](docs/user-guide/upgrading.md)
