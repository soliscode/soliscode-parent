# API reference

<!-- GUIDANCE: This page is a STABLE ENTRY POINT to the Javadoc. Don't write API documentation here.
     The Javadoc is generated from the documentation comments in the source. To improve it, edit the
     comments (see the developer guide's documentation standards). -->

The complete API reference is the Javadoc, generated from the source code. The newest release's is at:

### [{{PROJECT_NAME}} API reference]({{PAGES_URL}}/latest/)

Each release's Javadoc stays published at `{{PAGES_URL}}/<version>/`, such as `{{PAGES_URL}}/{{VERSION}}/` for {{VERSION}}. `{{PAGES_URL}}/` lists every version.

<!-- GUIDANCE: If the project is private, its Pages site is for members only: say so here, since a reader
     who is not signed in to GitLab as a member is sent to the sign-in page. -->

## Packages

<!-- GUIDANCE: A short map, kept by hand. Group by what users do, not by file layout. Link each package
     through latest/, which always holds the newest release, so the links don't go stale. Leave out the
     packages named internal. {{PACKAGE_PATH}} is the package name with / for ., such as
     com/soliscode/example for com.soliscode.example. -->

| Package | Purpose |
|---|---|
| [`{{PACKAGE}}`]({{PAGES_URL}}/latest/{{PACKAGE_PATH}}/package-summary.html) | {{PURPOSE}} |
| [`{{PACKAGE}}`]({{PAGES_URL}}/latest/{{PACKAGE_PATH}}/package-summary.html) | {{PURPOSE}} |

## Stability and versioning

- Every public class and member in the Javadoc is **public API**, except in a package named `internal`, such as `com.soliscode.example.internal`. An `internal` package is for the use of the package tree that holds it, and may change in any release. The SolisCode build fails a SolisCode library's code that uses one from outside that tree; your own code should not use one either.
- Before 1.0.0, versions are `0.1.N`, and **any release may change the public API**. [RELEASES.md](../../../RELEASES.md) lists each change, and [Upgrading](../upgrading.md) says what you must do.
- A deprecated class or member is marked `@Deprecated(since = "<version>", forRemoval = <true or false>)`. Its Javadoc names what to use instead. `forRemoval = true` means a later release removes it.

## Building the reference locally

From the root of a clone:

```sh
mvn -B site
```

The Javadoc is in `target/site/en/apidocs/`. Open `target/site/en/apidocs/index.html`. In a library with several modules, the root's copy holds every module's packages together.

## See also

- [Concepts](../concepts/README.md): how the parts fit together
- [Documentation standards](../../developer-guide/contributing/documentation.md): how to write the comments
