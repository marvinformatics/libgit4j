---
type: concept
title: Releasing and publishing
updated: 2026-12-11
sources:
  - https://github.com/marvinformatics/libgit4j/pull/2
  - https://github.com/marvinformatics/libgit4j/pull/6
  - https://github.com/marvinformatics/libgit4j/pull/17
  - https://github.com/marvinformatics/libgit4j/pull/19
  - docs/releasing.md
---

# Releasing and publishing

Two independent release cycles.

## libgit4j-libgit2

1. A PR changes `libgit2/` and bumps `<libgit2.version>` or `<libgit2.build>`
   ([libgit2 versioning](../decisions/libgit2-versioning.md)). CI builds
   libgit2 on six runners, assembles the jar once and tests it everywhere.
2. Merging it runs `main.yml`: it signs and publishes exactly the tested jar
   through `publish-to-central.sh` (Central Publisher API), creates the
   `libgit2-v<version>` GitHub release from the jar on Central, and opens a
   PR, as `marvinformatics[bot]`, moving the api to it and to the next
   libgit4j patch ([org bot](../decisions/org-bot.md)).
3. Each step skips when already done, so a failed run is fixed by re-running.

`libgit2-v<version>` means "on Central"; CI checks the release instead of
asking Central, which rate-limits runners.

## libgit4j

1. Publish a GitHub release `v<major>.<minor>.<patch>`.
2. `release.yml` runs the full matrix, builds the api jar, sources, Javadoc
   and consumer POM, and publishes them with `publish-to-central.sh`; only
   then does it attach the jars to the release.
3. A run by hand with a tag publishes an existing release again, after
   checking the tag's release and `ci` check.

## GitHub Packages (PR #19, open)

`central` and `github-packages` become sibling jobs after one build, each
skipping when its registry has the version
([Central and GitHub Packages](../decisions/central-and-github-packages.md)).
Reading GitHub Packages needs a `read:packages` token.

## State on 2026-12-11

- Central: libgit4j-libgit2 rc.1-1 and rc.1-2. libgit4j 0.1.0 is not there:
  the org hit Central's release size limit, which resets 2027-01-01.
- GitHub releases: `libgit2-v2.0.0-rc.1-1`, `libgit2-v2.0.0-rc.1-2`, `v0.1.0`.

See the [master plan](../plan/master-plan.md) milestones.
