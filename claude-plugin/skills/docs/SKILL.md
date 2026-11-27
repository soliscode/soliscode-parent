---
name: docs
description: "Write or update a SolisCode library's README, CONTRIBUTING, user guide (docs/user-guide/) and developer guide (docs/developer-guide/) from soliscode-parent's documentation templates, set up publishing its Javadoc to GitLab Pages (scripts/publish-javadoc.sh, scripts/pages-site.sh and .gitlab-ci.yml), or bring both up to a newer parent release's templates. Use when a task in a library asks for its documentation from the templates, for its Javadoc published, or for its docs updated after it moves its <parent> version; and when a change to the library leaves a guide page stale. No gate checks any of it."
argument-hint: "[adopt | publish | update]"
---

# SolisCode documentation: $ARGUMENTS

The templates, and the files that publish the Javadoc, are soliscode-parent's: `doc-templates/`, `scripts/publish-javadoc.sh`, `scripts/pages-site.sh` and `.gitlab-ci.yml`, the **template set**, versioned with each parent release (soliscode-parent's `docs/design/reference/documentation.md`). This skill applies them in a library (a child of the parent). Nothing in the build checks documentation: these are conventions, and a review looks for them. Work in the child's task branch, as any change; stage and commit only as the shared rules say.

## 1. Fetch the template set

Find the child's parent version: the `<parent><version>` in its root `pom.xml`. Clone the parent's repository into the scratchpad, with every tag and no file contents until they are read:

```bash
git clone --filter=blob:none https://gitlab.com/soliscode/soliscode-parent.git <scratchpad>/soliscode-parent
```

It is public: no credentials. Use the tag `v<parent version>`; on `0.1-SNAPSHOT`, `main`'s commit (`git -C <clone> rev-parse main`). If the tag has no `doc-templates/` (a parent before the first release with them), stop and say to move `<parent>` first. Don't read the set from the plugin's own directory: a plugin installed from a marketplace may be cached without the rest of the repository.

Read `doc-templates/USAGE.md` at that revision before anything else: the markers, the placeholders and what each page is for.

## 2. Adopt: write the docs from the templates

1. Copy each template the child does not have, to the same path from the child's root (`doc-templates/README.md` to `README.md`, `doc-templates/docs/...` to `docs/...`). `USAGE.md` is not copied. `docs/design/` is the child's own and stays as it is: the developer guide links to it.
2. A page the child already has (its `README.md`, most often) is merged into the template: read it whole, keep what it says, in the template's sections. Never discard it unread.
3. Fill each `{{PLACEHOLDER}}` (a library that does not publish its Javadoc has no `{{PAGES_URL}}`: do as `USAGE.md` says for it) from the child's `pom.xml` (artifact, name, parent version, modules), `CLAUDE.md`, `RELEASES.md`, `.claude/soliscode-project.md` and `docs/design/`. Ask the user for what none of them says; don't invent a fact about the library.
4. Follow each `<!-- GUIDANCE: ... -->` and delete it. Delete each `<!-- OPTIONAL -->` section that does not apply, and the marker of each that stays. Keep the `_template.md` skeletons as they are, markers included.
5. Check that nothing is left, from the child's root:

   ```bash
   grep -rn -e '{{' -e 'GUIDANCE:' -e '<!-- OPTIONAL' README.md CONTRIBUTING.md docs --include='*.md' --exclude='_template.md' --exclude-dir=design
   ```

   It must print nothing. Check every relative link resolves.
6. Write the revision used to `docs/.doc-templates-version`: one line, the tag (`v0.1.N`), or on `0.1-SNAPSHOT` the bare commit hash.

## 3. Publish: set up the Javadoc on Pages

Only when the child's task asks for it, since it adds a CI file.
1. Copy `scripts/publish-javadoc.sh` and `.gitlab-ci.yml`, and `scripts/pages-site.sh` where that revision's `.gitlab-ci.yml` runs it (from soliscode-parent's release after 0.1.18; an earlier tag has its job inline and no such file), unchanged and the scripts executable, from the revision `docs/.doc-templates-version` records, so that one revision covers the whole template set. If the child's parent version is newer than that record, run the update (section 4) first, which moves the record; if there is no record, use the tag of the child's parent version and write it in step 5. If the child has a `.gitlab-ci.yml` of its own, don't overwrite it: show the user the difference, and let them decide how the `pages` job joins it. Since #41 the job runs `sh scripts/pages-site.sh` from its checkout, so the CI file and `pages-site.sh` are committed together, to the default branch, before the next publish: a CI file without the script fails every job. A child that keeps an older `pages` job of its own keeps its copy of `latest/` and gets no size check; the new script still works with it.
2. The one-time GitLab settings, each the user's to approve (the parent's guide, chapter 4, "Publishing your Javadoc", and `documentation.md`, section 3.4): Pages on, members only for a private project; unique domain off, for the URL `https://soliscode.gitlab.io/<project>/`. The pipeline's one job runs on a project runner on each publisher's Mac, not on GitLab's runners, whose free compute minutes run out: with Docker running, `brew install gitlab-runner`, then `scripts/publish-javadoc.sh --register-runner` (it creates the runner in GitLab and registers it without printing its token; it needs the project's Maintainer role and Python 3.11 or later; installing software and creating the runner are the user's to approve). Read the project's settings and the runner's readiness with `scripts/publish-javadoc.sh --check <version>`, which changes nothing.
3. Fill `{{PAGES_URL}}` with that URL, in the pages `USAGE.md` names, restoring the API reference links a non-publishing adoption left out.
4. Add the publish to the child's release: a step in its `.claude/skills/release/SKILL.md`, after it pushes its default branch (`main`, or the branch GitLab names as the project's default, such as `master`) (`scripts/publish-javadoc.sh 0.1.N`, in the background; a failure does not undo the release, and running the script again skips a stored version), and the same in its developer guide's release page.
5. What the site leaves out (soliscode-parent's `documentation.md`, section 3.7, since #37): build the site as the script does, look at the size of `target/site/en/apidocs/` and at its packages, and where generated code or a test-support or benchmark module is among them, propose to the user the child's `soliscode.javadoc.site.excludePackageNames` (a package and its subpackages are two entries: `com.example.*.artiogen:com.example.*.artiogen.*`) and `soliscode.javadoc.site.skippedModules` (artifactIds), set in its root `pom.xml` on their word. The Javadoc gate checks those packages still. How many versions the site keeps (section 3.8, since #41) is `soliscode.javadoc.site.versions`, 3 by default, in the root POM's own `<properties>` (not a profile): with the size of one version, propose a K whose sites stay well under GitLab.com's 1 GB, and set it on the user's word; older versions stay in the package registry.
6. Write the revision used to `docs/.doc-templates-version`, as in step 2.6, if the child has none yet: an update diffs from it.

The pipeline runs on the project's default branch as GitLab has it, and reads `.gitlab-ci.yml` from it (since #36; before, a fixed `main`), so the first publish can only run after the merge that pushes it there.

**At the first publish after #41**, on a members-only site, have the maintainer open `<url>/latest/` and a deep link under it (`<url>/latest/allclasses-index.html`) in a browser, signed in: the script reads the site anonymously and only sees the sign-in redirect there, and GitLab's documentation does not say whether Pages applies `latest/`'s rewrite behind access control. If a deep link under `latest/` fails, report it on the child's task: the fallback, a copy of the newest under `latest/` as before #41, is the user's decision (`documentation.md`, section 3.8).

## 4. Update: after the child moves `<parent>`

1. Fetch as in step 1. Diff the template set from the revision in `docs/.doc-templates-version` to the new tag (with no recorded revision, ask the user which parent release the docs came from, or compare the child's files with each release's templates to find it):

   ```bash
   git -C <clone> diff <recorded> v<new> -- doc-templates scripts/publish-javadoc.sh scripts/pages-site.sh .gitlab-ci.yml
   ```

2. Apply what changed in `doc-templates/` to the child's pages, by hand: they are filled in, so a change is carried over, not copied.
3. Update every link that names the old parent version (the links into the parent's guide, `.../-/blob/v<old>/docs/guide/...`).
4. Where the child publishes (it has `scripts/publish-javadoc.sh`): replace the scripts with the new tag's (`scripts/pages-site.sh` only where its `.gitlab-ci.yml` runs it; a child without it gets it now, committed with the CI file it pairs with), and, if the child sets neither of the two properties, offer step 3.5's exclusions and its K. Replace `.gitlab-ci.yml` only if it is identical to the recorded revision's (`git -C <clone> show <recorded>:.gitlab-ci.yml`); otherwise show the difference and let the user decide. A child that doesn't publish gets no CI file from an update.
5. Run the check in step 2.5, and write the new tag to `docs/.doc-templates-version`.

## 5. Keeping the docs current

As the library changes, in the same task as the change:
- a change a user of the library sees (an API, a behaviour, a configuration option, an error message) updates the user guide page for it, and `upgrading.md` when the user must act;
- a change to how the library is built, tested or released updates the developer guide;
- the API reference is the Javadoc: improve the doc comments, never a page about them.

A reviewer looks for a stale page as for a stale design document.
