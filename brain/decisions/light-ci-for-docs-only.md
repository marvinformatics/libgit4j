---
type: decision
title: Brain-only and markdown-only PRs run a light build
updated: 2026-12-12
sources:
  - owner 2026-12-12 "PRs that are brain only need a much lighter build"
  - https://github.com/marvinformatics/libgit4j/pull/52
---

# Brain-only and markdown-only PRs run a light build

## Order

2026-12-12: "PRs that are brain only need a much lighter build. No need to
build java code on .md changes".

## Decision

- A PR takes the light path only if every changed file is `.md`, with two
  exceptions that still take the full build:
  - `docs/examples.md`, `docs/introduction.md` and `docs/advanced.md`,
    because `DocsExamplesTest` checks all three
    ([#137](https://github.com/marvinformatics/libgit4j/pull/137), merged
    as e62c1e2; adding the two pages is the manager's reading, keeping the
    owner's rule that only pages that can't break the build skip it);
  - anything under `libgit2/`, because a change there bumps
    libgit4j-libgit2.
- The light path runs the brain validation and nothing else: no Java build,
  no test rows on six platforms.
- The required `ci` check still reports on such a PR, so the "Protect main"
  ruleset needs no change and a PR is never left without checks.

## How it is applied

Done in #52 (merged as e766702). The brain check moved to
`.github/scripts/CheckBrain.java`, which needs only a JDK. CI's `brain` job
runs it, and `BrainTest` runs the same script under `mvnw test`.

See [CI and caching](../concepts/ci-and-caching.md),
[protect main](protect-main.md) and the [OKF brain](okf-brain.md).
