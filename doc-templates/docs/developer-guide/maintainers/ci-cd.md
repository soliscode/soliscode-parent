# CI and the Javadoc site

{{PROJECT_NAME}} has **one** pipeline, and it builds nothing. The gates and the tests run on the developer's machine, with `scripts/verify.sh`, whose green record a release needs. No merge request or push starts a pipeline.

## The pipeline

| Pipeline | Started by | Definition | What it does |
|---|---|---|---|
| Pages | `scripts/publish-javadoc.sh`, through GitLab's API | `.gitlab-ci.yml` | Puts the newest stored versions of the Javadoc into the Pages site, and refuses a site too large for it |

```mermaid
flowchart LR
    S[publish-javadoc.sh] --> B[Build the Javadoc from the tag, no tests]
    B --> U[Store javadoc.zip in the package registry]
    U --> P[Start the pipeline with the versions]
    P --> J[pages job: unpack each version]
    J --> W[Site: one folder for each version, and latest]
```

- The script builds the release's site on your Mac, from its tag, with `mvn -B -Drevision=0.1.N -DskipTests -Dmaven.test.skip.exec=true package site`. It runs no test: not the unit tests, not a suite a module's POM turns on itself, and not the tests the site's Surefire report would run again. The release ran them all, and a flaky test must not fail a publish.
- The pipeline runs on the project's default branch, the one GitLab names in the project's settings, and reads `.gitlab-ci.yml` from there. `scripts/publish-javadoc.sh --check` prints it.
- `workflow:rules` runs a pipeline only when it is started through the API. A push, a merge request or a schedule starts none.
- The pipeline's one input, `versions`, lists the newest stored versions, separated by spaces: three, unless the root `pom.xml` sets `soliscode.javadoc.site.versions` in its own `<properties>` to another number. Older versions stay in the package registry; raising the number brings them back at the next publish.
- The `pages` job, on a pinned `alpine` image, runs `scripts/pages-site.sh`, which comes from the SolisCode templates with `.gitlab-ci.yml`: commit the two together. It downloads each version's `javadoc.zip` with the job's token, and unzips it into `public/<version>/`. It writes `public/index.html`, which lists the versions, and points `latest/` at the newest without copying it.
- Then the job measures the site. GitLab.com refuses a Pages site over 1 GB or 200,000 files; the job refuses one whose upload could be over 10^9 bytes, or one over 200,000 entries, first, so GitLab deploys nothing and the previous site stays. It warns above 80% of either. `scripts/publish-javadoc.sh` prints the job's lines, the site's size among them, and when the job refuses, what to change: a smaller `soliscode.javadoc.site.versions`, or more left out of the Javadoc, which shrinks the site from the next release on, since a stored version is never rebuilt.
- The job is in the resource group `pages`, so two deployments never run at once. The script refuses to start one while another pipeline is running.
- A deployment replaces the whole site, so each one holds every version it lists.

## The site

| Address | What |
|---|---|
| `{{PAGES_URL}}/` | The list of versions |
| `{{PAGES_URL}}/<version>/` | One release's Javadoc, for each of the newest releases the site keeps |
| `{{PAGES_URL}}/latest/` | The newest release's Javadoc: `latest/` itself sends you on to `<version>/`, and every page under it, such as `latest/allclasses-index.html`, is the newest release's page at its `latest/` address. Links into the Javadoc from the docs go through it, so they don't go stale. Bookmark `latest/`, not the address it sends you to |

What the site leaves out, such as generated packages and test-support or benchmark modules, is set in the root `pom.xml` with the parent's `soliscode.javadoc.site.excludePackageNames` and `soliscode.javadoc.site.skippedModules` (from soliscode-parent's release after 0.1.16). The Javadoc gate still checks every package.

Each release's Javadoc is stored once, as the generic package `javadoc`, version `<version>`, file `javadoc.zip`. To replace a stored version, delete that package version in GitLab first, then run the script again.

## Set up once

A maintainer does these once, in the project's settings in GitLab, or with `glab api`:

- **CI/CD on.** Every SolisCode project has it on.
- **A project runner on each publisher's Mac.** The job is tagged `soliscode-pages`, so GitLab's own runners, whose free compute minutes run out, never take it. With Docker running, once per machine: `brew install gitlab-runner`, then `scripts/publish-javadoc.sh --register-runner`, which creates the runner in GitLab (the Maintainer role) and registers it in `~/.gitlab-runner/config.toml` without printing its token. The script starts it for each publish's one job, and it exits; nothing runs in the background. A runner paused in the project's Settings > CI/CD > Runners takes no job, so `--check` calls it not ready and a publish refuses until it is resumed.
- **Pages access.** For a private project, members only. The script refuses a Pages site or a package registry that reaches wider than the repository: a library's Javadoc is never readable more widely than its source. A members-only site is readable by Guests too, who cannot read a private project's code, so a private library that publishes gives no one the Guest role. <!-- GUIDANCE: say which this project has: members only, or public for a public project. -->
- **Unique domain off**, so that the site's address is `https://soliscode.gitlab.io/<project>/`, which is `{{PAGES_URL}}`: `glab api --method PATCH projects/<id>/pages -f pages_unique_domain_enabled=false`. With it on, the address is one GitLab makes up, which the script prints. This is a settings change the project's owner approves.
- **No change** to who may set pipeline variables. The pipeline takes its versions as an input, which that setting does not cover.

## Secrets

The pipeline needs none: its job reads the package registry with its own job token. `publish-javadoc.sh` uses your own `glab` login. No secret is stored in the project. The runner's token is in `~/.gitlab-runner/config.toml` on your Mac, readable by you alone; never print it or commit it.

## Changing the pipeline

`.gitlab-ci.yml` comes from the SolisCode templates, unchanged. Check a change with `glab ci lint` before you commit it: a broken file fails every pipeline the script starts. The `alpine` image's tag is pinned in the file, and changed in the parent with the parent's versions.

## Dependency updates

No bot opens update requests. Versions of plugins and managed libraries come from the SolisCode parent, and change when `<parent>` moves to a new release ([Moving to a new release](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/05-new-release.md)). The vulnerability check runs on request: `mvn -B -P dependency-check -DskipTests verify`, with an NVD API key in `NVD_API_KEY` ([the parent's dependency check](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/dependency-check.md)).

## See also

- [Release process](release-process.md)
- [Running tests](../getting-started/running-tests.md)
