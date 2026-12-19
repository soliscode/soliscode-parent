# Upgrading

<!-- GUIDANCE: One section for each release that asks something of a user: a changed or removed API, a
     deprecation, a new requirement. Newest first. The full list of changes belongs in RELEASES.md; this page
     covers only what a user must DO. -->

For the full list of changes in each release, see [RELEASES.md](../../RELEASES.md).

## Moving to a new release

1. Install the new release, and the SolisCode libraries it depends on, as [Installation](getting-started/installation.md) says. Maven downloads the SolisCode parent it builds on from Maven Central.
2. Change the `<version>` of `com.soliscode:{{ARTIFACT_ID}}` in your POM.
3. Read the section below for each release between yours and the new one, and make the changes it lists.
4. Build, and fix each use of a deprecated class or member that the compiler reports.

## Upgrading to {{NEW_VERSION}} from {{OLD_VERSION}}

**Summary:** {{ONE_PARAGRAPH_OVERVIEW}}

### Breaking changes

#### {{CHANGE_TITLE}}

**What changed:** {{DESCRIPTION}}
**Why:** {{RATIONALE}}
**What you do:**

```diff
- {{OLD_USAGE}}
+ {{NEW_USAGE}}
```

### Deprecations

| Deprecated | Use instead | Removed |
|---|---|---|
| `{{OLD}}` | `{{NEW}}` | {{REMOVAL_VERSION_OR_NOT_YET}} |

## Version support

Before 1.0.0, versions are `0.1.N`, and any release may change the public API. Only the newest release gets fixes: a fault is fixed in the next release, not in an older one.

## See also

- [API reference](reference/api.md#stability-and-versioning)
- [Installation](getting-started/installation.md)
