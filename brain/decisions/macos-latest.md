---
type: decision
title: Apple Silicon CI rows run on macos-latest
updated: 2026-12-12
sources:
  - owner 2026-12-11 "macos-latest it is"
  - https://github.com/marvinformatics/libgit4j/pull/22
---

# Apple Silicon CI rows run on macos-latest

## Order

2026-12-11: "macos-latest it is"

GitHub's macos-15 arm64 pool kept failing to give jobs a runner, and GitHub
has no "any free Mac" label. The owner chose from four options: `macos-latest`,
pinning `macos-26`, a fallback label on re-run, and paid xlarge runners.

## Decision

- Every Apple Silicon row, tests and the libgit2 native build alike, runs on
  `macos-latest`. Intel stays on `macos-15-intel`.
- The minimum macOS the built library supports is pinned in the build, not
  set by whichever macOS the runner has.

## Status

Done in #22 (4a5beae). `libgit2.yml` (warm-up and native) and `build.yml`
(test) run Apple Silicon on `macos-latest`. `libgit2/build.sh` passes
`-DCMAKE_OSX_DEPLOYMENT_TARGET=11.0` and fails unless the dylib says
`minos 11.0`.

## Replaced

`macos-15` for Apple Silicon rows.

Related: [macOS runner capacity](macos-runner-capacity.md),
[vanilla runners](vanilla-runners.md),
[CI and caching](../concepts/ci-and-caching.md).
