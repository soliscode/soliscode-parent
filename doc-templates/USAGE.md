# Using the SolisCode documentation templates

These are the templates for a SolisCode library's documentation: its README, its contributing page, its user guide and its developer guide. This file says how to use them. It is not copied into a library.

What every SolisCode library shares is written in already: Java 25 and Maven on the SolisCode parent, the gates and the commands, GitLab issues and merge requests, the task workflow, the Apache-2.0 licence and the CLA, `RELEASES.md`, and the Javadoc published on GitLab Pages. A placeholder is left only for a library's own facts.

## Applying them

In Claude Code, the `soliscode:docs` skill applies the templates. It copies them from the parent's repository at the tag of the library's parent version, fills them from the library's POM, `CLAUDE.md`, `RELEASES.md`, project file and design documents, asks you for what none of those says, and deletes what does not apply. It records the revision it used in `docs/.doc-templates-version`. When the library moves `<parent>` to a newer release, the skill applies what changed in the templates since that revision.

You can also apply them by hand, as the rest of this page says.

## Layout

```text
README.md                      The landing page, for someone deciding whether to use the library
CONTRIBUTING.md                A short entry point into the developer guide
docs/
├── README.md                  The documentation's home: where to go for what
├── user-guide/                For people who USE the library (the Diátaxis structure)
└── developer-guide/           For people who CHANGE it, and the maintainers who release it
```

Each path here becomes the same path in the library. The library's `docs/design/` stays as it is: the developer guide links into it.

## The markers

| Marker | Meaning | What you do |
|---|---|---|
| `{{PLACEHOLDER}}` | A value to fill in | Replace it everywhere it appears |
| `<!-- GUIDANCE: ... -->` | Advice for the author | Follow it, then delete it |
| `<!-- OPTIONAL -->` | A section or line that may not apply | Delete the section if it does not apply. If you keep it, delete the marker |
| `_template.md` | A skeleton for a page you repeat (a how-to, a concept) | Copy it, rename the copy, and fill that in. Keep the skeleton, with its markers |

A filled page has no placeholder, no guidance comment and no `OPTIONAL` marker left. Check with this command, from the library's root:

```sh
grep -rn -e '{{' -e 'GUIDANCE:' -e '<!-- OPTIONAL' README.md CONTRIBUTING.md docs --include='*.md' --exclude='_template.md' --exclude-dir=design
```

It prints nothing when every page is filled. It leaves out the `_template.md` skeletons, which keep their markers, and `docs/design/`, which is not the templates'. Nothing in the build runs this check.

## Global placeholders

These appear on many pages, and have the same value on each:

| Placeholder | Meaning | Example |
|---|---|---|
| `{{PROJECT_NAME}}` | The library's name, as people write it | `SolisCode Test` |
| `{{ARTIFACT_ID}}` | The Maven artifact ID, under the group `com.soliscode`. Also the directory a clone goes into. For a library with several modules, the module a user adds first | `soliscode-test` |
| `{{GITLAB_PROJECT}}` | The GitLab project's path, the project file's `gitlab-project` | `soliscode/soliscode-test` |
| `{{PAGES_URL}}` | The Pages site's address, with no slash at the end. With the unique domain off, `https://soliscode.gitlab.io/<project>` | `https://soliscode.gitlab.io/soliscode-test` |
| `{{VERSION}}` | The newest release, without the `v` | `0.1.6` |
| `{{PARENT_VERSION}}` | The SolisCode parent's release in the library's `<parent>`, without the `v`. Every link to the parent's guide names it, so the links match the gates the library builds with | `0.1.13` |

`{{VERSION}}` changes at each release, and `{{PARENT_VERSION}}` each time `<parent>` moves. Update the pages then.

**A library that does not publish its Javadoc** has no `{{PAGES_URL}}`, no `scripts/publish-javadoc.sh` and no pipeline. After the marker check finds nothing, none of these may be left:
- `README.md`: the API reference badge and the API reference row;
- `docs/README.md`: the API reference row, and the sentence on the published versions (marked `OPTIONAL`), replaced by where `mvn -B site` writes the Javadoc (`target/site/en/apidocs/`);
- `docs/user-guide/reference/api.md`: links into a site; say the reference is built with `mvn -B site`, into `target/site/en/apidocs/`, and name the packages without links;
- `docs/developer-guide/contributing/documentation.md`: the same;
- `docs/developer-guide/maintainers/release-process.md`: the "Publish the Javadoc" section (marked `OPTIONAL`) and the diagram's last node;
- `docs/developer-guide/maintainers/ci-cd.md`, left out, with its links in `docs/developer-guide/README.md`, `release-process.md` and `getting-started/running-tests.md`;
- `docs/developer-guide/architecture/code-layout.md`: `publish-javadoc.sh` in the `scripts/` line.

Check with `grep -rn -e PAGES_URL -e publish-javadoc -e ci-cd.md README.md CONTRIBUTING.md docs --include='*.md' --exclude-dir=design`, which must print nothing. Fill `{{PAGES_URL}}` and put these back once the library publishes.

## Page placeholders

Each of these belongs to the page it is on. Its name says what goes there. A name used on several pages (such as `{{TASK}}` or `{{SYMPTOM}}`) stands for a different value at each place.

| Page | Placeholders |
|---|---|
| `README.md` | `ACKNOWLEDGMENTS`, `CORE_BENEFIT`, `FEATURE`, `FEATURE_BENEFIT`, `QUICKSTART_CODE`, `QUICKSTART_OUTPUT`, `SHORT_CODE_SAMPLE`, `TARGET_AUDIENCE`, `WHEN_NOT_TO_USE` |
| `CONTRIBUTING.md` | None |
| `docs/README.md` | None |
| `docs/user-guide/README.md` | `ASSUMED_KNOWLEDGE`, `USER_AUDIENCE`, `USER_GOAL` |
| `docs/user-guide/getting-started/installation.md` | `EXTRA_ARTIFACT_ID`, `EXTRA_FEATURE`, `SOLISCODE_DEPENDENCY`, `SOLISCODE_DEPENDENCY_PROJECT`, `SOLISCODE_DEPENDENCY_VERSION` |
| `docs/user-guide/getting-started/first-steps.md` | `BRIEF_EXPLANATION`, `CONCEPT`, `CONCEPT_FILE`, `DURATION`, `LEARNING_OBJECTIVE`, `LINK_TO_EXAMPLE_FILE`, `RECAP_OF_ACCOMPLISHMENT`, `STEP_CODE`, `STEP_INSTRUCTION`, `STEP_OUTPUT`, `STEP_TITLE`, `TUTORIAL_OUTCOME` |
| `docs/user-guide/getting-started/next-steps.md` | `CONCEPT`, `CONCEPT_FILE`, `EXAMPLES_DIRECTORY_OR_URL`, `TASK`, `TASK_FILE` |
| `docs/user-guide/how-to/README.md` | `ONE_LINE_SUMMARY`, `TASK`, `TASK_FILE`, `TASK_GROUP` |
| `docs/user-guide/how-to/_template.md` | `CAVEAT_OR_BRANCH`, `CHECK_CODE`, `FILE`, `FIX`, `HOW_TO_CONFIRM_IT_WORKED`, `MIN_VERSION`, `OBJECT`, `OTHER_PREREQUISITE`, `RELATED_CONCEPT`, `RELATED_REFERENCE`, `STEP`, `STEP_CODE`, `SYMPTOM`, `VERB`, `WHAT_THE_READER_WILL_HAVE_ACHIEVED` |
| `docs/user-guide/concepts/README.md` | `COMPONENT`, `CONCEPT`, `CONCEPT_FILE`, `ONE_LINE_SUMMARY`, `ONE_PARAGRAPH_MENTAL_MODEL`, `RESULT_OR_OUTPUT` |
| `docs/user-guide/concepts/_template.md` | `CONCEPT`, `CORRECTION`, `DESIGN_RATIONALE_AND_TRADE_OFFS`, `DIAGRAM`, `EXPLANATION`, `FILE`, `MISCONCEPTION`, `ONE_OR_TWO_SENTENCE_SUMMARY`, `REFERENCE_PAGE`, `RELATED_CONCEPT`, `RELATIONSHIP`, `TASK` |
| `docs/user-guide/reference/api.md` | `PACKAGE`, `PACKAGE_PATH`, `PURPOSE` |
| `docs/user-guide/reference/cli.md` | `ARG`, `CLI_NAME`, `CODE`, `COMMAND`, `CONFIG_FILE_PATH`, `DEFAULT`, `DESCRIPTION`, `EXAMPLE_ARGS`, `FLAG`, `MEANING`, `ONE_LINE_DESCRIPTION` |
| `docs/user-guide/reference/configuration.md` | `CONFIG_FORMAT`, `DEFAULT`, `DEPRECATION_NOTE`, `DESCRIPTION`, `EXAMPLE`, `EXAMPLE_CONFIG_FILE`, `FILE`, `NAME`, `PROPERTY_PREFIX`, `SECTION_NAME`, `SETTING`, `SINCE_VERSION`, `SOURCE`, `TASK`, `TYPE`, `VALUES_OR_RANGE` |
| `docs/user-guide/reference/errors.md` | `ERROR_ANCHOR`, `EXACT_ERROR_MESSAGE`, `EXCEPTION`, `FIX_STEP`, `LINK`, `RELATED_PAGE`, `SHORT_MESSAGE`, `WHY_IT_HAPPENS` |
| `docs/user-guide/troubleshooting.md` | `ANSWER`, `CAUSE`, `FIX`, `QUESTION`, `SYMPTOM` |
| `docs/user-guide/upgrading.md` | `CHANGE_TITLE`, `DESCRIPTION`, `NEW`, `NEW_USAGE`, `NEW_VERSION`, `OLD`, `OLD_USAGE`, `OLD_VERSION`, `ONE_PARAGRAPH_OVERVIEW`, `RATIONALE`, `REMOVAL_VERSION_OR_NOT_YET` |
| `docs/user-guide/glossary.md` | `DEFINITION`, `LINK`, `RELATED_PAGE`, `TERM` |
| `docs/developer-guide/README.md` | None |
| `docs/developer-guide/getting-started/dev-environment.md` | `OTHER_TOOL`, `OTHER_TOOL_VERSION`, `PURPOSE` |
| `docs/developer-guide/getting-started/building.md` | None |
| `docs/developer-guide/getting-started/running-tests.md` | `BENCHMARK_CLASS`, `DEBUGGING_TIPS`, `SUITE`, `SUITE_COMMAND`, `SUITE_DIR`, `SUITE_NEEDS`, `TEST_CLASS`, `TEST_METHOD` |
| `docs/developer-guide/architecture/overview.md` | `DESIGN_DOC`, `DESIGN_PATH`, `MODULE_OR_PACKAGE`, `ONE_PARAGRAPH_PURPOSE`, `PART`, `RESPONSIBILITY`, `TOPIC` |
| `docs/developer-guide/architecture/code-layout.md` | `BASE_PACKAGE`, `COMMAND`, `CORE_LAYER`, `GENERATED_PATH`, `GENERATOR`, `INTERNAL_LAYER`, `OTHER_DEPENDENCY_RULES`, `PUBLIC_LAYER` |
| `docs/developer-guide/contributing/workflow.md` | None |
| `docs/developer-guide/contributing/coding-standards.md` | `API_DESIGN_PRINCIPLE`, `DEPENDENCY_RULE`, `ERROR_HANDLING_RULE`, `NAMING_RULE`, `NULLNESS_RULE` |
| `docs/developer-guide/contributing/commit-conventions.md` | None |
| `docs/developer-guide/contributing/testing-standards.md` | `ACTUAL`, `BEHAVIOUR_IN_A_SENTENCE`, `COVERAGE_MINIMUM`, `EXPECTED`, `FIXTURES_DIR`, `MOCKING_POLICY`, `OTHER_TEST_LIBRARIES`, `TEST_METHOD` |
| `docs/developer-guide/contributing/documentation.md` | None |
| `docs/developer-guide/maintainers/release-process.md` | None |
| `docs/developer-guide/maintainers/ci-cd.md` | None |
| `docs/developer-guide/maintainers/triage.md` | `ISSUE_RESPONSE_TIME`, `LABEL`, `LABEL_MEANING`, `MR_RESPONSE_TIME` |
| `docs/developer-guide/maintainers/security.md` | `ACK_TIME`, `ASSESS_TIME`, `FIX_TIME`, `SECURITY_TEAM` |
| `docs/developer-guide/troubleshooting.md` | `CAUSE`, `FIX`, `SYMPTOM` |

## Files the pages link to

The pages link to files a SolisCode library has, which are not in the templates: `RELEASES.md`, `LICENSE.txt`, `NOTICE`, `CLA.md`, `CLA-SIGNATURES.md` and the design documents under `docs/design/` (`system/constitution.md`, `system/architecture.md`, `reference/java-conventions.md`, `reference/build-and-test.md`, `reference/dependency-management.md`). If the library lacks one, add it, or change the link.

## Principles

1. **One audience for each document.** The README is for someone deciding. The user guide is for users. The developer guide is for contributors and maintainers.
2. **Each fact in one place.** Elsewhere, link to it. A gate is described in the parent's guide, so the pages link there, at the parent's tag, and don't describe it again.
3. **Diátaxis in the user guide.** Keep tutorials, how-to guides, reference and explanation on separate pages. Don't mix teaching with reference tables.
4. **The API reference is the Javadoc, generated from the code.** Never edit it by hand; improve the comments instead ([Documentation standards](docs/developer-guide/contributing/documentation.md)).
5. **Diagrams are Mermaid**, in fenced `mermaid` blocks, so that GitLab draws them and a diff shows their changes. No semicolons in a diagram.
6. **Every page ends with "See also"**, so that the pages can be read without a site generator.
7. **Plain, short sentences**, in the second person. No project shorthand that a newcomer would not know.

## See also

- [The documentation's home](docs/README.md), as a library gets it
- `docs/design/reference/documentation.md` in soliscode-parent: the design of these templates and of the published Javadoc
