---
type: decision
title: libgit4j-libgit2 copies libgit2's version plus a build number
updated: 2026-12-12
sources:
  - owner dialog 2026-12-12 "Both as snapshots"
  - owner dialog 2026-12-10 on libgit2 binaries
  - owner dialog 2026-12-10 on build-number bumps
  - owner 2026-12-10T19:40
  - https://github.com/marvinformatics/libgit4j/pull/2
---

# libgit4j-libgit2 copies libgit2's version plus a build number

## Orders

- Dialog, 2026-12-10: "Version wise, we should copy libgit2 version, but add
  some bits at the end in case we need a new build due to massive vunerability
  in some dependency"
- Dialog, 2026-12-10, on Dependabot's Dockerfile bumps needing a build-number
  bump and every libgit2 release triggering a libgit4j patch: "workflow opens a
  PR to bump both"
- 2026-12-10T19:40, asking about `2.0.0-rc.1-2`: "why 2.0.0-rc.1-2 ?" (answered:
  build 2 is the native-loading fix, #7).

## How it is applied

- Version `<libgit2.version>-<libgit2.build>`, e.g. `2.0.0-rc.1-2`,
  independent of libgit4j's own semver. Any change under `libgit2/` increments
  the build; a libgit2 bump resets it to 1 (root AGENTS.md, Modules).
- CI fails a `libgit2/` change without a new version;
  `libgit2-build-bump.yml` opens the PR that bumps it.
- Merging a new version publishes it and opens a PR moving the api to it and
  to the next libgit4j patch.
- Amended for now by the [snapshot phase](snapshot-phase.md): until 0.3.0's
  examples are done, new builds publish as snapshots to GitHub Packages only,
  and go to Central with libgit4j 0.3.0.

See [release and publish](../concepts/release-and-publish.md) and
[org bot](org-bot.md).
