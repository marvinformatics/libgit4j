---
type: decision
title: libgit2 bugs are fixed upstream, never patched locally
updated: 2026-12-12
sources:
  - owner 2026-12-12 "Why pushing sha 256 can't be done?"
  - owner dialog 2026-12-12 "Upstream only, wait"
  - https://github.com/libgit2/libgit2/pull/7568
  - https://github.com/libgit2/libgit2/pull/7569
  - https://github.com/libgit2/libgit2/pull/7570
  - https://github.com/libgit2/libgit2/pull/7571
  - https://github.com/libgit2/libgit2/pull/7572
---

# libgit2 bugs are fixed upstream, never patched locally

## Orders

- 2026-12-12: "Why pushing sha 256 can't be done? To test if we can clone
  sha256 we need to push it too, right?"
- Dialog, 2026-12-12, told that SHA-256 push over HTTP or SSH fails only
  because libgit2's push never sends the `object-format=sha256` capability
  that git's `receive-pack` requires (`smart_protocol.c`, `gen_pktline`), and
  that the fix is small: "Upstream only, wait". The option read: "Send the
  fix to libgit2 and keep NOT_SUPPORTED until a libgit2 release includes it.
  No patch is carried. SHA-256 push stays local-only for 0.3.0."

## Decision

- libgit4j-libgit2 carries no local patches to libgit2. A libgit2 bug is
  fixed by a PR to libgit2, and libgit4j picks the fix up with the libgit2
  release that contains it
  ([libgit2 versioning](libgit2-versioning.md)).
- Until then libgit4j keeps its own answer, such as failing up front with
  `NOT_SUPPORTED`.

## How it is applied

- **SHA-256 push over HTTP or SSH** is something libgit2 doesn't do yet,
  not something it can't. `Remote.push` keeps `NOT_SUPPORTED` for it;
  local paths and `file://` work. The upstream fix is
  [libgit2#7568](https://github.com/libgit2/libgit2/pull/7568), pending: it
  sends `object-format` on push, fails early when the object formats differ,
  and adds tests. It is tested over `git://`, not HTTP or SSH.
- **`git_remote_rename`'s two bugs**
  ([#56](https://github.com/marvinformatics/libgit4j/pull/56)), both
  pending upstream:
  [libgit2#7569](https://github.com/libgit2/libgit2/pull/7569) fixes renaming
  a remote with several fetch refspecs, where only the old default refspec
  is replaced;
  [libgit2#7570](https://github.com/libgit2/libgit2/pull/7570) fixes
  `git_config_set_multivar` writing values unescaped, the root cause in
  `config_file.c` rather than in rename. libgit4j refuses both cases with
  `NOT_SUPPORTED` until a libgit2 release contains the fixes.
- **SHA-256 commit-graph files** get a header that says SHA-1, which git
  rejects. `commitGraphWriter()` refuses SHA-256 repositories with
  `NOT_SUPPORTED` ([#69](https://github.com/marvinformatics/libgit4j/pull/69))
  until a libgit2 release has the fixes, both pending upstream:
  - [libgit2#7571](https://github.com/libgit2/libgit2/pull/7571) fixes the commit-graph header's hash version, and a
    20-byte checksum buffer overflow when opening a SHA-256 commit-graph;
  - [libgit2#7572](https://github.com/libgit2/libgit2/pull/7572) fixes the SHA-256 pack index object-id stride in
    `pack.c`, which caused the `NOT_FOUND` from
    `git_commit_graph_writer_add_index_file` and also breaks
    `git_odb_foreach` on packed SHA-256 repositories. libgit4j does not wrap
    `git_odb_foreach` yet (`not-wrapped.txt`); when it does, it needs the
    same refusal for packed SHA-256 repositories until that release.
  - The multi-pack-index (`midx.c`) hard-codes hash version 1 the same way; a
    follow-up upstream PR is being prepared.
- None of these upstream PRs has had CI run yet; it probably waits for a
  maintainer's approval.
- Clone and fetch of SHA-256 need no push to test: the fixtures come from the
  git CLI and are served by `git http-backend`, end to end over HTTP
  ([both object formats](both-object-formats.md),
  [testing](../concepts/testing.md)).

See the [master plan](../plan/master-plan.md).
