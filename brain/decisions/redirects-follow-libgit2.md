---
type: decision
title: Redirects behave as libgit2 does, with a note for the future
updated: 2026-12-11
sources:
  - owner dialog 2026-12-10 on Windows redirects
  - https://github.com/marvinformatics/libgit4j/pull/6
---

# Redirects behave as libgit2 does, with a note for the future

## Order

Dialog, 2026-12-10: "is the follow redirects a limitation on libgit2? If
libgit2 refuses to follow redirect I don't want to decide in a different way.
I very much prefer to follow redirects, but I will assume libgit2 knows what
they are doing, so, for my part document and leave a TODO/TBD comment that we
might follow redirects in a future version (only if that goes into libgit4j
code otherwise is documentation only)."

## How it is applied

- libgit2's own Windows transport follows only redirects to `https://`; that
  is libgit2 code, not WinHTTP. libgit4j does the same.
- `docs/planned-api.md` has a Future note; the only TODO sits in
  `RemoteCallbacks` next to the `follow_redirects` setting.
- With credentials set, redirects to another host are refused.

See [network operations](../concepts/network-operations.md).
