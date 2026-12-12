---
type: decision
title: 0.1.0, 0.2.0 from main as it stood, then JGit parity as one big 0.3.0
updated: 2026-12-12
sources:
  - owner dialog 2026-12-10 "v0.1.0 after #15"
  - owner dialog 2026-12-11 "One big release"
  - owner dialog 2026-12-11 "Release 0.2.0 now (Recommended)"
  - https://github.com/marvinformatics/libgit4j/pull/20
  - https://github.com/marvinformatics/libgit4j/pull/29
---

# 0.1.0, 0.2.0 from main as it stood, then JGit parity as one big 0.3.0

## Orders

- Dialog, 2026-12-10, on the first libgit4j release: "v0.1.0 after #15
  (Recommended)".
- Dialog, 2026-12-11, "How should the API phases be released?": "One big
  release".
- Dialog, 2026-12-11, asked whether to cut a release now, since the write API
  was only on `main` and JGit parity was not reached: "Release 0.2.0 now
  (Recommended)". The chosen option read: "Cut 0.2.0 from main today (write
  and read sides, NIO, publishing) and publish it to GitHub Packages. JGit
  parity moves to 0.3.0."

## How it is applied

- v0.1.0 (the clone-and-checkout API) was released on GitHub on 2026-12-11.
- 0.2.0 was cut from `main` at 3b5dd1a, against libgit4j-libgit2 rc.1-2:
  the write and read sides, the NIO-only code, and publishing to GitHub
  Packages. It goes to Central too, since "Release central and ghrc" (see
  [Central and GitHub Packages](central-and-github-packages.md)). `main`
  then moved to `0.3.0-SNAPSHOT` (#29).
- 0.3.0 is now the one big release. It ships once every JGit example libgit2
  can do works ([feature complete](feature-complete.md)), with no
  intermediate API releases before it. The
  [master plan](../plan/master-plan.md) maps the areas.
- libgit4j-libgit2 keeps its own cycle; see
  [libgit2 versioning](libgit2-versioning.md).

## Replaced

"One big release" as 0.2.0; it now applies to 0.3.0 (see
[conflicts.md](../conflicts.md)).
