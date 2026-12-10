---
title: Introduction
nav_order: 2
---

# Introduction
{: .no_toc }

1. TOC
{:toc}

---

{: .planned }
> This page describes the planned model. Nothing here is implemented yet.

## The git2-rs model

libgit4j takes two projects as inspiration: its core follows the
[git2-rs](https://github.com/rust-lang/git2-rs) model, and a thin layer of
[LibGit2Sharp-style conveniences](#conveniences-inspired-by-libgit2sharp) sits
on top. Names lean to the git CLI, with git2-rs and LibGit2Sharp names as the
alternatives, and avoid clashes with Java such as `Object.clone`. The core
mapping:

| git2-rs | libgit4j |
|:--------|:---------|
| Owned handles freed on `Drop` | `AutoCloseable` handles backed by an FFM `Arena` |
| `Error` with `ErrorCode` and `ErrorClass` | `GitException` with `ErrorCode` and `ErrorClass` |
| `FetchOptions`, `RemoteCallbacks`, `build::RepoBuilder`, `build::CheckoutBuilder` | Fluent `FetchOptions`, `CloneBuilder` and `CheckoutOptions`; credentials and progress folded into `FetchOptions` |
| Objects borrowed from a `Repository` | Objects that hold their `Repository` |

## Why git2-rs

git2-rs is a mature, widely used binding of the same C library. Following it
gives libgit4j a tested shape for ownership, errors and options instead of a new
design. Its structure and concepts carry over to Java; names lean to the git
CLI (`revParse`, `addRemote`, `CloneBuilder`), so git2-rs examples translate
rather than copy.
Exposing raw libgit2 calls would leak native memory and C types into user code;
a JGit-style API would hide which libgit2 call does the work. git2-rs sits
between the two: its names and semantics map 1:1 to libgit2, and its owned
handles map to `AutoCloseable`.

## Conveniences inspired by LibGit2Sharp

On top of the git2-rs layer, libgit4j adds a few conveniences in the style of
[LibGit2Sharp](https://github.com/libgit2/libgit2sharp), the .NET binding of
libgit2:

- typed collections such as `repo.branches()` and `repo.remotes()`
- shortcuts such as `repo.head().peelToCommit()`

The rule: a convenience is added only when a real caller needs it, it is built
from git2-rs-layer calls, and it never replaces them. Everything it does stays
reachable through the git2-rs API.

## Convention over configuration

Everything works with zero setup; options exist only to deviate from the
default.

- The native library is picked automatically from the OS and architecture.
  `LIBGIT4J_LIBRARY_PATH` is only an override.
- `Libgit2` initialises lazily on first use; there is no init call.
- Builders have working defaults, so `new CloneBuilder().clone(url, path)`
  needs no options.
- The object format is detected when a repository is cloned or opened, never
  declared. `InitOptions.objectFormat` exists only to create a SHA-256
  repository.

## Handle ownership

- Every native handle is owned by exactly one Java object, which frees it in
  `close()`. Use try-with-resources.
- A `Cleaner` exists only as a safety net that logs leaked handles; it is not
  how resources are meant to be released.
- No libgit2 type or `MemorySegment` appears in the public API.
- Callbacks such as credentials are FFM upcall stubs. Their `Arena` stays alive
  for the whole native operation, for example the whole fetch.

## Errors

Every libgit2 call that returns `int` is checked. A negative value becomes a
`GitException` built from `git_error_last()`. libgit2 keeps its error state per
OS thread, so the binding reads `git_error_last()` immediately after the failing
downcall, with nothing that can block in between. A virtual thread therefore
cannot move to another carrier thread before the error is read. The exception
carries:

- `ErrorCode`: `NOT_FOUND`, `AMBIGUOUS`, `AUTH`, `CERTIFICATE`, `EOF`,
  `TIMEOUT`, and others
- `ErrorClass`: `NET`, `HTTP`, `SSL`, and others
- `isNetwork()` to tell transport failures from repository errors

## Thread rules

- One `Repository` per thread, for thread safety: libgit2 does not support
  using one repository handle from several threads at once. This rule is
  unrelated to error state, which is handled as described under
  [Errors](#errors).
- libgit2 is initialised lazily, once per JVM, by `Libgit2`.
