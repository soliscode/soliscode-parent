# Known vulnerabilities

This page helps you fix a build that failed because a library you use has a known vulnerability, and keep the check running in your library.

## What it checks

**From the next release:** the parent's repository has this check, in place of the old `dependency-check` profile. Your library has it once you [copy the script checks](copying-the-checks.md).

`scripts/checks.sh vulnerabilities` looks up every library your build resolved in [OSV](https://osv.dev), a public database of known vulnerabilities. That includes the libraries your libraries bring, and those only your tests use. The names and versions of the libraries are sent to OSV; your code is not.

A score is from 0 to 10. This is what the check does with each:

| The finding | The check |
|-------------|-----------|
| High or Critical: a score of 7.0 or more | Fails |
| No score, and not rated low or moderate | Fails: nothing says that it is harmless |
| Lower than 7.0 | Prints it, and passes |

It runs after the whole build in your verify script, before a merge and before a release, and it needs the network. It does not run on a quick build.

## Run it

Maven writes the list of libraries, `target/bom.json`, in the same run as the build. From your library's root:

```bash
mvn -B -P soliscode-merge -Dcyclonedx.skipNotDeployed=false -Dcyclonedx.skipAttach=true \
    -DincludeTestScope=true -DoutputReactorProjects=false \
    clean verify org.cyclonedx:cyclonedx-maven-plugin:makeAggregateBom
scripts/checks.sh vulnerabilities target/bom.json
```

From the parent's own build:

```text
checks.sh: vulnerabilities: none at High or above (0 below), in 71 libraries
```

Keep all four `-D` settings. Without `-DincludeTestScope=true`, for example, the libraries of your tests are not checked.

## What a failure looks like

From a list that names two old libraries:

```text
checks.sh: vulnerabilities: 4 at High or Critical, or unrated
…
checks.sh: vulnerabilities: below High: com.google.guava:guava 31.1-jre: GHSA-7g45-4rm6-3mm3 (score 5.5) https://osv.dev/GHSA-7g45-4rm6-3mm3
checks.sh: vulnerabilities: FAILS: com.google.guava:guava 31.1-jre: GHSA-xxph-c9ww-hj94 (score 8.2) https://osv.dev/GHSA-xxph-c9ww-hj94
…
checks.sh: vulnerabilities: FAILS: org.apache.logging.log4j:log4j-core 2.14.1: GHSA-jfh8-c2jp-5v3q (score 10) https://osv.dev/GHSA-jfh8-c2jp-5v3q
…
```

## How to fix it

A build that passed yesterday can fail today: someone published a vulnerability in between. Open the link at the end of the line. It says which versions are affected and which one fixes it.

- **Your POM gives the library's version:** move to the fixed version.
- **[The parent manages it](../04-everyday-work.md#what-the-parent-manages):** ask for the new version in the parent ([Ground rules](../07-ground-rules.md)). Every library then gets it. Until that release is out, ask whoever owns your library to accept the finding for a short time (below), with an `effectiveUntil` date.
- **Another library brings it:** `mvn -B dependency:tree` shows which one. Move that one to a version that brings the fixed library. If there is none yet, do the same.

## Accepting a finding

Sometimes you cannot move to a fixed version yet, or none exists, and your code cannot reach the problem. **Ask whoever owns your library**, then add an entry to `osv-scanner.toml` in its root:

```toml
[[IgnoredVulns]]
id = "GHSA-xxph-c9ww-hj94"
reason = "Greeter never opens a file through this class"
effectiveUntil = 2027-01-31
```

Give a reason. The date is optional: from that day the finding fails the build again, so someone looks at it once more. The check prints every entry it accepts, and refuses any other setting in the file, such as one that ignores a whole library.

## If the check itself fails

| It says | Do this |
|---------|---------|
| `osv-scanner is not on the PATH` | `brew install osv-scanner` |
| `this needs 2.8.1 or later` | `brew upgrade osv-scanner` |
| `is the network there?` or `it could not finish` | Check your connection, and run it again |
| `there is no target/bom.json` | Run the Maven command above first |
| `osv-scanner.toml is missing` | [Copy it](copying-the-checks.md#2-copy-the-files) from the parent |
| `python3 is older than 3.11` | `brew install python` |

## See also

- [The gates](README.md)
- [Licences](licences.md) and [the enforcer](enforcer.md), the other checks of your dependencies.
- [script-checks.md](../../design/reference/script-checks.md#2-known-vulnerabilities): what is sent, and what the check does not see.
