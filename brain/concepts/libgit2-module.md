---
type: concept
title: The libgit2 module (libgit4j-libgit2)
updated: 2026-12-21
sources:
  - https://github.com/marvinformatics/libgit4j/pull/2
  - https://github.com/marvinformatics/libgit4j/pull/21
  - https://github.com/marvinformatics/libgit4j/pull/22
  - docs/architecture.md
  - docs/building.md
  - https://github.com/marvinformatics/libgit4j/pull/196
---

# The libgit2 module (libgit4j-libgit2)

## What it holds

One jar, JPMS `com.marvinformatics.libgit4j.libgit2`:

- libgit2, from a git submodule pinned at a release tag (now `v2.0.0`, since #196),
  built for linux, macos and windows on x86_64 and aarch64;
- the jextract bindings of each OS family (`internal.ffi.linux`, `.macos`,
  `.windows`), because jextract's output differs per OS;
- the generated OS-neutral `Git2` interface, `Git2Callbacks`, and one
  `Git2Impl` per family, made by `libgit2/src/build/Git2Generator.java`;
- `Git2Loader.git2()`, the only way into libgit2; see
  [native loading](native-loading.md).

`internal.ffi` is exported only to the api module.

## Build options

- zlib and PCRE static; SHA-256 on; no tests or CLI.
- HTTPS: OpenSSL 3.5 static on Linux (with `OPENSSL-LICENSE.txt`),
  SecureTransport on macOS, WinHTTP on Windows.
- NTLM on, Negotiate off.
- SSH: off in rc.1-2; `exec` in rc.1-3 ([SSH exec](../decisions/ssh-exec.md)).
- Linux builds in a pinned manylinux_2_28 image (glibc 2.28).
- macOS targets macOS 11.0 (`CMAKE_OSX_DEPLOYMENT_TARGET=11.0`), and the build
  fails unless the dylib says `minos 11.0`, whatever macOS the runner has.

These follow the other bindings; see
[follow the other bindings](../decisions/follow-other-bindings.md).

## Coverage tests (with `-Plibgit2`, on all six runners)

- `BindingsCoverageTest`: every header symbol, and every `git_` symbol in the
  loaded library's export table, is in `includes.txt` or `not-bound.txt`.
  jextract reads `libgit2/src/jextract/libgit2.h`, which includes `git2.h` and
  every `git2/sys/*.h` header.
- `BindingsParityTest`: every family binds the same symbols, and `Git2` maps
  them all.
- `BindingsLoadTest`: the host family loads and every bound function resolves.

Before rc.1-3 the `git2/sys/*.h` headers were never scanned; #22 closed that
gap, see [bind and wrap everything](../decisions/bind-and-wrap-everything.md).

On a new libgit2 version an agent reviews new and changed headers and binds
what is missing before the bump merges; see
[bind and wrap everything](../decisions/bind-and-wrap-everything.md).

## Versions

`<libgit2.version>-<libgit2.build>`, its own release cycle; see
[libgit2 versioning](../decisions/libgit2-versioning.md),
[build libgit2 once](../decisions/build-libgit2-once.md) and
[release and publish](release-and-publish.md). The rules are in the root
AGENTS.md, Modules.
