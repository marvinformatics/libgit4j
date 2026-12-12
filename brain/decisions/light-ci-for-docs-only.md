---
type: decision
title: Brain-only and markdown-only PRs run a light build
updated: 2026-12-12
sources:
  - owner 2026-12-12 "PRs that are brain only need a much lighter build"
---

# Brain-only and markdown-only PRs run a light build

## Order

2026-12-12: "PRs that are brain only need a much lighter build. No need to
build java code on .md changes".

## Decision

- A PR that changes only `brain/` or only markdown files runs the brain
  validation and nothing else: no Java build, no test rows on six
  platforms.
- The required `ci` check still reports on such a PR, so the "Protect main"
  ruleset needs no change and a PR is never left without checks.

## How it is applied

Planned: the coding agent implements it in a CI PR after #50. The brain
validation today is `BrainTest`, a JUnit test in the `tests` module; how it
runs without the Java build is for that PR to settle.

See [CI and caching](../concepts/ci-and-caching.md),
[protect main](protect-main.md) and the [OKF brain](okf-brain.md).
