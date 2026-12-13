---
type: decision
title: Protect main with a ruleset and one required ci check
updated: 2026-12-13
sources:
  - owner 2026-12-10T15:12
  - https://github.com/marvinformatics/libgit4j/pull/6
  - owner 2026-12-13 "I can't merge it either"
  - owner dialog 2026-12-13 "Admin bypass, PRs only (Recommended)"
---

# Protect main with a ruleset and one required ci check

## Order

2026-12-10T15:12: "protect main now"

2026-12-13, while #150 and #152 were needed to turn `main` green: "I
can't merge it either". Then, owner dialog. Question: "Your screenshot
matches what I found. The "Protect main" ruleset has an empty bypass
list, so neither of us can bypass it. Your "Fail, admin bypass" rule
can't work until a bypass exists. Today nothing can merge: every PR needs
ci green, and ci stays red until the Windows fixes (#150, #152) land.
Should I add the repository admin role to that ruleset's bypass list?"
Answer: "Admin bypass, PRs only (Recommended)": the admin role is added
with bypass mode `pull_request`; admins can merge a PR past a failing
check but still can't push or force-push to `main`; it is used only for
`main`-fix PRs; linear history and squash-only stay enforced.

## How it is applied

The "Protect main" ruleset: `main` changes only through squash-merged PRs
with green CI, keeps a linear history, and cannot be deleted or force-pushed.
The required check is the `ci` job in `build.yml`, which fails unless every
test row passed, so a new row needs no ruleset change (#6; root AGENTS.md,
Git).

While `main` is red, the fix PR merges with admin bypass, the owner's
exception; see [conflicts.md](../conflicts.md) and
[full suite on main](full-suite-on-main.md). The ruleset's one bypass
actor is the repository admin role (`RepositoryRole` id 5) in mode
`pull_request`, added on 2026-12-13: an admin can merge a PR past a
failing check, but nobody can push or force-push to `main`, and linear
history and squash-only merges still apply. It is used only for PRs that
fix `main`; #150 was the first, merged as 1b6cb2e.

Related: [squash-only merges](squash-only.md),
[CI and caching](../concepts/ci-and-caching.md).
