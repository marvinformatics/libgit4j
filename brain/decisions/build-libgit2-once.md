---
type: decision
title: Build libgit2 once per version, in its own PR, and download it everywhere else
updated: 2026-12-11
sources:
  - owner 2026-12-10T10:05
  - owner dialog 2026-12-10 on libgit2 binaries
  - owner 2026-12-10T15:19
  - owner 2026-12-11T00:35
  - https://github.com/marvinformatics/libgit4j/pull/2
  - https://github.com/marvinformatics/libgit4j/pull/6
---

# Build libgit2 once per version, in its own PR, and download it everywhere else

## Orders

- 2026-12-10T10:05: "are we building our own libgit2, I would very much prefer
  to download it"
- Dialog, 2026-12-10, told no one publishes libgit2 2.0 binaries with
  SHA-256: "damn, that is rought"; then "Build once, release, download
  (Recommended)"; and on where to build Linux: "ok, keep using docker, if
  possible an official image that includes most of what you need, so
  dependabot keeps us up-to-date."
- 2026-12-10T15:19: "it shouldn't rebuild libgit2, libgit2 should only be
  build when there is a new version, and that should raise a PR just for that"
- 2026-12-11T00:35: "ok, libgit2 is whole different beast, and I hope to build
  it once in never"

## How it is applied

- libgit2 is built only for a new libgit4j-libgit2 version; normal builds use
  the published jar and need no cmake, docker or jextract.
- Changes under `libgit2/` go in their own PR, never mixed with api changes
  (root AGENTS.md, Modules).
- Linux builds in a pinned manylinux_2_28 image, which Dependabot tracks;
  macOS and Windows use the host toolchain.

## Replaced

The wish to download a prebuilt libgit2; see [conflicts.md](../conflicts.md).

See [the libgit2 module](../concepts/libgit2-module.md) and
[libgit2 versioning](libgit2-versioning.md).
