---
type: decision
title: libgit4j-libgit2 copies libgit2's version plus a build number
updated: 2026-12-21
sources:
  - owner dialog 2026-12-12 "Both as snapshots"
  - owner dialog 2026-12-10 on libgit2 binaries
  - owner dialog 2026-12-10 on build-number bumps
  - owner 2026-12-10T19:40
  - https://github.com/marvinformatics/libgit4j/pull/2
  - owner 2026-12-13 "Seems there are several PRs open for -7-SNAPSHOT"
  - owner dialog 2026-12-13 "Renumber to rc.1-4"
  - https://github.com/marvinformatics/libgit4j/pull/196
  - owner dialog 2026-12-21 "Commit and push (Recommended)"
  - owner 2026-12-21 "Enable auto merge+squash on 196"
  - owner dialog 2026-12-21 "I already approved the pr"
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
- 2026-12-13: "Seems there are several PRs open for -7-SNAPSHOT, should
  be just one"

## How it is applied

- Version `<libgit2.version>-<libgit2.build>`, e.g. `2.0.0-rc.1-2`,
  independent of libgit4j's own semver. Any change under `libgit2/` increments
  the build; a libgit2 bump resets it to 1 (root AGENTS.md, Modules).
- CI fails a `libgit2/` change without a new version;
  `libgit2-build-bump.yml` opens the PR that bumps it.
- One batch of `libgit2/` updates produces exactly one PR (the
  manager's reading of the 2026-12-13 order): Dependabot groups the
  libgit2 image bumps, and `libgit2-build-bump.yml` never opens a second
  release PR or claims a build number already in use
  ([#176](https://github.com/marvinformatics/libgit4j/pull/176), merged
  as 1f7ca72). Alpine's apk packages get their own bump workflow
  ([#172](https://github.com/marvinformatics/libgit4j/pull/172), merged
  as 74c4494). The eight
  duplicates of 2026-12-13 (#160 to #162, #164, #167 to #170) were
  closed in favour of one combined images PR at `8-SNAPSHOT`,
  [#175](https://github.com/marvinformatics/libgit4j/pull/175), merged as
  84d74b9.
- **One-time exception** (owner, 2026-12-13, "Renumber to rc.1-4"): the
  snapshot phase ends by releasing `2.0.0-rc.1-4` to Central, not
  rc.1-8, so Central has no gap. The snapshots `4-SNAPSHOT` to
  `8-SNAPSHOT` on GitHub Packages were never released, and rc.1-4 sorts
  below them. This once, the build number does not follow "every
  `libgit2/` change increments it"; see
  [snapshot phase](snapshot-phase.md) and
  [conflicts.md](../conflicts.md).
- Merging a new version publishes it and opens a PR moving the api to it and
  to the next libgit4j patch.
- **libgit2 2.0.0 final** arrived as the bot's
  [#196](https://github.com/marvinformatics/libgit4j/pull/196), which reset the
  build to 1: libgit4j-libgit2 `2.0.0-1`, released on 2026-12-21. The PR
  was red until its binding lists matched the new headers; the owner had
  the fix pushed to the bot's branch ("Commit and push (Recommended)"),
  then ordered "Enable auto merge+squash on 196", and it merged as f6fde46
  on green CI. For #196 only, the owner's own approval stood in for the
  fresh-agent review ("I already approved the pr"); that review returned
  `APPROVE` after the merge. See [conflicts.md](../conflicts.md). The bot
  then opened [#198](https://github.com/marvinformatics/libgit4j/pull/198), moving
  the api to `2.0.0-1`; it merged as 4fcec2f the same day.
- Amended for now by the [snapshot phase](snapshot-phase.md): until 0.3.0's
  examples are done, new builds publish as snapshots to GitHub Packages only,
  and go to Central with libgit4j 0.3.0.

See [release and publish](../concepts/release-and-publish.md) and
[org bot](org-bot.md).
