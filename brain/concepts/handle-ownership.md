---
type: concept
title: Handles, errors and threads
updated: 2026-12-11
sources:
  - https://github.com/marvinformatics/libgit4j/pull/6
  - https://github.com/marvinformatics/libgit4j/pull/9
  - docs/introduction.md
---

# Handles, errors and threads

The rules are in the root AGENTS.md (API rules); this page explains how they
fit together.

## Handles

- Every native handle has exactly one Java owner, which frees it in
  `close()`. Handle types are `AutoCloseable`; `close()` is idempotent and
  throws no checked exception.
- A handle made from a repository is also tracked, strongly, by that
  `Repository`, which frees it on close if the caller has not. A Cleaner only
  logs leaks. See [strong handles](../decisions/strong-handles.md).
- A closed handle's methods throw `IllegalStateException`, except
  `toString()`, which says `<Type> (closed)`.
- Callers scope handles with try-with-resources; two in a row go in one `try`
  ([combine try-with-resources](../decisions/combine-try-with-resources.md)).

## Errors

- Every `int` result is checked. A negative one becomes an unchecked
  `GitException` from `git_error_last()`, read on the same thread, with
  `ErrorCode` and `ErrorClass`.
- `isTransientNetworkFailure()` and `isCancelled()` classify failures for
  retries; see [network operations](network-operations.md).
- `OWNER` errors carry git's `safe.directory` hint, quoted like git.

## Threads

One `Repository` per thread. Upcalls run on the calling thread, and their
arena lives for the whole native operation.

No libgit2 type or `MemorySegment` reaches the public API; the api calls
libgit2 only through `Git2Loader.git2()`.
