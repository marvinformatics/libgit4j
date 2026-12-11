---
type: decision
title: One jar with libgit2 for six platforms and per-OS bindings
updated: 2026-12-11
sources:
  - owner 2026-12-10T09:34
  - owner dialog 2026-12-10 on size_t
  - owner 2026-12-10T11:47
  - owner dialog 2026-12-11 on how libgit2 gets into Java
  - https://github.com/marvinformatics/libgit4j/pull/2
---

# One jar with libgit2 for six platforms and per-OS bindings

## Orders

- 2026-12-10T09:34: "have one module just for the jextract-maven-plugin code
  generation"
- Dialog, 2026-12-10, on jextract writing C's `size_t` as `long` on Linux and
  macOS but `long long` on Windows: first "why is this happening?
  inconsistency on the libgit2 sources? Should we raise an issue to the
  upstream project?", then "Per-OS bindings".
- 2026-12-10T11:47: "25MB is fine, go ahead with merge pr-2"
- Dialog, 2026-12-11, asked whether `libgit2/` met the jextract-module ask:
  "I don't care that much how libgit2 ends inside java. As long it does, and
  it's a reproducible process, I'm happy"

## Principle

A reproducible process is what matters; the mechanism is free. The
jextract-module ask is satisfied.

## How it is applied

- `libgit2/` (`libgit4j-libgit2`) is the module that generates the bindings:
  jextract runs on each OS family, `Git2Generator` checks they agree and
  generates the OS-neutral `Git2`. jextract is a pinned download, not a Maven
  plugin. The same module also carries the native libraries.
- One jar, no classifiers, about 20 to 25 MB.
- The `size_t` difference is jextract's, not libgit2's, so there is nothing to
  report upstream for it.

See [the libgit2 module](../concepts/libgit2-module.md).
