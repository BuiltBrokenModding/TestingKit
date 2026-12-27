---
name: update-project-version
description: Review commits since the latest version marker, explain their impact, and recommend or apply the next project version.
---

# Update project version

Use this skill when asked to review or update the project version. The release version is the `version` property in [gradle.properties](../../../gradle.properties); the Maven publication uses `project.version` from that property in [build.gradle](../../../build.gradle). Keep active consumer-facing version examples, such as the Maven coordinates in the [root README](../../../README.md), aligned with it when applying a bump.

## Establish the release range

1. Work from the repository root and inspect the current branch's `HEAD` history, not unrelated branches or tags.
2. Find the newest reachable commit whose **subject** exactly matches `chore: version MAJOR.MINOR.PATCH`, where each component is `0` or a non-zero digit followed by digits (for example, `chore: version 1.6.0`). Do not accept leading zeroes, prerelease suffixes, or build metadata in this marker. This is the baseline marker; exclude that commit from the changes being assessed.
3. If Git is unavailable, no matching marker exists, the current `gradle.properties` version is not a plain canonical `MAJOR.MINOR.PATCH`, or its version does not match the marker, stop without editing and report the problem. Ask the user to confirm a baseline instead of guessing.
4. Inspect the commits after the marker through `HEAD`, including their messages, changed paths, and diffs. Assess committed changes only; do not treat uncommitted work as part of the range. If an uncommitted change overlaps a file you need to update, preserve it and ask before editing.
5. If there are no commits after the marker, report that there is no version bump to apply.

Do not infer impact from commit subjects alone. For every commit, record its short hash, subject, concise change summary, affected paths, and impact (`Major`, `Minor`, `Patch`, or `None`) in the final report. Include all commits in the range; do not count a merge commit's aggregate diff as a second independent change when its merged commits are already listed.

## Classify impact and choose the bump

Apply this project's policy, which is intentionally narrower than default SemVer conventions:

| Impact | Project rule | Version change |
| --- | --- | --- |
| Major | A complete rework of the project. A breaking change alone is not a major bump under this project policy. | Increment major; set minor and patch to `0`. |
| Minor | A feature or a breaking adjustment to the library. A Conventional Commit with type `feat` (optionally scoped or marked with `!`) always triggers at least a minor bump. | Increment minor; set patch to `0`. |
| Patch | A code-changing commit that is not classified as Major or Minor, including bug fixes and non-breaking adjustments. Any such commit triggers at least a patch bump. | Increment patch. |
| None | No applicable library change, such as documentation-only changes or an upstream-version-only transition described below. | Do not bump for this impact alone. |

Minecraft and mod-loader versions are isolated histories. A change to a Minecraft or loader version does not automatically bump this project's version, even if compatibility code must change or behavior breaks between those upstream versions. Treat a commit whose changes are solely the upstream version transition and the code adaptations required by it as `None`; this exception takes precedence over automatic code-change and `feat` triggers. If the same commit also changes the library independently of that transition, classify that independent change normally. If it is unclear whether a code change is solely required by the upstream transition, ask the user before choosing a bump.

Choose the highest applicable impact across the range: `Major` over `Minor` over `Patch` over `None`. A `feat` commit triggers `Minor` even if other commits are patch-level, except for commits classified `None` under the upstream-only exception. Do not treat a `!` marker or `BREAKING CHANGE` footer as an automatic major bump; apply the project definitions above. If a complete project rework is plausible but not clear from the diffs, ask the user to confirm before applying a major bump.

Examples:

- `1.6.0` with only patch-level changes becomes `1.6.1`.
- `1.6.7` with any minor-level change becomes `1.7.0`.
- `3.5.7` with a complete project rework becomes `4.0.0`.
- A Minecraft/loader upgrade alone leaves the project version unchanged.

## Apply and verify

1. Present the commit-by-commit impact report and the proposed old-to-new version before editing.
2. If the user asked only for analysis, stop after the recommendation. If they asked to update the version, apply it only when the baseline and classification are unambiguous; otherwise ask first.
3. Update `version` in `gradle.properties` and only active documentation or coordinates that intentionally track the current release. Do not replace dependency versions, Minecraft/loader versions, historical changelog entries, or unrelated occurrences just because their numbers match.
4. Re-read the edited files and verify the calculated version and active release references. Do not create a commit or tag unless asked.

In the final report, state the baseline marker, every assessed commit and its impact, the selected bump and reason, the resulting version (or that it remains unchanged), files updated, and any verification that could not be completed.