# SolisCode Parent

Parent POM for SolisCode Java libraries. This project provides shared configuration, plugin management, and CI/CD templates for related SolisCode projects.

## Usage

To use this parent POM in your SolisCode project, add the following to your `pom.xml`:

```xml
<parent>
    <groupId>org.soliscode</groupId>
    <artifactId>soliscode-parent</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</parent>
```

## Features

- **Java 23** target with modern build configuration
- **Maven Central** publishing setup with GPG signing
- **JUnit 5** test framework with tree reporter
- **Checkstyle** code quality enforcement with shared rules from parent JAR
- **JaCoCo** test coverage reporting
- **OWASP Dependency Check** security vulnerability scanning
- **JavaDoc** generation with MathJax support
- **GitLab CI/CD** templates and shared workflows
- **Semantic Release** configuration for automated versioning

## Child Projects

- [soliscode-test](../soliscode-test) - Testing library for JDK interface implementations

## Development

This project uses semantic versioning and conventional commits. The parent POM provides:

- Shared plugin versions and configurations
- Common dependency versions via `dependencyManagement`
- Standardized build lifecycle
- Consistent reporting and documentation generation
- Shared configuration files (checkstyle, semantic-release) via JAR resources

## License

Licensed under the Apache License, Version 2.0. See [LICENSE.txt](LICENSE.txt) for details.