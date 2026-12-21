---
type: decision
title: Protect main with a ruleset and one required ci check
updated: 2026-12-21
sources:
  - owner 2026-12-10T15:12
  - https://github.com/marvinformatics/libgit4j/pull/6
  - owner 2026-12-13 "I can't merge it either"
  - owner dialog 2026-12-13 "Admin bypass, PRs only (Recommended)"
  - owner dialog 2026-12-13 "Both cases (Recommended)"
  - owner dialog 2026-12-21 "Direct push, bypass rule (Recommended)"
  - owner dialog 2026-12-21 "Only allow me to bypass it"
  - https://github.com/marvinformatics/libgit4j/pull/201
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

That question's "only for main-fix PRs" was the manager's mistake: it
left out the owner's earlier exception for macOS jobs that never got a
runner. Owner dialog, 2026-12-13, asked which should stand: "Both cases
(Recommended)": the admin bypass is used for the PR that fixes a red
`main` and for a PR whose only failures are macOS jobs that never got a
runner, as the owner's rule already said; only the bypass mode (PRs only)
is new.

2026-12-21, asked how brain changes should land once they skip PRs:
"Direct push, bypass rule (Recommended)"; the option said the bypass is
for the owner's account, since rulesets can't scope by path. Then, asked
whether a server-side guard should back the local hook: "Only allow me to
bypass it". Both are quoted in full in [conflicts.md](../conflicts.md).

## How it is applied

The "Protect main" ruleset: `main` changes only through squash-merged PRs
with green CI, keeps a linear history, and cannot be deleted or force-pushed.
The one exception is the brain: brain-only commits are pushed straight to
`main` through the bypass below
([the OKF brain](okf-brain.md)).
The required check is the `ci` job in `build.yml`, which fails unless every
test row passed, so a new row needs no ruleset change (#6; root AGENTS.md,
Git).

While `main` is red, the fix PR merges with admin bypass, the owner's
exception; see [conflicts.md](../conflicts.md) and
[full suite on main](full-suite-on-main.md). The ruleset's one bypass
actor was the repository admin role (`RepositoryRole` id 5) in mode
`pull_request`, added on 2026-12-13: an admin could merge a PR past a
failing check, but nobody could push to `main`. With
[#201](https://github.com/marvinformatics/libgit4j/pull/201), merged as 51d10bc
on 2026-12-21, it is the organization admin role in mode `always`,
replacing the repository admin role; the rules are otherwise unchanged
(verified by the manager). Rulesets cannot scope a bypass by path or
name a user, and the owner is the only organization admin, which is the
manager's reading of "Only allow me to bypass it"; agents push as the
owner's account. GitHub itself no longer stops that account from pushing
code, force-pushing or deleting `main`: for pushes to `main` the only
guard is `.githooks/pre-push`, which a push with `--no-verify` or from a
clone without the hook skips. The owner declined a server-side guard
job. For PRs the bypass is still used in two cases only:
the PR that fixes a red `main` (#150 was the first, merged as 1b6cb2e),
and a PR whose only failures are macOS jobs that never got a runner
([macOS runner capacity](macos-runner-capacity.md)).

Related: [squash-only merges](squash-only.md),
[CI and caching](../concepts/ci-and-caching.md).
