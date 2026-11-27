# Release process

<!-- GUIDANCE: Detailed enough that a maintainer who has never released can do it. Check each step against
     the library's own scripts/release/release.sh and its release skill, and correct what differs. -->

## Versioning

Before 1.0.0, a release is `0.1.N`: one past the highest `v0.1.*` tag. `main` is always `0.1-SNAPSHOT`. The POM's version is `${revision}`, and a release sets it with `-Drevision`. Any release may change the public API; [RELEASES.md](../../../RELEASES.md) says what each one changed.

Nothing is deployed to a remote repository before 1.0.0. A release is installed into the local Maven repository of the machine that made it, and tagged, and others build it from its tag ([Installation](../../user-guide/getting-started/installation.md)).

## When to release

A release is made only when the maintainer asks for one, with `/release` in Claude Code (the library's `release` skill), or when a task's acceptance list asks for one. Never just because a task merged.

## Release flow

<!-- GUIDANCE: a library that does not publish its Javadoc drops the last node, publish-javadoc.sh, and its edge. -->
```mermaid
flowchart LR
    A[Clean main] --> B[scripts/verify.sh]
    B --> C[release.sh]
    C --> D[Release commit and tag v0.1.N]
    D --> E[Push main and the tag]
    E --> F[publish-javadoc.sh]
```

## Checklist

### Prepare

- [ ] You are on `main`, with a clean working copy (`git status --porcelain` prints nothing), and no other build running.
- [ ] `scripts/verify.sh` is green for this tree. `release.sh` refuses a tree without a green record.
- [ ] Where a module has `.performance`: `mvn -B soliscode-performance:release-check`, from the root, passes. It names each module that needs a new run ([the parent's release check](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/03-gates/performance.md#the-release-check)). <!-- OPTIONAL: delete if no module has .performance -->
- [ ] The release's changes are written as Markdown bullets, without a heading, in a file **outside** the repository. Start from the bullets under `## Unreleased` in `RELEASES.md`.
- [ ] [Upgrading](../../user-guide/upgrading.md) says what a user must do for each breaking change.

### Release

- [ ] Run:

  ```sh
  scripts/release/release.sh --changes <file> --trailer "Co-Authored-By: …"
  ```

  `--trailer` is optional, and may be given more than once. The script picks the version, builds and installs it from clean, writes its entry in `RELEASES.md` (moving the `## Unreleased` bullets into it), commits `Release 0.1.N`, and makes the annotated tag `v0.1.N`. The tag is not signed: no SolisCode release is signed before 1.0.0.
- [ ] Push `main` and the tag: `git push origin main` and `git push origin v0.1.N`. <!-- GUIDANCE: if the library's release.sh pushes the tag itself, say so, and keep only the push of main. A library whose default branch on GitLab is not main (soliscode-market's is master) names its own here and below. -->

<!-- OPTIONAL: only for a library that publishes its Javadoc (USAGE.md); delete this section otherwise. -->
### Publish the Javadoc

- [ ] Run:

  ```sh
  scripts/publish-javadoc.sh 0.1.N
  ```

  It builds the release's Javadoc in a worktree of its tag (`mvn -B -Drevision=0.1.N -DskipTests -Dmaven.test.skip.exec=true package site`), running none of the tests, which the release ran already, stores it in the project's package registry, and starts the Pages pipeline, whose one job runs on this Mac and puts the newest stored versions into the site (three, or the root POM's `soliscode.javadoc.site.versions`), refusing a site too large for GitLab Pages. Then it checks the site. It needs `glab`, logged in, `zip`, `curl` and `python3` 3.11 or later, and the runner its job runs on: `gitlab-runner` and Docker, with the runner registered once on this Mac ([CI and the Javadoc site](ci-cd.md)). The pipeline runs on the project's default branch as GitLab has it, `main`, and reads `.gitlab-ci.yml` from there, so push `main` first.
- [ ] Open `{{PAGES_URL}}/0.1.N/` and `{{PAGES_URL}}/latest/`. The script prints the site's address.

A failed publish does not undo the release: the tag and the installed artifacts stand. Run the script again; it skips a version already stored. `scripts/publish-javadoc.sh --check 0.1.N` prints what the project's settings let it publish, and changes nothing. [CI and the Javadoc site](ci-cd.md) has the detail.

### After the release

- [ ] Check that `## Unreleased` in `RELEASES.md` is empty again, and the new entry is right.
- [ ] Tell the libraries that depend on {{PROJECT_NAME}} that the release is out. <!-- OPTIONAL -->

## No release branches, and no rollback

There are no release branches and no back-ported fixes. A fault in a release is fixed on `main`, and ships in the next release. A release is never withdrawn: its tag stays. There is no signing, SBOM or provenance step before 1.0.0.

## See also

- [CI and the Javadoc site](ci-cd.md)
- [RELEASES.md](../../../RELEASES.md)
- [Moving to a new release](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/05-new-release.md), in the parent's guide, for moving `<parent>`
