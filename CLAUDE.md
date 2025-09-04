# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

This is **soliscode-parent**, a Maven parent POM project that provides shared configuration, plugin management, and CI/CD templates for SolisCode Java libraries. It uses **Java 23** and targets **Maven Central** publishing.

## Architecture

- **Parent POM**: Defines shared configuration for child SolisCode projects
- **Resource JAR**: Creates a resources JAR (`target/soliscode-parent-*-resources.jar`) containing shared configuration files (checkstyle.xml, checkstyle-suppressions.xml)
- **Child Projects**: Other SolisCode libraries extend this parent (e.g., soliscode-test)
- **GitLab CI/CD**: Provides reusable CI/CD templates via `.gitlab-ci.yml`

## Development Commands

This is a parent POM project, so most standard Maven lifecycle commands apply to child projects. For this parent:

### Build Commands
```bash
mvn clean compile          # Clean and compile (limited for pom packaging)
mvn clean package          # Create the resources JAR
mvn clean install         # Install to local repository
mvn clean verify          # Run full build with all checks
```

### Code Quality
```bash
mvn checkstyle:check      # Run Checkstyle code quality checks
mvn dependency-check:check # Run OWASP security vulnerability scan
mvn jacoco:report         # Generate test coverage reports
```

### Documentation
```bash
mvn site                  # Generate project site and reports
mvn javadoc:javadoc      # Generate JavaDoc documentation
```

### Release Management
- Uses **semantic-release** with conventional commits for automated versioning
- Release process handled via GitLab CI/CD pipelines
- Manual trigger: GitLab CI/CD → Run pipeline → `publish_release` job

## Key Technologies

- **Java 23** with Eclipse Temurin JDK
- **Maven 3.6.0+** required
- **JUnit 5** for testing framework
- **Checkstyle** for code quality (shared rules via resources JAR)
- **JaCoCo** for test coverage reporting
- **OWASP Dependency Check** for security scanning
- **GitLab CI/CD** with shared templates and workflows
- **Maven Central** publishing with GPG signing

## Configuration Files

- **checkstyle.xml**: Main Checkstyle configuration (shared via resources JAR)
- **checkstyle-suppressions.xml**: Checkstyle suppressions (shared via resources JAR)
- **.releaserc.json**: Semantic release configuration (shared via resources JAR)
- **commitlint.config.js**: Conventional commits linting configuration (shared via resources JAR)
- **.gitlab-ci.yml**: Shared CI/CD templates for child projects

## Child Project Usage

Child projects should inherit from this parent:

```xml
<parent>
    <groupId>org.soliscode</groupId>
    <artifactId>soliscode-parent</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</parent>
```