# Setting up the development environment

<!-- GUIDANCE: The goal: a new contributor goes from nothing to a green full build with no outside help.
     Add a row for each tool the library needs beyond these, and delete the rows it does not use. -->

## Required tools

| Tool | Version | Purpose |
|---|---|---|
| Git | any recent version | Version control |
| Java | 25, a JDK on the `PATH` | Compiler and runtime. The build refuses an older one |
| Maven | 3.9 or later | The build. The build refuses an older one |
| macOS or Linux | | The scripts are Bash |
| [Claude Code](https://claude.com/claude-code) | | Optional. The task workflow and the reviews use it, with the SolisCode plugin |
| {{OTHER_TOOL}} | {{OTHER_TOOL_VERSION}} | {{PURPOSE}} | <!-- OPTIONAL -->

## Local setup

1. Install the SolisCode parent at {{PARENT_VERSION}} into your local Maven repository, as its guide says in [Installing a release on another machine](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/08-maintainers.md#installing-a-release-on-another-machine). The parent's version is the `<parent>` in `pom.xml`.
2. Install each SolisCode library {{PROJECT_NAME}} depends on, as the [user guide's installation page](../../user-guide/getting-started/installation.md#install) says.
3. Clone this repository, and install its git hooks:

   ```sh
   git clone git@gitlab.com:{{GITLAB_PROJECT}}.git
   cd {{ARTIFACT_ID}}
   scripts/install-git-hooks.sh
   ```

   The hooks run when you commit and push. The pre-commit hook compiles the code when a commit changes Java code or a build file, which runs the gates that come before the tests. The pre-push hook refuses a push to `main` of a commit that skipped it.

## Verify your setup

```sh
scripts/verify.sh
```

It runs the full build from clean, with every gate. It should end with a line that starts `verify.sh: green.`, and it records the green build for the tree, which a release needs. If not, see [Troubleshooting](../troubleshooting.md).

## Editor setup

- Import the project as a Maven project. The editor takes the Java version and the dependencies from the POM.
- The Checkstyle rules are `soliscode/checkstyle.xml` in the jar `com.soliscode:soliscode-build-tools`, at the parent's version, in your local Maven repository. An editor's Checkstyle plugin can read them from there. The build is what counts.
- Lines are at most 120 characters, and every Java file starts with the copyright header ([Coding standards](../contributing/coding-standards.md)).

## Environment variables

Don't set a `-D` in `MAVEN_OPTS`, `JAVA_TOOL_OPTIONS`, `_JAVA_OPTIONS` or `JDK_JAVA_OPTIONS`, and leave `MAVEN_ARGS` unset. They would change the build without showing it, and `scripts/verify.sh` refuses to run with them set.

**Never commit a secret**, and never print or change `~/.m2/settings.xml`, which may hold credentials.

## See also

- [Building](building.md)
- [Troubleshooting the development environment](../troubleshooting.md)
