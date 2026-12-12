---
type: decision
title: Publish to Maven Central and GitHub Packages in parallel
updated: 2026-12-12
sources:
  - owner 2026-12-10T09:24
  - owner dialog 2026-12-11 "Reuse the working script"
  - owner dialog 2026-12-11 "Merge and publish anyway"
  - owner 2026-12-11T15:07
  - owner 2026-12-11T15:09
  - owner 2026-12-11T17:04
  - https://github.com/marvinformatics/libgit4j/pull/17
  - https://github.com/marvinformatics/libgit4j/pull/19
---

# Publish to Maven Central and GitHub Packages in parallel

## Orders

- 2026-12-10T09:24: "github release to generate jar releases targeting
  central"
- Dialog, 2026-12-11, after v0.1.0 published nothing under Maven 4: "Reuse
  the working script (Recommended)"; then, once #17 is approved, "Merge and
  publish anyway".
- 2026-12-11T15:07: "ok, 0.1.0 release is kinda blocked on central as we hit
  usage limit"; 15:09: "please manually release to ghrc for me" (GitHub
  Packages).
- 2026-12-11T17:04: "GitHub Packages and Central could happen in 2 steps that
  run in parallel, if one break I can re-run the other"
- 2026-12-12, asked how to handle #22 with Central blocked: "We got extra
  limits on central. Release central and ghrc". Central accepts uploads
  again, and every release goes to both. rc.1-3 is on both; 0.2.0 is on
  GitHub Packages and being published to Central. rc.1-1 gets a GitHub
  Packages copy and 0.1.0 is added to Central, through the sign-once flow of
  [identical artifacts and signatures](identical-artifacts-and-signatures.md)
  (#31).

## How it is applied

- Both artifacts publish to Central through `publish-to-central.sh` and the
  Central Publisher API; the Central Maven plugin is gone (#17).
- #19 (merged as 468d019) adds GitHub Packages. `central` and
  `github-packages` are sibling jobs, each running only when its registry
  lacks the version, so either can be re-run alone.
- Build once: every registry and the GitHub release take a version's files
  from whichever registry already has it (Central first, then GitHub
  Packages), and from this run's build only when neither has it. So both
  registries hold the same bytes. Files from Central must carry a valid
  signature by the release key.
- Same bytes is not enough: the signatures must match too, and the checksums
  must have the same values. Each version is signed once, and a step verifies
  it across registries. See
  [identical artifacts and signatures](identical-artifacts-and-signatures.md).
- The `libgit2-v<version>` GitHub release still means "on Central", because
  the api build resolves libgit4j-libgit2 from Central only.

## Replaced

Central only, through `central-publishing-maven-plugin`.

See [release and publish](../concepts/release-and-publish.md).
