---
type: decision
title: libgit2 bugs are fixed upstream, never patched locally
updated: 2026-12-13
sources:
  - owner 2026-12-12 "Why pushing sha 256 can't be done?"
  - owner dialog 2026-12-12 "Upstream only, wait"
  - owner 2026-12-12 "Five 5 prs on libgit2.... Damn"
  - owner dialogs 2026-12-12 "Can we group them?" and "Two PRs, go"
  - https://github.com/libgit2/libgit2/pull/7568
  - https://github.com/libgit2/libgit2/pull/7569
  - https://github.com/libgit2/libgit2/pull/7570 (closed into 7569)
  - https://github.com/libgit2/libgit2/pull/7571 (closed into 7568)
  - https://github.com/libgit2/libgit2/pull/7572 (closed into 7568)
  - owner dialog 2026-12-13 "You send it privately (Recommended)"
  - owner dialog 2026-12-13 "You report it privately (Recommended)"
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
- 2026-12-12: "Five 5 prs on libgit2.... Damn"
- Dialog, 2026-12-12, told that five libgit2 PRs (#7568 to #7572) were open
  from the owner's account, none reviewed, with a sixth being prepared, and
  asked how to pace further upstream work: "Can we group them?"
- Dialog, 2026-12-12, asked to close all five and open two grouped PRs,
  "SHA-256 fixes" (four commits) and "remote rename fixes" (two commits):
  "Two PRs, go. Prefer that you rename/update one of the existing pr, less
  pressure in the maintainers on the other side".

## Decision

- libgit4j-libgit2 carries no local patches to libgit2. A libgit2 bug is
  fixed by a PR to libgit2, and libgit4j picks the fix up with the libgit2
  release that contains it
  ([libgit2 versioning](libgit2-versioning.md)).
- Until then libgit4j keeps its own answer, such as failing up front with
  `NOT_SUPPORTED`.
- Related upstream fixes are grouped into as few libgit2 PRs as possible,
  with one commit and one test per fix. A new fix extends an existing open
  PR of its group rather than opening a new one, to spare the maintainers.
- Applied, 2026-12-12 (manager's grouping, carrying out "Two PRs, go"):
  libgit2#7568 becomes the SHA-256 group (push `object-format`,
  commit-graph header and checksum, pack index stride, multi-pack-index
  header); libgit2#7569 becomes the remote rename group (several fetch
  refspecs, multivar escaping); #7570, #7571 and #7572 are closed with a
  comment pointing at their group. Done, confirmed by the manager:
  libgit2#7568 is "SHA-256 fixes: push object-format, commit-graph, pack
  index and multi-pack-index" (four commits), and libgit2#7569 is "remote
  rename: several fetch refspecs and escaped config values" (two commits).
- **Security reports go privately** (owner, 2026-12-13). Asked whether a
  security report on libgit2 2.0.0-rc.1, which libgit4j works around in
  [#153](https://github.com/marvinformatics/libgit4j/pull/153), should be
  sent through libgit2's private security channel: "You send it privately
  (Recommended)". The owner reads the draft and sends it under their own
  name; agents send nothing. The report is pending. The brain keeps the
  mechanism out until the report is public.
- **The same for git** (owner, 2026-12-13). git 2.43 can't reliably
  stash in a SHA-256 repository; a private report to git is pending.
  Asked whether git should be told: "You report it privately
  (Recommended)": it goes to git's private security list under the
  owner's name, an agent drafts the text into a local file outside
  every repository, agents send nothing, and the public docs stay vague
  until it's fixed.

## How it is applied

- **SHA-256 push over HTTP or SSH** is something libgit2 doesn't do yet,
  not something it can't. `Remote.push` keeps `NOT_SUPPORTED` for it;
  local paths and `file://` work. The upstream fix is the push commit of
  [libgit2#7568](https://github.com/libgit2/libgit2/pull/7568), pending: it
  sends `object-format` on push, fails early when the object formats differ,
  and adds tests. It is tested over `git://`, not HTTP or SSH.
- **`git_remote_rename`'s two bugs**
  ([#56](https://github.com/marvinformatics/libgit4j/pull/56)), both fixed
  in [libgit2#7569](https://github.com/libgit2/libgit2/pull/7569), pending:
  one commit fixes renaming a remote with several fetch refspecs, where only
  the old default refspec is replaced; the other fixes
  `git_config_set_multivar` writing values unescaped, the root cause in
  `config_file.c` rather than in rename. libgit4j refuses both cases with
  `NOT_SUPPORTED` until a libgit2 release contains the fixes.
- **SHA-256 commit-graph files** get a header that says SHA-1, which git
  rejects. `commitGraphWriter()` refuses SHA-256 repositories with
  `NOT_SUPPORTED` ([#69](https://github.com/marvinformatics/libgit4j/pull/69))
  until a libgit2 release has the fixes, three of the four commits of
  [libgit2#7568](https://github.com/libgit2/libgit2/pull/7568) (commit-graph,
  pack index, multi-pack-index), pending:
  - the commit-graph header's hash version, and a 20-byte checksum buffer
    overflow when opening a SHA-256 commit-graph;
  - the SHA-256 pack index object-id stride in `pack.c`, which caused
    the `NOT_FOUND` from `git_commit_graph_writer_add_index_file` and also
    breaks `git_odb_foreach` on packed SHA-256 repositories. libgit4j does
    not wrap `git_odb_foreach` yet (`not-wrapped.txt`); when it does, it
    needs the same refusal for packed SHA-256 repositories until that
    release.
  - the multi-pack-index (`midx.c`), which hard-coded hash version 1 the
    same way.
- Upstream CI on both PRs shows `action_required`: GitHub holds workflows
  from a first-time contributor until a maintainer approves them. No
  maintainer was contacted.
- Clone and fetch of SHA-256 need no push to test: the fixtures come from the
  git CLI and are served by `git http-backend`, end to end over HTTP
  ([both object formats](both-object-formats.md),
  [testing](../concepts/testing.md)).

See the [master plan](../plan/master-plan.md).
