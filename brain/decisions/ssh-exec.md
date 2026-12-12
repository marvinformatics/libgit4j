---
type: decision
title: SSH through the system ssh binary (USE_SSH=exec)
updated: 2026-12-12
sources:
  - owner dialog 2026-12-11 on SSH
  - https://github.com/marvinformatics/libgit4j/pull/22
---

# SSH through the system ssh binary (USE_SSH=exec)

## Order

Dialog, 2026-12-11. Asked whether libgit4j should support SSH (exec mode or
bundled libssh2): "libgit4j-libgit2 should expose everything libgit2,
everything". On build options: "how does other people that use libgit2 solved
this? ... Handle it the same way."

## Decision

`-DUSE_SSH=exec`: libgit2 runs the system `ssh`, or the one `GIT_SSH_COMMAND`,
`GIT_SSH` or `core.sshCommand` names, like git. No libssh2, no new native
dependency. LibGit2Sharp does the same; the others use libssh2 or exec.

## Status

Done: #22 merged as 4a5beae (libgit4j-libgit2 `2.0.0-rc.1-3`), published to
Central and GitHub Packages by Main run 48909307494, without `.asc` on GitHub
Packages; Main run 48912947131 added them, so it is identical on both
([identical artifacts and signatures](identical-artifacts-and-signatures.md)).
`BindingsLoadTest` checks that the SSH backend is
`exec` on every platform. #22 also binds the exported `git2/sys/*.h`
functions that were never bound; see
[bind and wrap everything](bind-and-wrap-everything.md). The api PR that moves
to `-3` must expect `Feature.SSH`. An SSH clone IT belongs with the transport
and SSH part of the API.

Related: [follow the other bindings](follow-other-bindings.md),
[Central and GitHub Packages](central-and-github-packages.md).
