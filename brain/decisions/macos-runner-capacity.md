---
type: decision
title: macOS jobs may wait longer, re-run, or be merged past when GitHub has no runner
updated: 2026-12-12
sources:
  - owner dialog 2026-12-10 on macOS runner capacity
  - owner dialog 2026-12-11 "Allow longer mac waits"
  - owner 2026-12-11 "For now, feel free to merge if Mac failed due to lack of runners"
---

# macOS jobs may wait longer, re-run, or be merged past when GitHub has no runner

## Orders

- Dialog, 2026-12-10. GitHub's macOS arm64 runners were short of capacity
  (actions/runner-images#15291), and about half the macOS test jobs never got
  a machine and were cancelled: "rerun now, can we give mac 2 hours to run?"
- Dialog, 2026-12-11, asked how that squares with "No retries, `@Disabled` or
  timeout bumps for flaky tests": "Allow longer mac waits".

## Decision

A narrow exception for runner capacity: a macOS job that GitHub never gives a
runner may wait longer and be re-run automatically. Flaky tests still get
their mechanism fixed, never retries or longer timeouts. The exception is in
the root AGENTS.md, Code style.

## Merging past a missing macOS runner (for now)

Order, 2026-12-11: "For now, feel free to merge if Mac failed due to lack of
runners".

This is a temporary exception to "Merge when the review is `APPROVE` and every
CI check is green" (root AGENTS.md, Code review):

- It applies only when every macOS row that failed was cancelled without ever
  getting a runner (zero steps run), and every other row passed.
- The merge then uses admin bypass of the `ci` requirement.
- A macOS job that ran and failed still blocks.

## Status

Done in #27: `macos-runner-retry.yml` runs when Build, Main or Release
finishes without success. It re-runs only macOS jobs that were cancelled
with no runner, no steps and GitHub's "not acquired by Runner" annotation,
one job at a time, never `rerun --failed`, and stops after the run reaches 4
attempts.
See the [master plan](../plan/master-plan.md) and
[CI and caching](../concepts/ci-and-caching.md). The pool kept failing, so
Apple Silicon rows move to `macos-latest`; see [macos-latest](macos-latest.md).

## Replaced

The open conflict in [conflicts.md](../conflicts.md).
