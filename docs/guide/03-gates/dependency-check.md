# Dependency check

This page helps you check your library's dependencies for known vulnerabilities.

## What it checks

OWASP dependency-check 13.0.0 compares each of your dependencies with the National Vulnerability Database (NVD), and reports each known vulnerability with its CVE number and score.

Unlike the other [gates](../09-glossary.md#gate), it is **advisory**: it writes a report, and a finding never fails the build, whatever its score. A run can still fail for other reasons, for example when the NVD cannot be reached. It runs only when you ask for it, since it needs a key and downloads the database. A [full verify](../09-glossary.md#verify) does not run it.

## Get a key

The NVD gives an API key, free, to anyone who asks for one at [nvd.nist.gov/developers/request-an-api-key](https://nvd.nist.gov/developers/request-an-api-key). The check reads it from the `NVD_API_KEY` environment variable.

Keep the key in your password manager or keychain, never in a file in your library's repository. Rather than typing it on the command line, where it stays in your shell history, export it in your shell from there. For example, on macOS, from the keychain:

```bash
export NVD_API_KEY="$(security find-generic-password -s <item name> -w)"
```

## Run it

From your library's root, with `NVD_API_KEY` exported:

```bash
mvn -B -P dependency-check -DskipTests verify
```

`-P dependency-check` turns the check on; `-DskipTests` saves the time of the tests, which this run does not need. The first run downloads the whole database, and takes a while; later runs fetch only what changed.

The report is `target/dependency-check-report.html`. Open it in a browser: it lists each dependency with a known vulnerability, the CVEs, and their scores.

In a library with several modules, run it from the root. The check runs dependency-check's `aggregate` goal, which covers the modules below it; look for `dependency-check-report.html` under `target/` at the root and in each module.

## What to do with a finding

A finding never fails the build, so it is yours to judge:

- Read the CVE: does the vulnerable code path apply to how your library uses the dependency?
- If a fixed version exists of a dependency your library names itself, move to it.
- If the dependency is one the parent manages, ask for the new version in the parent ([Ground rules](../07-ground-rules.md)): the parent sets that version for every library.

## See also

- [The gates](README.md)
- [Everyday work](../04-everyday-work.md): dependencies.
- [build-and-test.md, "Dependency check"](../../design/reference/build-and-test.md#dependency-check)
- [dependency-management.md, "Security"](../../design/reference/dependency-management.md#security)
