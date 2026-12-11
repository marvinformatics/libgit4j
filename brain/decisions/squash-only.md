---
type: decision
title: Squash-only merges with the PR title, and no rewrite of main
updated: 2026-12-11
sources:
  - owner dialog 2026-12-10 on the merge method
  - owner dialog 2026-12-10 "Rewrite main anyway"
  - owner 2026-12-10T14:26
  - owner dialog 2026-12-10 "Try the ruleset"
  - owner 2026-12-10T14:51
  - https://github.com/marvinformatics/libgit4j/pull/6
---

# Squash-only merges with the PR title, and no rewrite of main

## Orders

- Dialog, 2026-12-10, replacing an agent's merge-commit choice: "squash, are
  you able to turn PRs you already merged into squashes?!"
- Dialog: "Rewrite main anyway", reversed at 2026-12-10T14:26: "way, no main
  rewrite, leave as is".
- Dialog: "Try the ruleset (Recommended)" for every marvinformatics repo; the
  free plan refused, then 2026-12-10T14:51: "per repo it is".

## How it is applied

- PRs merge by squash, with the PR title as the one-line message (root
  AGENTS.md, Git).
- Merge commits #1 to #3 stay on `main` as they are.
- Each new marvinformatics repo gets squash-only settings when it is created.

Related: [protect main](protect-main.md), [conflicts.md](../conflicts.md).
