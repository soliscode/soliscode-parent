# Troubleshooting and FAQ

<!-- GUIDANCE: Organise by symptom (what the user sees), not by cause. Word each heading the way a user
     would search for it. Move an entry to reference/errors.md if it belongs to one error message. -->

## Before you start

1. Check which version you use: the `<version>` of `com.soliscode:{{ARTIFACT_ID}}` in your POM, or `mvn -B dependency:tree -Dincludes=com.soliscode`.
2. Check that the version is installed: `ls ~/.m2/repository/com/soliscode/{{ARTIFACT_ID}}/`.
3. Search the [existing issues](https://github.com/{{GITHUB_REPO}}/issues?q=is%3Aissue).

## Installation

### Maven cannot find `com.soliscode:{{ARTIFACT_ID}}:{{VERSION}}`

**Cause:** before 1.0.0, no release of {{PROJECT_NAME}} is in a remote repository, so Maven finds it only in your local repository, where you install it yourself.
**Fix:** install it as [Installation](getting-started/installation.md) says, and use the version you installed.

### Maven cannot find `com.soliscode:soliscode-parent`

**Cause:** the build of {{PROJECT_NAME}} needs the SolisCode parent it names, which Maven downloads from Maven Central. It cannot when it is offline (`-o`), when your Maven settings send every download to a mirror that does not have Central's artifacts, or for a parent before 1.1.0, which was never deployed.
**Fix:** build once with the network, through a mirror that has Central, and with the parent at {{PARENT_VERSION}}, as step 1 of [Installation](getting-started/installation.md#1-the-soliscode-parent) says, then build {{PROJECT_NAME}} again.

### The build fails while you install it

**Cause:** the install runs every test and gate. On a JDK older than 25, or Maven older than 3.9, the build stops at once.
**Fix:** check `java -version` and `mvn -version`. For any other failure, the [parent's troubleshooting page](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/06-troubleshooting.md) explains each gate's message.

## Runtime

### {{SYMPTOM}}

**Cause:** {{CAUSE}}
**Fix:** {{FIX}}

<!-- OPTIONAL -->
## Performance

### {{SYMPTOM}}

**Cause:** {{CAUSE}}
**Fix:** {{FIX}}

## Frequently asked questions

### {{QUESTION}}

{{ANSWER}}

## Still stuck?

[Open an issue](https://github.com/{{GITHUB_REPO}}/issues/new). Include the version you use, your Java version and operating system, the code that fails, and the whole error output. For a security problem, don't open an issue: report it privately ([Security response](../developer-guide/maintainers/security.md)).

## See also

- [Error reference](reference/errors.md)
- [Installation](getting-started/installation.md)
