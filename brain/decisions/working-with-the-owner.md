---
type: decision
title: How sessions work with the owner on libgit4j
updated: 2026-12-11
sources:
  - owner 2026-12-10T11:57
  - owner 2026-12-10T11:57 (ask in dialog)
  - owner 2026-12-10T12:37
  - owner dialog 2026-12-10 on PR #5's review
---

# How sessions work with the owner on libgit4j

## Orders

- 2026-12-10T11:57: "yes, prune as you go"
- 2026-12-10T11:57: "everytime you need me, use the answer box thing, I might
  lose questions on text"
- 2026-12-10T12:37: "keep going while I'm away, decide any questions agent
  have for me, and once I'm back ask me to double check"
- Dialog, 2026-12-10, on reviewing PR #5: security audit "quick
  (Recommended)", naming check "One per method, everything".

## How it is applied

- Prune a merged PR's branch and worktree right after it merges, without
  asking; never touch unmerged work or `main`.
- Every question or request to the owner goes in the answer dialog, with the
  recommended option first.
- When the owner is away, decide and keep going, then put every call to the
  owner for a double check; see
  [accepted safety defaults](accepted-safety-defaults.md).
- Naming matters: reviews check that each new method's name says what it does.
