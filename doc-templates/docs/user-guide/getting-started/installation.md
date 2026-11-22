# Installation

<!-- GUIDANCE: The README shows only the dependency to add, and links here for the steps.
     From 1.0.0, when releases are deployed, replace "Install" with the remote repository to add. -->

## Requirements

| Requirement | Version | Notes |
|---|---|---|
| Java | 25 | A JDK on the `PATH` |
| Maven | 3.9 or later | |
| Operating system | macOS or Linux | |
| Git | any recent version | To check out the release you install |

## Install

Before 1.0.0, no SolisCode release is deployed to a remote repository. You build each one from its tag and install it into your local Maven repository, `~/.m2/repository`. Do it in this order, since each build needs the ones before it.

### 1. The SolisCode parent

{{PROJECT_NAME}} {{VERSION}} builds on the SolisCode parent {{PARENT_VERSION}}. Install the parent as its guide says, in [Installing a release on another machine](https://gitlab.com/soliscode/soliscode-parent/-/blob/v{{PARENT_VERSION}}/docs/guide/08-maintainers.md#installing-a-release-on-another-machine).

<!-- OPTIONAL: delete this step if the library depends on no other SolisCode library. -->
### 2. The SolisCode libraries it depends on

{{PROJECT_NAME}} {{VERSION}} uses these SolisCode libraries, its tests' included: the install runs the tests, so a library they use, such as soliscode-test, must be installed too. Install each one the same way as step 3, from its own repository, at the version shown:

| Library | Version | Repository |
|---|---|---|
| `com.soliscode:{{SOLISCODE_DEPENDENCY}}` | {{SOLISCODE_DEPENDENCY_VERSION}} | `https://gitlab.com/{{SOLISCODE_DEPENDENCY_PROJECT}}` |

### 3. {{PROJECT_NAME}}

```sh
git clone https://gitlab.com/{{GITLAB_PROJECT}}.git {{ARTIFACT_ID}}
cd {{ARTIFACT_ID}}
git checkout v{{VERSION}}
mvn -B -Drevision={{VERSION}} install
```

The POM at a tag says `0.1-SNAPSHOT`. `-Drevision={{VERSION}}` gives the build the release's own version, so that it installs `{{VERSION}}`. The build runs every test and gate first, and takes a few minutes.

If the project is private, you need to be a member of it. Clone it over SSH instead, with your GitLab key: `git clone git@gitlab.com:{{GITLAB_PROJECT}}.git {{ARTIFACT_ID}}`.

### 4. Add it to your POM

```xml
<dependency>
  <groupId>com.soliscode</groupId>
  <artifactId>{{ARTIFACT_ID}}</artifactId>
  <version>{{VERSION}}</version>
</dependency>
```

<!-- GUIDANCE: For a library with several modules, list each module a user can depend on, and what it is for. -->

### From source

To build `main` rather than a release, see [Building](../../developer-guide/getting-started/building.md) in the developer guide.

## Verify the installation

```sh
ls ~/.m2/repository/com/soliscode/{{ARTIFACT_ID}}/{{VERSION}}/
```

It lists the installed jar and POM, beside Maven's own bookkeeping file:

```text
_remote.repositories
{{ARTIFACT_ID}}-{{VERSION}}.jar
{{ARTIFACT_ID}}-{{VERSION}}.pom
```

## Optional components

<!-- OPTIONAL: extra modules or optional dependencies -->

| Component | Add | Enables |
|---|---|---|
| `com.soliscode:{{EXTRA_ARTIFACT_ID}}` | a `<dependency>` like the one above | {{EXTRA_FEATURE}} |

## Uninstall

```sh
rm -rf ~/.m2/repository/com/soliscode/{{ARTIFACT_ID}}/
```

That removes every version you installed. The clone you built it from stays where you made it; delete it too if you no longer need it.

## See also

- [First steps](first-steps.md)
- [Troubleshooting](../troubleshooting.md#installation)
