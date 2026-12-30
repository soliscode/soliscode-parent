# CI and the Javadoc site

{{PROJECT_NAME}} has **one** workflow, and it builds nothing. The gates and the tests run on the developer's machine, with `scripts/verify.sh`, whose green record a release needs. No pull request or push starts a workflow.

## The workflow

| Workflow | Started by | Definition | What it does |
|---|---|---|---|
| Pages | `scripts/publish-javadoc.sh`, through `gh` | `.github/workflows/pages.yml` | Puts the newest stored versions of the Javadoc into the Pages site, and refuses a site too large for it |

```mermaid
flowchart LR
    S[publish-javadoc.sh] --> B[Build the Javadoc from the tag, no tests]
    B --> U[Store javadoc-version.zip on the tag's GitHub release]
    U --> P[Start the workflow]
    P --> J[pages job: read which versions are stored, unpack the newest]
    J --> W[Site: one folder for each version, and latest]
```

- The script builds the release's site on your Mac, from its tag, with `mvn -B -Drevision=0.1.N -DskipTests -Dmaven.test.skip.exec=true package site`. It runs no test: not the unit tests, not a suite a module's POM turns on itself, and not the tests the site's Surefire report would run again. The release ran them all, and a flaky test must not fail a publish.
- The workflow runs on the repository's default branch, the one GitHub names in its settings, and reads `.github/workflows/pages.yml` from there. `scripts/publish-javadoc.sh --check` prints it.
- The workflow has only `on: workflow_dispatch`: it runs only when started (`gh workflow run`). A push, a pull request or a schedule starts none.
- Its input `keep` is how many of the newest stored versions the site holds: three, unless the root `pom.xml` sets `soliscode.javadoc.site.versions` in its own `<properties>` to another number. Older versions stay on their releases; raising the number brings them back at the next publish.
- The `pages` job runs on GitHub's hosted runner, free for a public repository. It reads which versions are stored on the releases when it runs, by the rule in `scripts/publish-javadoc.sh`, downloads each one's `javadoc-<version>.zip`, and runs `scripts/pages-site.sh`. The workflow and the two scripts come from the SolisCode templates: commit the three together. `pages-site.sh` unzips each version into `public/<version>/`, writes `public/index.html`, which lists the versions, and fills `latest/` with small pages that send the reader on to the newest version's same page, without copying it.
- Then the job measures the site. GitHub refuses a Pages site over 1 GB; the job refuses one over 10^9 bytes first, so nothing is deployed and the previous site stays. It warns above 80%. `scripts/publish-javadoc.sh` prints the job's lines, the site's size among them, and when the job refuses, what to change: a smaller `soliscode.javadoc.site.versions`, or more left out of the Javadoc, which shrinks the site from the next release on, since a stored version is never rebuilt.
- The workflow's concurrency group, `pages`, keeps two deployments from running at once. Two people may publish different versions at the same time: each run reads the stored versions when its turn comes, so the last one leaves the newest list on the site, in whatever order they run. When three publish at once, GitHub may cancel a waiting run. Its script says so and fails; the run that took its place deploys its version too.
- A deployment replaces the whole site, so each one holds every version it lists.

## The site

| Address | What |
|---|---|
| `{{PAGES_URL}}/` | The list of versions |
| `{{PAGES_URL}}/<version>/` | One release's Javadoc, for each of the newest releases the site keeps |
| `{{PAGES_URL}}/latest/` | The newest release's Javadoc: `latest/` itself, and every page under it, such as `latest/allclasses-index.html`, sends you on to the newest release's same page. Links into the Javadoc from the docs go through it, so they don't go stale. Bookmark `latest/`, not the address it sends you to |

What the site leaves out, such as generated packages and test-support or benchmark modules, is set in the root `pom.xml` with the parent's `soliscode.javadoc.site.excludePackageNames` and `soliscode.javadoc.site.skippedModules` (from soliscode-parent's release after 0.1.16). The Javadoc gate still checks every package.

Each release's Javadoc is stored once, as the asset `javadoc-<version>.zip` of the GitHub release of its tag. To replace a stored version, delete that asset first, then run the script again.

## Set up once

A maintainer does this once, a settings change the project's owner approves:

- **Pages, with GitHub Actions as its source**: in the repository's Settings > Pages, Source: GitHub Actions, or `gh api -X POST repos/{{GITHUB_REPO}}/pages -f build_type=workflow`. The site's address is then `{{PAGES_URL}}`. The script refuses a repository that is not public, and Pages built from a branch rather than by the workflow.

Nothing else: no runner, no token.

## Secrets

None. The job reads the releases with its own `GITHUB_TOKEN`, and `publish-javadoc.sh` uses your own `gh` login. No secret is stored in the repository.

## Changing the workflow

`.github/workflows/pages.yml` comes from the SolisCode templates, unchanged. Each action in it is pinned by its commit, and the runner image by its name; both change in the parent with the parent's versions. A broken file fails every run the script starts, so a change is tried with a publish.

## Dependency updates

No bot opens update requests. Versions of plugins and managed libraries come from the SolisCode parent, and change when `<parent>` moves to a new release ([Moving to a new release](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/05-new-release.md)). The verify looks up every dependency in OSV, a public database of known vulnerabilities, and fails on a High or Critical finding ([the parent's page on it](https://github.com/soliscode/soliscode-parent/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/vulnerabilities.md)). <!-- GUIDANCE: keep this once the verify script runs scripts/checks.sh vulnerabilities; until then, say that no check runs. -->

## See also

- [Release process](release-process.md)
- [Running tests](../getting-started/running-tests.md)
