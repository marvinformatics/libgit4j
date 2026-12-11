---
type: decision
title: Handles are strong references, scoped with try-with-resources
updated: 2026-12-11
sources:
  - owner dialog 2026-12-10 on unclosed handles
  - https://github.com/marvinformatics/libgit4j/pull/6
---

# Handles are strong references, scoped with try-with-resources

## Order

Dialog, 2026-12-10, "Handles: what should happen to handles you never
close?": "strong references that should be designed to be handled with
try-with-resources java feature"

## How it is applied

- Every handle type is `AutoCloseable` with an idempotent `close()` and no
  checked exception.
- `Repository` holds its child handles strongly and frees any still open when
  it closes. A Cleaner only logs leaks.

## Replaced

An agent's weak tracking of child handles, which would have leaked dropped
handles' native memory.

See [handle ownership](../concepts/handle-ownership.md).
