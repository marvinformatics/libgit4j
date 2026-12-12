---
type: decision
title: Protect main with a ruleset and one required ci check
updated: 2026-12-11
sources:
  - owner 2026-12-10T15:12
  - https://github.com/marvinformatics/libgit4j/pull/6
---

# Protect main with a ruleset and one required ci check

## Order

2026-12-10T15:12: "protect main now"

## How it is applied

The "Protect main" ruleset: `main` changes only through squash-merged PRs
with green CI, keeps a linear history, and cannot be deleted or force-pushed.
The required check is the `ci` job in `build.yml`, which fails unless every
test row passed, so a new row needs no ruleset change (#6; root AGENTS.md,
Git).

While `main` is red, the fix PR merges with admin bypass, the owner's
exception; see [conflicts.md](../conflicts.md) and
[full suite on main](full-suite-on-main.md).

Related: [squash-only merges](squash-only.md),
[CI and caching](../concepts/ci-and-caching.md).
