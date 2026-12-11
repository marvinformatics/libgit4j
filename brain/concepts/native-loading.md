---
type: concept
title: Loading the native library
updated: 2026-12-11
sources:
  - https://github.com/marvinformatics/libgit4j/pull/2
  - https://github.com/marvinformatics/libgit4j/pull/6
  - https://github.com/marvinformatics/libgit4j/pull/7
  - docs/architecture.md
---

# Loading the native library

Zero-config: the caller adds `libgit4j-api` and nothing else.

## Order of lookup

1. `LIBGIT4J_LIBRARY_PATH`, the only override.
2. The user cache: `libgit4j/<os>-<arch>-<sha256>/` under `$XDG_CACHE_HOME`
   or `~/.cache`, `~/Library/Caches`, or `%LOCALAPPDATA%`. Extracted once,
   reused after checking its content. Relative or malformed overrides and a
   relative `user.home` are ignored.
3. The temporary directory, when there is no home or the cache can't be
   written (logged once per JVM):
   - Linux and macOS: a fresh owner-only directory, deleted at exit.
   - Windows: the content-keyed path under `%TEMP%`, reused only when the
     process's user owns it, because a loaded DLL can't be deleted.

A load failure names the path, suggests `LIBGIT4J_LIBRARY_PATH`, and is
rethrown with its original cause on every later call.

## Lazy init

`Native.git2()` starts libgit2 once (timeouts, CA bundle) before returning
the bindings, so any call can be the first. `FirstLibgit2CallIT` proves it.

## Cost

`Git2` is a constant with one implementation per JVM, so C2 inlines the
interface call into the jextract downcall. Only the host family's classes
load.

Related: [the libgit2 module](libgit2-module.md),
[handle ownership](handle-ownership.md).
