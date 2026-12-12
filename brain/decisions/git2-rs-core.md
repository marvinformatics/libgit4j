---
type: decision
title: git2-rs-shaped core with LibGit2Sharp sugar on top
updated: 2026-12-12
sources:
  - owner 2026-12-10T09:25
  - owner 2026-12-10T09:48
  - owner 2026-12-10T10:54
  - owner dialog 2026-12-10 "let's follow git cli to naming things"
  - owner dialog 2026-12-10 "Which library should inspire libgit4j's Java API?"
  - owner dialog 2026-12-10 "Rename the Libgit2 class"
  - https://github.com/marvinformatics/libgit4j/pull/3
  - https://github.com/marvinformatics/libgit4j/pull/6
---

# git2-rs-shaped core with LibGit2Sharp sugar on top

## Orders

2026-12-10T09:25: "API wise, we want to copy any library that is know to have
a great API for git (jgit ain't it)."

Dialog, 2026-12-10, "Which library should inspire libgit4j's Java API?":
"git2-rs + Sharp sugar".

2026-12-10T09:48: "When a name suggestion colides with git2-rs + Sharp sugar,
let's have a new agent thinking over, I lean towards keeping naming as close
as possible to git cli commands as possible."

Dialog, 2026-12-10, `workdir` (git2-rs) against `--work-tree` (git CLI):
"let's follow git cli to naming things. And RETRY wise, if git cli has an
opinion use that, otherwise I don't care (use naming agents suggestion?!)".

2026-12-10T10:54: "whoever consumes LibGit4J[j] should have a java API,
following java conventions, an not have to deal with any C like code, for
instance `import com.marvinformatics.libgit4j.internal.ffi.git2_h;` that is
not good".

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
