---
type: decision
title: Every registry holds the same files, checksums and signatures
updated: 2026-12-12
sources:
  - owner 2026-12-12 "Release on central been identical is not enough. Must have same checksum and signatures"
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

## Replaced

[Central and GitHub Packages](central-and-github-packages.md) promised only
"same bytes" for the artifacts, through #19's single source of files. This
decision extends the promise to the signatures and checksum files and adds a
check that proves it.

## Status

Planned: no workflow implements the single signing or the cross-registry
check yet. See the [master plan](../plan/master-plan.md) and
[release and publish](../concepts/release-and-publish.md).
