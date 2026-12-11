---
type: decision
title: No JGit-compatible module
updated: 2026-12-11
sources:
  - owner 2026-12-10T09:28
  - owner 2026-12-10T18:48
  - owner 2026-12-10T18:51
  - owner dialog 2026-12-10 "Park it"
  - https://github.com/marvinformatics/libgit4j/pull/4
---

# No JGit-compatible module

## Order

2026-12-10T18:51: "fuck jgit support. just document using several
examples.... does jgit have official documentation or examples?! Use that as
a sample of examples we need documented". Dialog: "Park it (Recommended)".

## Why

A full drop-in is not feasible: JGit's API is huge and its `ObjectId` assumes
20-byte SHA-1 ids. The owner stopped caring about it.

## Replaced

2026-12-10T09:28: "if feseable, let's have a module that provides a drop in
replacement jgit api", built as `libgit4j-jgit` in `org.eclipse.jgit.*` on its
own branch (PR #4, closed 2026-12-10). See [conflicts.md](../conflicts.md).

## What stays

- JGit's examples are the sample of tasks to document; see
  [docs by tested examples](docs-by-tested-examples.md).
- `docs/coming-from-jgit.md` maps JGit tasks to libgit4j, answering "how hard
  it to migrate from jgit to libgit4j?" (dialog, 2026-12-10).
- Still to do: `docs/index.md` and `docs/architecture.md` still describe the
  module as planned; the [master plan](../plan/master-plan.md) tracks it.
