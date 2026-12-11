---
type: decision
title: The API is feature complete when every JGit example libgit2 can do works
updated: 2026-12-11
sources:
  - owner 2026-12-11T15:32
  - owner 2026-12-11T16:44
  - owner dialog 2026-12-11 on the feature-complete yardstick
  - docs/coming-from-jgit.md
---

# The API is feature complete when every JGit example libgit2 can do works

## Orders

- 2026-12-11T15:32: "libgit4j must be feature complete, covering what libgit2
  offers. is libgit2 able to cover the 80 example from jgit that you mentioned
  on an earlier session?"
- 2026-12-11T16:44: "are we now covering the 80 examples from jgit?"
- Dialog, 2026-12-11, asked whether the yardstick is everything libgit2 offers
  or JGit's 68-task list: "for libgit4j if it is feature compatible with jgit
  examples that is fine. Now, for libgit2 bindings, expose the kitchen sink."

## Decision

- **libgit4j's API** is feature complete when every JGit example that libgit2
  can do works through it. JGit's examples cover 68 tasks;
  `docs/coming-from-jgit.md` maps the covered ones and lists the rest.
- **libgit4j-libgit2** binds everything, at all times; see
  [bind and wrap everything](bind-and-wrap-everything.md).
- JGit examples libgit2 cannot do (such as gc or LFS) are out of scope; the
  [master plan](../plan/master-plan.md) lists them.

Whether the API must still wrap capabilities beyond JGit parity is open; see
[conflicts.md](../conflicts.md).

## Replaced

The open question "are the JGit examples the benchmark?" in the master plan.

Related: [one big release](one-big-release.md),
[docs by tested examples](docs-by-tested-examples.md).
