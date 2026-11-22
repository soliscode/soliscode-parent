# Documentation templates and the published Javadoc

How a SolisCode library documents itself: the templates a child follows for its README, its contributing page, its user guide and its developer guide; the plugin skill that applies them; and where each library's Javadoc is published, so that its README and user guide can link to it. Built (#34): the templates, the script, the pipeline file and the skill. The first end-to-end publish (section 3.5, items 2 and 3) and the assumptions in section 3.1 are checked straight after #34's merge, as decision 6 says, with the result on #34.

Neither part is a gate. No build, guard or child project checks a child's documentation, and a child whose documentation does not follow the templates builds as before (the user's decision on #34).

## 1. Decisions

The user's, on #34 (2026-11-21):
1. **Where the templates live.** A directory of this repository, `doc-templates/`, versioned with the release tag, and a shared plugin skill, `soliscode:docs`, that tells Claude in a child how to copy, fill and follow them. No Maven artifact reads them.
2. **How much is filled in.** What every SolisCode library shares is written in: Java 25 and Maven on the parent, its gates and commands, GitLab issues and merge requests, the task workflow, Apache-2.0 and the CLA, `RELEASES.md`. A placeholder is left only for a library's own facts.
3. **Where the Javadoc is published.** GitLab Pages, one site per project, published from the developer's machine: a script builds the Javadoc locally, uploads it to the project's generic package registry, and starts a pipeline whose one job unpacks it into the site. CI builds nothing and runs no gate.
4. **This project's own documents** keep their layout: `docs/guide/` (the `guide` skill), `docs/design/` and `README.md`. The templates are for the libraries.
5. **The first use**, and the end-to-end test, is this project's own Javadoc (the architecture rules, the performance gate's API and plugin, which children's code and benchmarks use), with a pages-only `.gitlab-ci.yml` at the root. soliscode-parent's Pages is readable by everyone (`enabled`, on this public project), and its unique domain off (2026-11-22).
6. **When the first publish runs** (2026-11-22). The pipeline reads `.gitlab-ci.yml` from GitLab's `main`, which only the merge pushes, and only `main` and tags are pushed. So before the merge, `--check`, the build and upload of `0.1.12` alone (`--store-only 0.1.12`) and `glab ci lint` run for real. The pipeline runs straight after `soliscode:commit-and-merge` pushes `main`, publishing `0.1.13`, and the result goes on #34. So that this one run also shows what a single version cannot, `0.1.12` is stored and deployed first (section 3.5). If it fails, #34 is reopened, and the fix lands as a further squash commit for #34, from a new branch `T-0034-pages-fix` (a branch is never reused).

## 2. The templates

### 2.1 Layout

`doc-templates/` mirrors what a child gets, from its root:

| Path in `doc-templates/` | Becomes in a child | For |
|--------------------------|--------------------|-----|
| `USAGE.md` | (not copied) | How to use the templates: the markers, the placeholders, what to fill and delete |
| `README.md` | `README.md` | Someone deciding whether to use the library |
| `CONTRIBUTING.md` | `CONTRIBUTING.md` | A short entry point into the developer guide |
| `docs/README.md` | `docs/README.md` | The documentation's home: where to go for what |
| `docs/user-guide/` | `docs/user-guide/` | People who use the library: getting started (installation, first steps, next steps), how-to guides, reference (configuration, API, errors), concepts, troubleshooting, upgrading, glossary |
| `docs/developer-guide/` | `docs/developer-guide/` | People who change it: getting started (the environment, building, tests), architecture (an overview and the code layout), contributing (workflow, coding, testing, commit and documentation standards), maintainers (releases, the Pages pipeline, triage, security), troubleshooting |

The user guide keeps the [Diátaxis](https://diataxis.fr/) split of the source templates: tutorials, how-to guides, reference and explanation on separate pages. The source is the set the user supplied on #34; the changes made to it are listed in section 2.3.

### 2.2 The markers

As in the source:
- `{{PLACEHOLDER}}`: a value the child fills in, everywhere it appears. `USAGE.md` lists the global ones (`{{PROJECT_NAME}}`, `{{ARTIFACT_ID}}`, `{{GITLAB_PROJECT}}`, `{{PAGES_URL}}`, `{{VERSION}}` and the rest).
- `<!-- GUIDANCE: ... -->`: advice for the author, deleted once followed.
- `<!-- OPTIONAL -->`: a section that may not apply, deleted if it does not.
- `_template.md`: a skeleton for repeated pages (a how-to, a concept), copied and renamed; the skeleton stays.

A filled page has no placeholder, no guidance comment and no `OPTIONAL` marker left: a kept optional section loses its marker. `soliscode:docs` checks this after it fills the pages, with `grep -rn -e '{{' -e 'GUIDANCE:' -e '<!-- OPTIONAL' README.md CONTRIBUTING.md docs --include='*.md' --exclude='_template.md' --exclude-dir=design`. The `_template.md` skeletons keep their markers, and `docs/design/` is not the templates'. Nothing in the build runs this check.

### 2.3 What is filled in for SolisCode

What the source left open and every library shares:
- **Requirements and installation.** Java 25 and Maven 3.9 or later, on macOS or Linux (the OS row of the source's table). The library is a Maven `<dependency>` with group `com.soliscode`. Before 1.0.0 nothing is deployed, so a user installs from tags, in this order:
  1. The parent at `{{PARENT_VERSION}}`, as the parent's guide says ("Installing a release on another machine", chapter 8), which links to that section.
  2. Each SolisCode library this one depends on, the same way.
  3. This library: `git checkout v{{VERSION}}`, then `mvn -B -Drevision={{VERSION}} install`. A tag's POM says `0.1-SNAPSHOT`, and a release sets its version with `-Drevision`.

  "Verify" is `ls ~/.m2/repository/com/soliscode/{{ARTIFACT_ID}}/{{VERSION}}/`, which lists the installed jar and POM. "Uninstall" removes `~/.m2/repository/com/soliscode/{{ARTIFACT_ID}}/`. "Optional components" stays `OPTIONAL`. From 1.0.0 the page names the remote repository instead.
- **GitLab, not GitHub.** Issues and merge requests are at `https://gitlab.com/{{GITLAB_PROJECT}}/-/issues` and `/-/merge_requests`. Questions go to an issue, since there is no forum. Security reports go in a confidential issue. `CONTRIBUTING.md` names neither issue templates nor the `good first issue` and `help wanted` labels, which no SolisCode project has. It points at the labels in the library's project file (`.claude/soliscode-project.md`).
- **Releases.** `RELEASES.md`, not `CHANGELOG.md`. The version scheme is a child's own `0.1.N` before 1.0.0, made by its `scripts/release/release.sh` on the user's `/release`. Then `scripts/publish-javadoc.sh` publishes the release's Javadoc (section 3).
- **The release process.** `maintainers/release-process.md` is rewritten as the child's own:
  - `/release`, `release.sh`, `RELEASES.md`, then `publish-javadoc.sh`;
  - the tag annotated, not signed (no SolisCode release is signed before 1.0.0), and pushed with `main`: a user installs from the tag, so it must be on GitLab (the libraries' `release.sh` push nothing today, so the page lists the push as a step, which a library whose script pushes drops);
  - no release branches, cherry-picks, SBOM or rollback: a bad release is fixed by the next one.
- **The gates.** The developer guide's coding and testing standards list the parent's gates and link to the parent's guide pages for each, at the tag of the library's parent version (`https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/...`). They don't restate them, so a gate is described in one place. The links name `{{PARENT_VERSION}}`, so moving `<parent>` means updating them, which the skill's update step does (section 2.4). They keep the rules a gate cannot check, and the library's own coverage floor (`jacoco.minimum.coverage`).
- **Building and tests.** `scripts/verify.sh`, `mvn -B verify`, one test with `-Dtest=`, the coverage report under `target/site/jacoco/`, benchmarks with `exec:exec@soliscode-benchmark`, and the performance gate where a module has `.performance`.
- **The workflow.** A task is a GitLab issue with a `workflow::` label. It is worked on a branch `T-NNNN-<slug>`, with its design under `docs/design/`, reviewed by the stand-in then Codex, and verified. It lands on `main` as one squash commit, `T-NNNN: <summary> (squash of T-NNNN-<slug>)`, as `soliscode:commit-and-merge` writes it, with `Closes #N` and the `Co-Authored-By:` trailer. `contributing/commit-conventions.md` stays, rewritten to this convention in place of the source's Conventional Commits. An outside contribution comes as a merge request, with the template under `.gitlab/merge_request_templates/` and a signed CLA (`CLA.md`).
- **The licence.** Apache-2.0, `LICENSE.txt` and `NOTICE`, and the copyright header the Checkstyle gate checks.
- **The API reference.** It is Javadoc, written to the Javadoc gate (`doclint` all, classic or Markdown `///` comments, the tags `apiNote`, `implSpec`, `implNote` and `complexity`). It is built locally with `mvn -B site`, into `target/site/en/apidocs/` (a child needs no `package` first: that is this repository's own case, section 3.2). It is published at `{{PAGES_URL}}/latest/`, and each release at `{{PAGES_URL}}/<version>/`. The API page's package table links through `latest/`, which holds a full copy of the newest version, so its links do not go stale (section 3.3). A package named `internal` is not public API (the architecture gate's rule). Before 1.0.0 any release may change the API; deprecations use `@Deprecated(since = "...", forRemoval = ...)`.
- **CI.** The maintainers' CI page describes the one pipeline, the Pages job (section 3), and says that the gates run on the developer's machine, not in CI.

What changed from the source, besides filling in:
- **No ADRs.** The source's `architecture/decisions/` is dropped. A SolisCode library records a decision in its design documents, named for the task (`the user's decision on #N`), and on the task's issue. The developer guide's architecture overview is a short map that links into `docs/design/`, and repeats none of it.
- **No code of conduct and no `SECURITY.md` links.** No SolisCode project has either file. The security page says how to report through a confidential issue.
- **The command-line page** stays `<!-- OPTIONAL -->`. No library has a command-line interface today.
- **Badges.** Only the licence and the API reference, as static shields.io images (`https://img.shields.io/badge/<label>-<message>-<colour>`). There is no build badge, since no pipeline builds.

### 2.4 How a child takes them up, and keeps in step

`soliscode:docs` (a shared skill in the plugin) is used when a child's task asks for one of three things: its documentation written from the templates, its Javadoc published (section 3), or both updated to a newer release's. What it takes from the parent is the **template set**: `doc-templates/`, and, for publishing, `scripts/publish-javadoc.sh` and `.gitlab-ci.yml`. It:
1. Fetches the parent's repository: `git clone --filter=blob:none https://gitlab.com/soliscode/soliscode-parent.git <scratch>`. This is a full history without the file contents, so that every tag is there for the diff in step 4. The project is public, so no credentials are needed. It refuses a parent version earlier than the first release with `doc-templates/`, and says to move `<parent>` first. On `0.1-SNAPSHOT` it uses `main`'s commit. It does not read the set from the plugin's own directory, because a plugin installed from a marketplace may be cached without the rest of the repository.
2. Copies, at the tag of the child's parent version, what the child does not have yet. It fills it from the child's POM, `CLAUDE.md`, `RELEASES.md`, project file and design documents, asks the user for what none of them says, and deletes what does not apply. Then it runs the marker check (section 2.2). The two publishing files are copied only when the child asks to publish, and unchanged: neither has a placeholder. If the child has a `.gitlab-ci.yml` of its own, the skill does not overwrite it. It shows the user the difference, and the user decides how the `pages` job joins it. No SolisCode library has one today.
3. Writes what it used to `docs/.doc-templates-version`: one line, the parent's tag (`v0.1.N`), or on `0.1-SNAPSHOT` the bare commit hash of `main` it used. Either is a revision `git diff` takes as it is, and a later update diffs from it.
4. When the child moves `<parent>`, diffs the template set between the recorded tag or commit and the new tag (`git diff <old> v0.1.B -- doc-templates scripts/publish-javadoc.sh .gitlab-ci.yml`). It applies what changed to the child's pages. It copies the two publishing files again only where the child publishes, that is, where it has `scripts/publish-javadoc.sh`. The script is replaced; nothing in it is the child's. `.gitlab-ci.yml` is replaced only where it is identical to the recorded revision's copy (`git show <old>:.gitlab-ci.yml`); otherwise the skill shows the difference and the user decides, as in step 2. A child that took the templates alone never gets a CI file from an update. It updates the links that name `{{PARENT_VERSION}}`, then the file. The parent's guide, chapter 5 (moving to a new release), says to ask for this.

The skill also says how to keep the docs current as a library changes: a change a user sees updates the user guide page for it, and a change to how the library is built updates the developer guide. No gate enforces this; a review looks for it.

A child already has `docs/design/` and a `README.md`. The skill keeps `docs/design/` as it is: the developer guide links to it. The skill merges the README's content into the template, and never discards the old README unread.

## 3. The published Javadoc

### 3.1 Why this shape

These facts come from GitLab's documentation, read for #34:
- A Pages site is deployed only by a CI job (`pages: true`, the site in `public/`). There is no API that uploads one.
- On gitlab.com a project's Pages site is public, even for a private project, unless Pages access control limits it. When #34 started, all four SolisCode projects had it set to members only (`pages_access_level` `private`); soliscode-parent's is now everyone (`enabled`, section 3.4), and the three libraries' are unchanged.
- Keeping several versions side by side with `pages.path_prefix` (parallel deployments) is Premium. So each deployment must hold every version, and a deployment replaces the site.
- A generic package is uploaded with `PUT /projects/:id/packages/generic/<name>/<version>/<file>` (up to 5 GB on gitlab.com). A CI job downloads it with its `CI_JOB_TOKEN`.
- A pipeline created with `POST /projects/:id/pipeline` has `CI_PIPELINE_SOURCE` `api`. A `workflow:rules` that runs nothing else means that a push starts no pipeline.
- Every SolisCode project has `ci_pipeline_variables_minimum_override_role` `no_one_allowed` (read with `glab api` for #34). So a pipeline created through the API cannot be given a variable. It can be given CI/CD inputs (`spec:inputs`, the API's `inputs`), which that setting does not cover. GitLab offers inputs as the safer replacement for pipeline variables: each is typed and can be checked against a pattern. The design passes the versions as an input and leaves the setting alone. If a real run shows inputs refused too, the fallback is the setting at `developer`, which needs the user's approval.
- `builds_access_level` `private` means CI/CD is on, with pipelines and job logs visible to members only. soliscode-parent has `private` and instance runners on (`shared_runners_enabled`), and so do the children (theirs is `enabled`, which on a private project is the same). So no project needs CI turned on.

So the Javadoc is built where the gates run, on the developer's machine. Each version is stored once, in the package registry. The CI job only puts the stored versions together into one site. The rule that CI builds nothing and runs no gate stays.

What GitLab's documentation does not say. The design assumes each of these, and the first publish (section 1, decision 6; section 3.5) checks them, with its result on #34:
- whether a deployment replaces every file of the previous site (the design assumes so, and puts every version in each);
- whether the `alpine` image's busybox `wget` and `unzip` serve the job;
- whether a push pipeline with no job is created at all (with `workflow:rules` it should not be);
- that `artifacts: access: developer` leaves the Pages deployment working (it limits only the artifact's download).

### 3.2 `scripts/publish-javadoc.sh`

`scripts/publish-javadoc.sh [--check | --store-only] <version>`, in this repository. `--check` stops after step 2 and changes nothing; `--store-only` stops after step 5, storing the version without starting a pipeline, for a project whose `main` has no `.gitlab-ci.yml` yet. Each child that publishes has a copy, which `soliscode:docs` installs and updates from the tag of its parent version (section 2.4). It is Bash with `set -euo pipefail`, the copyright header and a usage line, and it needs `glab`, logged in, `zip`, `curl` and `python3`. It:
1. Refuses unless all of these hold:
   - `<version>` is `0.1.N` or `N.N.N`, and the tag `v<version>` exists;
   - no `-D` is set in `MAVEN_OPTS`, `JAVA_TOOL_OPTIONS`, `_JAVA_OPTIONS` or `JDK_JAVA_OPTIONS`, and `MAVEN_ARGS` is unset, as `verify.sh` refuses;
   - no other Maven build is running (`pgrep -f org.codehaus.plexus.classworlds.launcher.Launcher`), since builds share `~/.m2`.
2. Finds the GitLab project from `git remote get-url origin` (SSH or HTTPS form). It reads the project's ID, `visibility`, `pages_access_level`, `package_registry_access_level` and `repository_access_level` with `glab api projects/<path>`. The decision is one function, `exposure_refusal <visibility> <pages> <registry> <repository>`, which prints a reason or nothing. It refuses a visibility or access level GitLab did not give, or one it does not know, so that it never passes blind; a disabled repository, package registry (where the Javadoc is stored) or Pages. Then it gives each of the source (the repository), the Pages site and the registry its reach: everyone (a level `public`, or `enabled` on a public project), logged-in users (`enabled` on an internal one) or members (`private`, or `enabled` on a private one). It refuses a site or a registry that reaches wider than the source, so a library's Javadoc is never readable more widely than its code. The source counts apart from the project's visibility, since GitLab lets a public project keep its repository members only (Codex's code review of #34). `--check` stops here, after printing the project, the four values, the audience (below) and the verdict, and changes nothing. A second function, `pages_audience <visibility> <pages>`, says who can read the site: `everyone` for Pages `public`, or `enabled` on a public project; `restricted` otherwise (`enabled` on an internal or private project means logged-in users or members, and `private` members). Step 8 branches on it. The test is `scripts/tests/test-publish-javadoc.sh`: `exposure_refusal` on a table of inputs, each refusal and each pass (a members-only repository on a public project among them), and `pages_audience` on each visibility and level, public with `enabled` giving `everyone` and internal with `enabled` `restricted` among them. `scripts/verify.sh` runs it after the plugin's tests and before Maven, so the full verify does, and its record covers it.
3. Checks the registry for the version (step 5) before building, so that a stored version costs no build.
4. Builds the release's site in a worktree of the tag, `git worktree add --detach <tmp> v<version>`, with `mvn -B -Drevision=<version> package site`. `package` is there for this repository: its site unpacks soliscode-build-tools at `pre-site`, and in a reactor that builds the jar, the unpack reads the reactor's artifact, which `site` alone has not packaged (MDEP-98; the trial build of `v0.1.13` failed at soliscode-architecture so). In a child it only builds the jars before the site. This is the same Javadoc the site gives: the build-tools stylesheet, MathJax, the parent's tags and the copyright line. It is the aggregate at the root, `target/site/en/apidocs/`, for a single-module library as for a multi-module one. The site needs soliscode-build-tools at the parent's version in `~/.m2`, which a release has installed. A trap removes the worktree whatever happens, with `git worktree remove --force` (its `target/` is ignored, and would stop a plain remove), then `git worktree prune`. The working copy is not touched, so the script can run after `release.sh` has moved `main` on.
5. Zips `apidocs/` and uploads it as `javadoc/<version>/javadoc.zip`, unless that version is in the registry already. A tag does not change, so the stored copy stands. To replace it, a maintainer deletes the package version in GitLab first.
6. Lists the stored versions (`GET /projects/:id/packages?package_type=generic&package_name=javadoc`, every page), keeps the packages named exactly `javadoc` (the API's name filter matches a part), and sorts them by version.
7. Refuses while another pipeline of the project has not finished: `created`, `waiting_for_resource` (queued on the job's resource group), `preparing`, `pending`, `running` or `scheduled` (`GET /projects/:id/pipelines?status=...`). It says to wait for it. Then it starts a pipeline on `main` with the input `versions`, the sorted list separated by spaces (`POST /projects/:id/pipeline`, a JSON body with `ref` and `inputs`). It waits for the pipeline, up to ten minutes, and fails if the pipeline does.
8. Checks the published site over HTTP with `curl`, without credentials:
   - First, where the audience is `everyone`, `<url>/deployment.txt`, retried for up to two minutes until it holds this pipeline's own id, since Pages may serve the previous deployment for a short while. Every later check then reads this deployment.
   - Then `<url>/<newest>/index.html`, and `<url>/latest/VERSION`, a file the job writes, which must hold the newest version, and `<url>/latest/allclasses-index.html`, a deep link under `latest/`.
   - Then `<url>/<version>/index.html` for every older version: once the newest is served, these show that the redeploy kept them.
   - Each answers 200 where the audience is `everyone`. Where it is `restricted`, each answers with GitLab's redirect to sign in, not 200, which shows that a stranger cannot read it, and `latest/VERSION` is not read. A `restricted` site redirects whichever deployment it serves, so there the pipeline's success is the only sign the new one is live.

   - Then the site as a whole, where the audience is `everyone`: `<url>/versions.txt`, the list the job deployed, must equal the registry's list read again now. If a version was stored while this pipeline ran (another publisher), the script fails and says to run it again, so that no list taken before the lock is left deployed. And the probe file of the previous deployment (`<url>/deployment-<previous pipeline id>.txt`, below) must answer 404, which shows that a deployment replaces the site rather than adding to it. On the first deployment ever there is no `deployment.txt` before it, and the probe check is skipped. On a `restricted` site neither check runs, so there a stale list from a second publisher goes unseen: publish from one place at a time, or run the script again afterwards.

   Then it prints the Pages URL (`GET /projects/:id/pages`). A check that fails fails the script, since a green pipeline alone does not show the site works.

Outside the temporary worktree, which the trap removes with its entry under `.git/worktrees/`, it writes nothing in the repository and nothing in `~/.m2` but what Maven resolves. It writes to GitLab only through the API: the package and the pipeline. It pushes nothing.

**In a release.** The release skill runs it after step 6 (`git push origin main`), as a new step 7, since the pipeline runs on `main` as GitLab has it. A failed publish does not undo the release: the tag and the artifacts stand. It is reported, and the script is run again, which skips the stored version, never a re-release.

**One publisher at a time** (the user's decision on #34, 2026-11-22, after Codex's third design review). The version list is read before the job takes its resource group, so two maintainers publishing at the same moment could deploy an older list after a newer one, taking the newer version off for a while. SolisCode releases are made by one maintainer at a time, so this is a stated limit, not a case the design prevents: publish from one place at a time. Where the audience is `everyone`, step 8 sees the mismatch and says to run the script again, which redeploys every stored version; where it is `restricted`, run it again after any publish that may have overlapped.

**Guests read a members-only site** (the user's decision on #34, 2026-11-22, after Codex's third code review). GitLab lets every member, a Guest too, read a members-only Pages site (and perhaps download from a members-only registry), while a Guest of a private project cannot read its repository. The script cannot see the difference (both are "members"), so this is a stated limit: on a private library that publishes, give no one the Guest role. The job's artifact is the other way to the Javadoc, where pipelines are public; `artifacts: access: developer` closes it (section 3.3).

### 3.3 `.gitlab-ci.yml`

At the root of this repository, and of each child that publishes (installed by `soliscode:docs`, section 2.4):
- `spec:inputs` declares one input, `versions`, a string with the default `""` (so that the file is valid for any pipeline), checked against `^([0-9]+(\.[0-9]+)*( |$))*$`.
- `workflow:rules` runs a pipeline only when `CI_PIPELINE_SOURCE` is `api`. No push, merge request or schedule starts one.
- One job, `pages`, with `pages: true`, its artifact `public/` downloadable by developers only (`artifacts: access: developer`), and `resource_group: pages`, on a pinned `alpine` image (section 3.6). The resource group means two deployments never run at once. With step 7's refusal, a deployment with an older list cannot finish after one with a newer list and take the newer version off the site. The job refuses an empty list. It splits the list, and for each version downloads `javadoc.zip` with `CI_JOB_TOKEN` (busybox `wget` with a `JOB-TOKEN` header) and unzips it into `public/<version>/`. It writes `public/index.html`, a page that lists the versions and links each. It copies the last version, the newest, to `public/latest/`, so that a deep link through `latest/` works too, and writes that version's number to `public/latest/VERSION`. It writes `public/versions.txt`, the list it deployed, one per line, `public/deployment.txt`, which holds `CI_PIPELINE_ID`, and an empty `public/deployment-<CI_PIPELINE_ID>.txt`, the probe step 8 uses. The script reads the previous deployment's pipeline id from `<url>/deployment.txt`, which holds the id, before it starts its own. That costs one version's size again, 1.5 MB for this project.

The site is then `{{PAGES_URL}}/<version>/` for each release and `{{PAGES_URL}}/latest/` for the newest. `glab ci lint` checks the file before it is committed, since a broken file would fail every pipeline the script starts.

### 3.4 What a project sets up once

These are done by hand in GitLab's settings, or with `glab api`, by a maintainer. They are written up in the developer guide's maintainer pages and in this project's guide, chapter 8:
- CI/CD on, with instance runners (`builds_access_level` `private` or `enabled`, `shared_runners_enabled`), as every SolisCode project has today. Instance runners on gitlab.com may need the account's identity verified and compute minutes; the first run shows it.
- Pages access: members only (`private`) for a private project. A public project chooses. This project's is everyone, by the user's decision on #34 (2026-11-22); on a public project GitLab's value for it is `enabled` (it refuses `public`, the value for everyone on a private project, checked for #34): the project and its package registry are public already, and its README's links must work for everyone. Its unique domain is turned off, by the same decision.
- Unique domain off (`PATCH /projects/:id/pages` with `pages_unique_domain_enabled=false`), so that the URL is the predictable `https://soliscode.gitlab.io/<project>/`, which is `{{PAGES_URL}}`. With it on, the URL is GitLab's generated one, which the script prints. This is a settings change the user approves at each project's setup.
- No change to `ci_pipeline_variables_minimum_override_role` (section 3.1).

### 3.5 This project's own

This project publishes the root's aggregate Javadoc at each release, the release skill's step 7 (section 3.2). The first publish is the end-to-end test, run as decision 6 says, in two deployments, so that it shows what one cannot:
1. before the merge, `--check` and `--store-only 0.1.12` (the real build and upload), and `glab ci lint`; `0.1.13` is not stored yet;
2. after the merge, `publish-javadoc.sh 0.1.12`, which deploys `0.1.12` alone; then `<url>/deployment-<its pipeline id>.txt` must answer 200, so that its absence later means the site was replaced, not that the probe was never there;
3. then `publish-javadoc.sh 0.1.13`, which builds, stores and deploys `0.1.12 0.1.13`, after which step 8 checks both versions and `latest/` (now `0.1.13`), that `versions.txt` matches the registry, and that the first deployment's probe file, the one seen in item 2, answers 404.

That shows a second deployment keeps the first version's pages, as the design assumes (section 3.1), and that an anonymous reader can open the site. Its result is on #34. The trial build of `v0.1.13` (1.5 MB) has these packages: `com.soliscode.architecture`, `com.soliscode.performance`, `com.soliscode.performance.runner`, `com.soliscode.performance.plugin`, `com.soliscode.performance.plugin.fixture` (the plugin's own contract for fixtures) and `com.soliscode.performance.fixtures` (the fixtures module, never installed). The fixtures module stays in. Leaving it out would need `skippedModules` on the aggregate report, a parameter the guard refuses in a child, or a report of the root's own; and its pages document test support, which harms no reader. The site has the build-tools stylesheet and MathJax, as the site's report does.

### 3.6 The image

The job's image is the one version outside Maven: `alpine` at a pinned tag (the current `3.N` when built), recorded in [dependency-management.md](dependency-management.md) beside the Maven versions, and changed there and in `.gitlab-ci.yml` together. The rule that plugins and dependencies come from Maven Central does not apply to it: it is not part of the build. It needs no `apk add`: busybox has `wget` and `unzip`, so the job installs nothing unpinned.

## 4. What changes elsewhere

- **The constitution**, section 4.2: the bullet becomes "A deploy of the Maven artifacts to a remote repository before 1.0.0, or a CI pipeline that builds or runs a gate." It adds that the published Javadoc is neither: a zip in the project's generic package registry, which the Pages job unpacks, built nothing in CI (#34). "Only the release tags are pushed" gains that `publish-javadoc.sh` writes to GitLab through its API alone.
- **`build-and-test.md`**, "What the build does not have": the pipeline line names the Pages job. "Site and reports": where the Javadoc is published, and the root's own site, which has the aggregate Javadoc too (the trial showed it; the text says it has only the project reports). The command `mvn -B install && mvn -B site` (also in `CLAUDE.md` and `docs/guide/08-maintainers.md`) is checked by a real build in #34. If it fails at soliscode-architecture as the trial did, it becomes `mvn -B package site` in all three.
- **What `verify.sh` runs**: its new step, the exposure test, in `CLAUDE.md`'s `scripts/verify.sh` line and `build-and-test.md`'s "Commands" and "The record of a green build".
- **`licensing.md`**: its "this repository has no CI" names the Pages job.
- **`claude-plugin.md`**: the new skill `soliscode:docs`, in the layout and in what is shared. The lists of the plugin's skills in `CLAUDE.md` and `docs/guide/10-claude-code.md` gain it.
- **`dependency-management.md`**: the `alpine` image (section 3.6).
- **`CLAUDE.md`**: `doc-templates/`, `scripts/publish-javadoc.sh`, `scripts/tests/` and `.gitlab-ci.yml` in "Where things are", `documentation.md` in the reference documents' row, and a Built line for #34. The project file's "Design" reading list gains `documentation.md` for a change to the templates or the publishing.
- **The release skill**: step 7, the publish (section 3.2), and the report becomes step 8.
- **The user guide**: chapter 4 (everyday work: the site and the published Javadoc), chapter 5 (what a child may take up at the next release, and the skill's update when it moves `<parent>`), chapter 8 (publishing this project's Javadoc and setting up Pages), and the README's link to the Javadoc. Each is marked **From the next release:**.
- **`RELEASES.md`**, `## Unreleased`: the templates, the skill and the publish script, all optional for a child. A child must act on none of them, so the release changes nothing in a child's build.
