---
type: decision
title: git2-rs-shaped core with LibGit2Sharp sugar on top
updated: 2026-12-11
sources:
  - owner dialog 2026-12-10 "Which library should inspire libgit4j's Java API?"
  - owner dialog 2026-12-10 "Rename the Libgit2 class"
  - https://github.com/marvinformatics/libgit4j/pull/3
  - https://github.com/marvinformatics/libgit4j/pull/6
---

# git2-rs-shaped core with LibGit2Sharp sugar on top

## Order

Dialog, 2026-12-10, "Which library should inspire libgit4j's Java API?":
"git2-rs + Sharp sugar".

Dialog, 2026-12-10, rename the `Libgit2` class (init, features, version,
timeouts): "Libgit4j".

## Why

git2-rs maps libgit2 1:1 and owns its handles explicitly, which fits FFM and
try-with-resources. LibGit2Sharp's typed collections and
`head().peelToCommit()` style read well in Java.

## How it is applied

- The core follows git2-rs. Conveniences are a thin layer, added only when a
  real caller needs them, never replacing the core (root AGENTS.md, API
  rules).
- Names lean to the git CLI, with git2-rs and LibGit2Sharp as the
  alternatives, avoiding Java clashes such as `Object.clone` (#3, #6):
  `CloneBuilder`, `revParse`, `workTree`, `gitDir`.
- The entry class for process-wide settings is `Libgit4j`.

Related: [follow the other bindings](follow-other-bindings.md),
[handle ownership](../concepts/handle-ownership.md).
