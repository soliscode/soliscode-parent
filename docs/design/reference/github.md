# GitHub

The SolisCode projects moved from GitLab to GitHub: `soliscode/soliscode-parent`, `soliscode/soliscode-test`, `soliscode/soliscode-common` and `soliscode/soliscode-quant`, all public, under the organization `soliscode` (GitHub Free). The issues kept their numbers (`gitlab-placeholder` issues fill the gaps), and `origin` is `git@github.com:soliscode/<project>.git`. This document is what changes with it, by the user's decision on #45 (2026-12-18): everything that refers to GitLab uses GitHub instead. Built (#45), but the one-time Pages setup and the first publish, run by hand after the first release with the user's go-ahead.

## 1. The task workflow

The shared rules (`claude-plugin/rules.md`, "Tasks") and the skill that holds the procedure move from GitLab issues and `glab` to GitHub issues and `gh`:

| GitLab | GitHub |
|---|---|
| skill `soliscode:gitlab-task` | `soliscode:github-task`, the same procedure; every skill, agent, rule and document that names it names the new one |
| `glab issue view N --comments`, `glab issue note`, `glab issue update` | `gh issue view N --comments`, `gh issue comment N`, `gh issue edit N` (`--add-label`, `--remove-label`, `--title`, `--body-file`) |
| `glab issue create`, or `glab api -X POST projects/<id>/issues` for a long body | `gh issue create --title … --label … --body-file <file>`, which prints the URL; the number is its last part |
| group labels `workflow::planned`, `workflow::in-progress`, `workflow::blocked` (the `soliscode` group's), and the project's own and group labels (`area::build`, `area::ai-dev`, `fix`, `quality`) | the same labels, made in each repository once (`gh label create`), since GitHub has no group labels; this repository has the `area::` labels and `fix` already, and #45 makes the three `workflow::` ones and `quality` |
| blocked: the label, a `**Blocked by:** #M` line, and a *relates to* link | the label, the line, and GitHub's issue dependency: `gh api -X POST repos/<repo>/issues/N/dependencies/blocked_by -F issue_id=<M's id>` (the issue's database `id`, from `gh api repos/<other repo>/issues/M --jq .id`, which works across repositories) |
| child task: a GitLab Task work item under the issue (GraphQL `workItemCreate`) | a sub-issue: `gh issue create` (type Task is not needed), then `gh api -X POST repos/<repo>/issues/<parent>/sub_issues -F sub_issue_id=<child's id>`; listed with `gh api repos/<repo>/issues/<parent>/sub_issues` (number, state, title). Sub-issues share the repository's numbers, so child #N is `T-N` as before |
| `issue_body.py tick N`, `outcome N <file>` (GitLab's REST API through `glab api`) | the same commands, through `gh api repos/<repo>/issues/N` (`GET` the body, `PATCH` it with `-F body=@<file>`); the same byte-for-byte rule, only `- [ ]` becomes `- [x]` |
| `Closes #N` in the squash commit, pushed to `main`, closes it | the same: GitHub closes an issue named by `Closes #N` in a commit pushed to the default branch |
| merge request, in the CLA check (`check_cla.py`) and the template | pull request: `gh pr view`, and `.github/pull_request_template.md` in place of `.gitlab/merge_request_templates/` |

`gh` is used, not an MCP server, as `glab` was. The project file's front matter changes from `gitlab-project` and `gitlab-project-id` to `github-repo` (`owner/name`), which the session hook adds to the context; "Other projects" names each child's repository, with no ID (GitHub's APIs take `owner/name`). A child's project file changes the same way when it moves to the release with this plugin; that is a change a child acts on, in `RELEASES.md`.

**The plugin's own source.** The session hook (`session-start.py`) checks that a child's marketplace for the plugin is the git source of this repository: its `URL` becomes `https://github.com/soliscode/soliscode-parent.git`. A child on a release before 1.1.0 keeps its old marketplace (the GitLab URL, whose tags stay there); one that moves to 1.1.0 or later adds the marketplace from GitHub, as the guide's page on Claude Code says. The hook, the approval hook, `.claude/settings.json` and the skill `soliscode:commit-and-merge` with its scripts (`check_cla.py` names merge requests and `glab mr view`) are guardrails (`CLAUDE.md`, "Auto mode and the guardrails"): their edits are made with the user present, out of auto mode.

## 2. The published Javadoc on GitHub Pages

Replaces `documentation.md`, section 3's GitLab Pages design (#34, #35, #36, #38, #41). What stays: the Javadoc is built locally from the release's tag, with the same command line (`site_build`, #35), and each version is stored once; a deployment holds the newest K stored versions (`soliscode.javadoc.site.versions`, #41); a size check refuses a site over the host's cap; the script reads the deployed site back over HTTP, with timeouts (#38). What changes, by the user's decision on #45: the site is deployed by a GitHub Actions workflow, `actions/deploy-pages`, on GitHub's hosted runners, in place of the GitLab pipeline on a project runner on the publisher's Mac.

### 2.1 Facts it rests on

From GitHub's documentation, read for #45:

- A Pages site whose source is "GitHub Actions" is deployed only by a workflow job, with `actions/upload-pages-artifact` and `actions/deploy-pages`, with the permissions `pages: write` and `id-token: write`. A deployment replaces the site.
- On GitHub Free, Pages is available to public repositories only, and the site is public. Every SolisCode repository is public.
- GitHub-hosted runners are free for public repositories. So no runner of our own is needed, and the runner's whole setup (`--register-runner`, Docker, `gitlab-runner`, its checks) goes.
- A workflow with only `on: workflow_dispatch` runs only when started (`gh workflow run <file> --ref <branch> -f versions=…`), from the file on that branch. Its inputs are strings, checked by the job.
- A published site is at most 1 GB. Pages has no `_redirects`: a path is served if its file exists, else the site's `404.html`.
- Pages is served through a CDN that caches for up to ten minutes (`Cache-Control: max-age=600`), so a read straight after a deployment may get the previous one's file.
- A release asset is up to 2 GiB, readable by anyone on a public repository, and is downloaded in a job with `gh release download` and the job's `GITHUB_TOKEN`.

### 2.2 Where a version is stored

On the GitHub release of its tag, as the asset `javadoc-<version>.zip`. `publish-javadoc.sh` makes the release if the tag has none (`gh release create v<version> --verify-tag --title "<project> <version>" --notes "See RELEASES.md."`), and uploads the asset unless it is there already (a tag does not change, so the stored copy stands; to replace it, a maintainer deletes the asset first). The stored versions are the releases with an asset named exactly `javadoc-<version>.zip` for their own tag, listed with `gh api repos/<repo>/releases --paginate`, sorted by `sort_versions` as now.

### 2.3 `scripts/publish-javadoc.sh`

Section 2 is #45's design. Since #47 the workflow's input is `keep` (K) in place of `versions`: its run reads the stored versions itself, and the script no longer refuses while another run is going, whatever sections 2.1, 2.3, 2.4 and 2.7 say ([documentation.md](documentation.md), sections 3.2 and 3.3, which describe what is built).

`scripts/publish-javadoc.sh [--check | --store-only] <version>`; `--register-runner` is removed. Its steps keep their numbers where they keep their meaning:

1. The same refusals (the version `0.1.N` or `N.N.N`, its tag, no `-D` in the environment, no other Maven build).
2. Finds the repository from `origin` (SSH or HTTPS on `github.com`), and reads it with `gh api repos/<repo>`: `visibility`, `default_branch`, `has_pages`; and `gh api repos/<repo>/pages`: `build_type` and `html_url`. `exposure_refusal <visibility> <pages build type>` refuses a repository that is not public (GitHub Free serves Pages only for public ones, and a private site would need plans this project does not have; a library's Javadoc is never readable more widely than its code), Pages not set up, or set up from a branch (`build_type` `legacy`) rather than from Actions, and any value it does not know. `branch_refusal` as before, on `default_branch`. There is no audience: the site is public, so every check of step 8 runs. `--check` stops here, printing the repository, the values, the branch and the verdict.
3. Checks the release for the asset before building.
4. Builds the site in a worktree of the tag, unchanged (`site_build`; the child project `publish-javadoc-build`).
5. Zips `apidocs/` and uploads it (section 2.2). `--store-only` stops here.
6. Lists the stored versions and keeps the newest K, as now.
7. Refuses while a run of the workflow is queued or in progress (`gh run list --workflow pages.yml --json status`). Starts it on the default branch with the input `versions` (`gh workflow run pages.yml --ref <branch> -f versions="<list>"`), finds the run it started by a token of its own: the workflow takes a second input, `token`, a random string the script makes for this publish, and names its run with it (`run-name: pages ${{ inputs.token }}`); the script lists the file's runs until one has that name (a few tries, since `gh workflow run` does not print the run), so that no clock is compared and another maintainer's run is never taken for it, and waits for it with a deadline (`gh run watch <id> --exit-status`, under the script's own limit of ten minutes; on the limit it cancels the run, `gh run cancel`). Then it prints the `pages-site.sh:` lines of the job's log (`gh run view <id> --log`), and where the job refused the site, what to do, as now.
8. Reads the site back, with the same timeouts and helpers (#38), each URL with a query string unique to the read (`?r=<run id>-<n>`), so that the CDN's cache (section 2.1) never answers for the origin: `deployment.txt` until it holds this run's id (`GITHUB_RUN_ID`, written by the job), then `<newest>/index.html`, `latest/VERSION`, `latest/index.html`, every older version's `index.html`, `versions.txt` against the stored list read again, this deployment's probe file (`deployment-<run id>.txt`) answering 200 and the previous deployment's answering 404, as now (the 200 shows the probes are still written, so that the 404 means the site was replaced). For `latest/`, as #41's "What step 8 proves" did with the rewrite: `latest/VERSION` holds the newest, `latest/` and `latest/index.html` answer 200 and send the reader to `../<newest>/`, and a deep link, `latest/allclasses-index.html`, answers 200 with a refresh to `../<newest>/allclasses-index.html` (section 2.5). Then it prints the site's URL (`html_url`).

It writes to GitHub only through `gh`: the release and its asset, and the workflow's run. It pushes nothing.

### 2.4 `.github/workflows/pages.yml`

At the root of this repository and of each child that publishes (installed by `soliscode:docs`):

- `on: workflow_dispatch` with two inputs, `versions` and `token` (section 2.3, step 7), strings, and `run-name: pages ${{ inputs.token }}`. No push, pull request or schedule starts it.
- `permissions: contents: read, pages: write, id-token: write`, and `concurrency: { group: pages, cancel-in-progress: false }`, so that two deployments never run at once, as GitLab's `resource_group` did.
- One job, `pages`, `runs-on: ubuntu-24.04`, `environment: github-pages`. Its steps: check out the default branch; check `versions` against `^[0-9]+(\.[0-9]+)*( [0-9]+(\.[0-9]+)*)*$` and refuse an empty list. The inputs reach every `run:` step through `env:` (`VERSIONS: ${{ inputs.versions }}`), never as `${{ inputs.versions }}` inside the script, so that an input cannot inject shell before the check runs (GitHub's own guidance for untrusted input); download each version's asset into a scratch directory (`gh release download v<version> --pattern javadoc-<version>.zip`, `GH_TOKEN` the job's token); run `sh scripts/pages-site.sh <zip directory> <versions>`; `actions/upload-pages-artifact` with `path: public`; `actions/deploy-pages`.
- Each action is pinned by its commit SHA, with the version in a comment. The SHAs, and the runner image, are the versions outside Maven, recorded in [dependency-management.md](dependency-management.md) in place of the `alpine` image.

### 2.5 `scripts/pages-site.sh`

POSIX `sh`, as now, run on the runner's `sh` (dash). It no longer downloads (the workflow does): it takes the directory of zips and the list, unzips each into `public/<version>/`, and writes `public/index.html` (the list of versions), `public/versions.txt`, `public/deployment.txt` (`GITHUB_RUN_ID`) and the empty probe `public/deployment-<GITHUB_RUN_ID>.txt`, as now.

`latest/`: Pages has no rewrites, so #41's 200 rewrite cannot move. By the user's decision on #45 (2026-12-19), `latest/` is **stub pages**: for each `.html` file of the newest version, `public/latest/<path>` is a small page that answers 200 and sends the reader to `../<newest>/<path>` (relative to its depth) with a meta refresh, a `rel="canonical"` link and a plain link for a reader that follows none, and a line of script, `location.replace(<target> + location.hash)`, ahead of the refresh, which keeps a link's fragment (a method's anchor), which a meta refresh drops; `latest/index.html` is the stub of the newest's `index.html`, and `latest/VERSION` holds the newest version, as now. Every deep link under `latest/` answers 200 without JavaScript. The files that are not pages (the scripts, the stylesheets, the search index, the images) get no stub: a page under `latest/` only redirects, and the newest's own pages load them from `<newest>/`. A stub is a few hundred bytes, so `latest/` adds about the newest version's page count times that, far less than a copy; GitHub sets no cap on the number of files. (The other options were a copy of the newest, about a third more bytes with K=3, and a script in `404.html`, under which deep links answer 404 and need scripts.)

The size check: the site's bytes against 10^9 (GitHub's 1 GB), with the warning near it, as now. GitHub sets no cap on the number of files, so that check goes.

### 2.6 What a project sets up once

Pages, with its source GitHub Actions: `gh api -X POST repos/<repo>/pages -f build_type=workflow` (or the repository's settings, Pages, Source: GitHub Actions); a settings change the user approves for each project. Nothing else: no runner, no token. The site is `https://soliscode.github.io/<project>/`, which is `{{PAGES_URL}}`. The GitLab Pages site at `https://soliscode.gitlab.io/soliscode-parent/` is left as it is; the README and the guide link the new one.

### 2.7 Tests

- `scripts/tests/test-publish-javadoc.sh`: the same structure, with stubs of `gh` in place of `glab`, `gitlab-runner` and `docker`: `exposure_refusal` on a table (public with `workflow` passes; private, internal, no Pages, `legacy` and unknown values refuse), `branch_refusal`, the workflow's start (`gh workflow run` must be given the default branch from the API, `release/1.2+docs`, and the list), the run's lookup, the refusal while a run is in progress, and the site's reads against the local HTTP server with their timeouts, unchanged from #38; and a publish fails where this deployment's probe answers 404, and where the previous one's answers 200. The child project `publish-javadoc-build` is unchanged.
- `scripts/tests/test-pages-site.sh`: runs `pages-site.sh` under the local `sh` on zips it makes (with pages nested two levels deep, and a non-page file), and checks `public/`: each version, `index.html`, `versions.txt`, `deployment.txt`, the probe, `latest/VERSION`, and a stub for each page of the newest, at its depth, whose refresh, link and script resolve to the newest's same page (the script keeping `location.hash`), and none for the non-page file; and the size check's refusal over a cap the test lowers. It no longer runs Docker.
- `actionlint` is not used (it would be a new tool); the workflow is checked by the publish of section 2.8.

### 2.8 This project's first publish

After the merge, with the user's go-ahead (Pages set up, section 2.6): `scripts/publish-javadoc.sh 1.1.0` once 1.1.0 is released; before it, `publish-javadoc.sh 0.1.19`, which stores and deploys 0.1.19 alone, so that the deployment of 1.1.0 is the second and shows that it keeps the first version and replaces the probe. Its result goes on #45.

## 3. The rest

Every other mention of GitLab becomes GitHub's: `CLAUDE.md`, `AGENTS.md`, `README.md`, `CONTRIBUTING.md` (pull requests), `CLA.md` where it names merge requests, `.claude/soliscode-project.md`, the review standard, the design and reference documents, the user guide, and the documentation templates (`doc-templates/`, with `{{PAGES_URL}}` on `github.io`). `.gitlab-ci.yml` and `.gitlab/` are removed. History stays: a record of what an earlier task did on GitLab (an issue's result, a decision with its date) is left as it is where it is history, and says GitLab.
