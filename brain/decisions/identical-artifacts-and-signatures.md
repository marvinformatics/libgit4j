---
type: decision
title: Every registry holds the same files, checksums and signatures
updated: 2026-12-12
sources:
  - owner 2026-12-12 "Release on central been identical is not enough. Must have same checksum and signatures"
  - owner dialog 2026-12-12 "Probe, then delete it (Recommended)"
  - owner dialog 2026-12-12 "Fix rc.1-2 too"
  - https://github.com/marvinformatics/libgit4j/pull/19
---

# Every registry holds the same files, checksums and signatures

## Order

2026-12-12: "Release on central been identical is not enough. Must have same
checksum and signatures"

## Decision

- For each version, every registry (Central and GitHub Packages) holds
  byte-identical artifacts, `.asc` signatures and checksum files.
- Each version is signed exactly once. The signatures travel with the
  artifacts to every registry; no registry gets a second signing.
- A verification step compares every file of the version across registries,
  artifacts, signatures and checksums alike.

## Probe first

Dialog, 2026-12-12, asked whether to find out from CI if GitHub Packages
keeps uploaded checksum files or computes its own, and whether it accepts new
files on an existing version: "Probe, then delete it (Recommended)". A
throwaway version is published from CI to learn this, then deleted.

## Versions already out

Dialog, 2026-12-12, asked what to do with rc.1-2 (on both registries, but
with no `.asc` and different checksum bytes on GitHub Packages) and 0.1.0
(only on GitHub Packages, with no `.asc`), given that Central files can never
change: "Fix rc.1-2 too". The chosen option read: "Also delete rc.1-2 from
GitHub Packages and re-upload it so it matches Central byte for byte,
newline-terminated checksums included."

- **rc.1-2:** delete it from GitHub Packages and re-upload Central's files
  byte for byte, newline-terminated checksums included.
- **0.1.0:** delete it from GitHub Packages and publish it to both registries
  through the sign-once flow.
- **rc.1-3 and 0.2.0:** the first releases under the rule. Neither is
  published yet: the rc.1-3 run was cancelled and the v0.2.0 run failed
  before building. Both wait for the sign-once flow.

## Replaced

[Central and GitHub Packages](central-and-github-packages.md) promised only
"same bytes" for the artifacts, through #19's single source of files. This
decision extends the promise to the signatures and checksum files and adds a
check that proves it.

## Status

Planned: no workflow implements the single signing, the cross-registry check
or the GitHub Packages probe yet. See the [master plan](../plan/master-plan.md) and
[release and publish](../concepts/release-and-publish.md).
