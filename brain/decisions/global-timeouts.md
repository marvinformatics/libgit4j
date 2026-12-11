---
type: decision
title: Server timeouts are process-wide only
updated: 2026-12-11
sources:
  - owner dialog 2026-12-10 on timeouts
  - https://github.com/marvinformatics/libgit4j/pull/6
---

# Server timeouts are process-wide only

## Order

Dialog, 2026-12-10. libgit2's network timeouts are global
(`git_libgit2_opts`), while JGit's `setTimeout` is per command. Answer:
"Global only".

## How it is applied

`Libgit4j.setServerConnectTimeout` and `setServerTimeout`, defaulting to 30 s
and 60 s (libgit2 alone waits forever). There is no per-operation timeout. On
Windows, WinHTTP uses the system timeouts.

See [network operations](../concepts/network-operations.md).
