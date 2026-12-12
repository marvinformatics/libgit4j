---
type: decision
title: The API's bar is JGit feature parity for now; the bindings expose everything
updated: 2026-12-12
sources:
  - owner dialog 2026-12-12 "Full JGit parity first (Recommended)"
  - owner 2026-12-12 "What about LFS support?"
  - owner dialog 2026-12-12 "In 0.3.0, last (Recommended)"
  - owner 2026-12-11T15:32
  - owner 2026-12-11T16:44
  - owner dialog 2026-12-11 on the feature-complete yardstick
  - owner dialog 2026-12-11 on which order wins
  - docs/coming-from-jgit.md
---

# The API's bar is JGit feature parity for now; the bindings expose everything

## Orders

- 2026-12-11T15:32: "libgit4j must be feature complete, covering what libgit2
  offers. is libgit2 able to cover the 80 example from jgit that you mentioned
  on an earlier session?"
- 2026-12-11T16:44: "are we now covering the 80 examples from jgit?"
- Dialog, 2026-12-11, asked whether the yardstick is everything libgit2 offers
  or JGit's 68-task list: "for libgit4j if it is feature compatible with jgit
  examples that is fine. Now, for libgit2 bindings, expose the kitchen sink."
- Dialog, 2026-12-11, asked which order wins: "`libgit4j-libgit2
  2.0.0-rc.1-3` must expose everything libgit2 offers. libgit4j for now, is
  good enough with jgit feature parity"
- Dialog, 2026-12-12, asked whether 0.3.0 ships after the areas the manager
  had called "the JGit-parity list" or once every JGit task libgit2 can do
  works: "Full JGit parity first (Recommended)". See
  [conflicts.md](../conflicts.md).
- 2026-12-12: "What about LFS support?" Then, in a dialog, told that LFS can
  be built in Java on libgit2's filter API in about 2 to 3 PRs: "In 0.3.0,
  last (Recommended)". The option read: "It counts as JGit parity, since
  JGit has LFS. It's built after the other parity groups, so the everyday
  tasks land first, and 0.3.0 waits for it."

## Decision

- **libgit4j's API**: the current bar is JGit feature parity, meaning every
  JGit example libgit2 can do works. JGit's examples cover 68 tasks;
  `docs/coming-from-jgit.md` maps the covered ones and lists the rest.
- **Longer term** ("for now"): wrap the rest of libgit2. `ApiCoverageTest`
  and `not-wrapped.txt` stay as the tracking list.
- **libgit4j-libgit2** exposes everything libgit2 offers, starting with
  `2.0.0-rc.1-3` (#22); see [bind and wrap everything](bind-and-wrap-everything.md).
- JGit examples libgit2 cannot do (such as gc) are out of scope; the
  [master plan](../plan/master-plan.md) lists them.
- LFS is in 0.3.0, built last: libgit2 has no LFS, but libgit4j builds it in
  Java on libgit2's filter API, as JGit's `org.eclipse.jgit.lfs` does, in the
  opt-in `libgit4j-lfs` module ([LFS module](lfs-module.md)). It was first
  listed as out of scope by mistake.

The rule is in the root AGENTS.md, API rules.

## Replaced

- "The public API wraps every libgit2 capability" as the immediate bar; see
  [conflicts.md](../conflicts.md).
- The master plan's open question "are the JGit examples the benchmark?".

Related: [one big release](one-big-release.md),
[docs by tested examples](docs-by-tested-examples.md).
