---
title: Introduction
nav_order: 2
---

# Introduction
{: .no_toc }

1. TOC
{:toc}

---

{: .note }
> libgit4j is in its 0.x releases on Maven Central; names may still change
> before 1.0.

## Getting started

Add the api artifact, `{{ site.group_id }}:libgit4j-api`. It depends on a
pinned `libgit4j-libgit2`, which holds libgit2 for every
[platform]({{ site.baseurl }}{% link architecture.md %}#platforms), so you add
no other dependency and need no system git or libgit2.

On first use the library for the current OS and architecture is extracted to
the user's cache directory, under `libgit4j/<os>-<arch>-<sha256>/`:
`$XDG_CACHE_HOME` or `~/.cache` on Linux, `~/Library/Caches` on macOS, and
`%LOCALAPPDATA%` (else `~/AppData/Local`) on Windows. Later runs reuse it once
its content matches. To use another libgit2 file, set the
`LIBGIT4J_LIBRARY_PATH` environment variable to its path.

FFM needs native access. On the class path, run with
`--enable-native-access=ALL-UNNAMED`; on the module path, with
`--enable-native-access=com.marvinformatics.libgit4j.libgit2,com.marvinformatics.libgit4j`.

<!-- DocsExamplesIT#cloneCommitAndPush -->
```java
Path origin = directory.resolve("origin.git");
Path work = directory.resolve("work");
GitBuilder jane = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com"));

try (Git bare = jane.clone(url, origin, new CloneOptions().bare());
    Git git = jane.clone(origin.toString(), work)) {
  Files.writeString(work.resolve("README.md"), "# Hello\n");
  git.addAll();
  System.out.println(git.commit().all().message("Add README").call());
  git.push();

  assertThat(bare.head()).isEqualTo(git.head());
}
```

## Two layers

`Git` runs git's commands on one repository, with the identity, signer,
configs and credentials given once to its `GitBuilder`:

- `add`, `rm`, `mv`, `commit`, `status`, `log`, `show` and `diff`;
- `branch`, `tag`, `checkout`, `restore` and `reset`;
- `merge`, `rebase`, `cherry-pick`, `revert` and `stash`;
- `remote`, `clone`, `fetch`, `pull`, `push` and `submodule update`, over
  HTTPS with credentials or git's credential helpers, and over SSH with the
  ssh-agent or a key, checking host keys against `~/.ssh/known_hosts`.

Each returns a result that prints as the git command line and its output; see
the [Examples]({{ site.baseurl }}{% link examples.md %}).

Under it, `git.repo()` is the `Repository`: the whole of libgit2 in the
git2-rs model below, with handles to close, one thread per repository and
in-memory indexes; see
[Going deeper]({{ site.baseurl }}{% link advanced.md %}).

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

git2-rs is a stable and widely used binding of the same C library. By following
it, libgit4j uses a proven design for ownership, errors and options instead of
making a new one. Its structure and ideas work well in Java. The names lean to
the git command line (`revParse`, `addRemote`, `CloneBuilder`), so a git2-rs
example needs translating, not copying.

Exposing raw libgit2 calls would leave users dealing with C types and native
memory. A JGit-style API would hide which libgit2 call is doing the work.
git2-rs sits in between: its names and behaviour match libgit2 one to one, and
its owned handles map to `AutoCloseable`.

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
- libgit2 starts lazily on first use; there is no init call. Every binding
  call goes through one accessor that starts libgit2 first, so no entry point
  can skip it.
- Network operations are not retried unless you set a `Retryer`, like git's
  default `http.maxRetries=0`.
- Builders have working defaults, so `new CloneBuilder().clone(url, path)`
  needs no options.
- The object format is detected when a repository is cloned or opened, never
  declared. `InitOptions.objectFormat` exists only to create a SHA-256
  repository.

## Handle ownership

- Every native handle is owned by exactly one Java object, which frees it in
  `close()`. Every handle type (`Repository`, `Remote`, `GitObject`, `Commit`,
  `Reference`, `Config`, `Index`, `TreeBuilder`, `Revwalk`, `Diff`, `Blame`) is `AutoCloseable` and is meant for
  try-with-resources: `close()` throws no checked exception, and calling it
  again does nothing. Every method that returns a handle hands it straight to
  the caller to scope, and the repository holds each child strongly until the
  caller or `Repository.close()` closes it.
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
- `isTransientNetworkFailure()` to tell failures a retry may fix from the
  rest; see [GitException]({{ site.baseurl }}{% link planned-api.md %}#gitexception)

## Thread rules

- One `Repository` per thread, for thread safety: libgit2 does not support
  using one repository handle from several threads at once. This rule is
  unrelated to error state, which is handled as described under
  [Errors](#errors).
- Every network operation (clone, fetch, push, ls-remote, submodule add and
  update), with or without `FetchOptions`, runs inside native libgit2 calls,
  and a virtual thread inside a native call pins its carrier while the call
  runs. A clone run on a virtual thread therefore holds a carrier for the
  whole transfer and checkout; with few carriers, other virtual threads stall
  meanwhile. Run these operations in a task on a platform-thread
  `ExecutorService`, and wait on its `Future` from the virtual thread. The
  task opens, uses and closes every handle it needs (`Git`, `Repository`,
  `Remote`), so no handle is shared between the two threads. Interrupting the
  virtual thread only interrupts `Future.get()`; call `future.cancel(true)`
  then, which interrupts the task's thread and cancels the operation at
  libgit2's next progress report.
- libgit2 is initialised lazily, once per JVM, on the first call that needs it.
