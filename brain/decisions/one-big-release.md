---
type: decision
title: 0.1.0 after the examples, then the full API as one big 0.2.0
updated: 2026-12-11
sources:
  - owner dialog 2026-12-10 "v0.1.0 after #15"
  - owner dialog 2026-12-11 "One big release"
  - https://github.com/marvinformatics/libgit4j/pull/20
---

# 0.1.0 after the examples, then the full API as one big 0.2.0

## Orders

- Dialog, 2026-12-10, on the first libgit4j release: "v0.1.0 after #15
  (Recommended)".
- Dialog, 2026-12-11, "How should the API phases be released?": "One big
  release".

## How it is applied

- v0.1.0 (the clone-and-checkout API) was released on GitHub on 2026-12-11.
- `main` moved to `0.2.0-SNAPSHOT` (#20). 0.2.0 ships once every JGit
  example libgit2 can do works ([feature complete](feature-complete.md)); the
  [master plan](../plan/master-plan.md) maps the areas. No intermediate API
  releases.
- libgit4j-libgit2 keeps its own cycle; see
  [libgit2 versioning](libgit2-versioning.md).
