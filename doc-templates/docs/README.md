# {{PROJECT_NAME}} documentation

<!-- GUIDANCE: The documentation's home page. Send readers to the right page for what they want to do.
     Keep it a map, not content. -->

## I want to…

| Goal | Go to |
|---|---|
| Try {{PROJECT_NAME}} for the first time | [Getting started](user-guide/getting-started/installation.md) |
| Do a specific task | [How-to guides](user-guide/how-to/README.md) |
| Look up a setting or an error | [Reference](user-guide/reference/configuration.md) |
| Understand how it works and why | [Concepts](user-guide/concepts/README.md) |
| Look up a class or a method | [API reference]({{PAGES_URL}}/latest/) (Javadoc) |
| Move to a newer release | [Upgrading](user-guide/upgrading.md) |
| Build from source or contribute | [Developer guide](developer-guide/README.md) |
| Read why the library is built the way it is | [Design documents](design/) |

## Guides

- **[User guide](user-guide/README.md):** using and configuring {{PROJECT_NAME}}
- **[Developer guide](developer-guide/README.md):** building, the code layout, contributing and maintaining

## Which version these pages describe

These pages describe `main`, the next release.

<!-- OPTIONAL: this sentence only, for a library that publishes its Javadoc (USAGE.md); otherwise say it is built with `mvn -B site`, into `target/site/en/apidocs/`. -->
The Javadoc of each of the newest releases is at `{{PAGES_URL}}/<version>/`, and the newest at [{{PAGES_URL}}/latest/]({{PAGES_URL}}/latest/).

The pages as they were at a release are in the repository at its tag, `v<version>`. What changed in each release is in [RELEASES.md](../RELEASES.md).

## See also

- [README](../README.md)
- [Contributing](../CONTRIBUTING.md)
