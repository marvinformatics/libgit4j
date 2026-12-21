---
type: decision
title: libgit2 bugs are fixed upstream, never patched locally
updated: 2026-12-21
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
  - owner 2026-12-16 "make sure to have build passing locally"
  - owner dialog 2026-12-21 "Raise PRs"
  - https://github.com/libgit2/libgit2/pull/7619
  - https://github.com/marvinformatics/libgit4j/pull/196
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
- Dialog, 2026-12-21, told that libgit2 2.0.0's `deprecated.h` has two
  bugs (`GIT_STATUS_OPT_NO_REFRESH` points at an undefined
  `GIT_STATUS_NO_REFRESH`, and `git_status_list_byindex` is declared but
  never implemented) and asked whether to prepare an upstream fix: "Raise
  PRs". The options offered were "Prepare a PR, show me first
  (Recommended)" and "Not now".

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
- **Green locally before every push upstream** (owner, 2026-12-16). Told
  that libgit2#7568 failed upstream CI and asked to fix it: "make sure to
  have build passing locally (to the best of you ability) before you
  push". Before any push to a libgit2 PR, the agent builds libgit2 and
  runs its tests locally on every platform and configuration it can
  reproduce (SHA-1 and SHA-256 builds included), and says in its report
  which upstream CI rows it could not reproduce.
- **The `deprecated.h` group** (owner, 2026-12-21, "Raise PRs"). The
  manager's reading: go ahead without showing a draft first, and, under
  the grouping rule above, one new libgit2 PR for the new group, not one
  per fix: [libgit2#7619](https://github.com/libgit2/libgit2/pull/7619),
  two commits.

## How it is applied

- **State on 2026-12-21.** libgit2#7568 merged upstream on 2026-12-19
  (37256d703) and is part of libgit2 v2.0.0, which libgit4j-libgit2
  `2.0.0-1` builds
  ([#196](https://github.com/marvinformatics/libgit4j/pull/196)). libgit2#7569 is
  still open and not in v2.0.0. The api moved to `2.0.0-1` in
  [#198](https://github.com/marvinformatics/libgit4j/pull/198) (4fcec2f), which
  lifted the refusals for what #7568 fixed: SHA-256 push over HTTP and SSH,
  and SHA-256 commit-graph writing. The remote rename refusals stay.
- **`deprecated.h` in libgit2 2.0.0**, both fixed in
  [libgit2#7619](https://github.com/libgit2/libgit2/pull/7619), pending:
  `GIT_STATUS_OPT_NO_REFRESH` is defined as `GIT_STATUS_NO_REFRESH`, which
  doesn't exist, so the PR maps it to `GIT_STATUS_NO_RELOAD_INDEX`; and
  `git_status_list_byindex` is declared but has no implementation, so the
  PR adds the shim. Until a libgit2 release has them, the constant is out
  of the bindings and the function is in `not-bound.txt` as declared but
  not exported; a `libgit2/` PR brings both back
  ([bind and wrap everything](bind-and-wrap-everything.md)).
- **SHA-256 push over HTTP or SSH** was something libgit2 2.0.0-rc.1
  didn't do, not something it couldn't. `Remote.push` kept `NOT_SUPPORTED`
  for it until #198. The upstream fix is the push commit of
  [libgit2#7568](https://github.com/libgit2/libgit2/pull/7568), in v2.0.0: it
  sends `object-format` on push. Upstream it is tested over `git://`;
  libgit4j's own tests push over HTTP and SSH. The early failure when the object formats differ is already on
  libgit2's main (maintainer commit 52c0c1018), so the PR dropped its own
  check and test.
- **`git_remote_rename`'s two bugs**
  ([#56](https://github.com/marvinformatics/libgit4j/pull/56)), both fixed
  in [libgit2#7569](https://github.com/libgit2/libgit2/pull/7569), pending:
  one commit fixes renaming a remote with several fetch refspecs, where only
  the old default refspec is replaced; the other fixes
  `git_config_set_multivar` writing values unescaped, the root cause in
  `config_file.c` rather than in rename. libgit4j refuses both cases with
  `NOT_SUPPORTED` until a libgit2 release contains the fixes.
- **SHA-256 commit-graph files** got a header that says SHA-1 in
  2.0.0-rc.1, which git rejects. `commitGraphWriter()` refused SHA-256
  repositories with
  `NOT_SUPPORTED` ([#69](https://github.com/marvinformatics/libgit4j/pull/69))
  until #198 put the api on a libgit2 release with the fixes, three of the
  four commits of
  [libgit2#7568](https://github.com/libgit2/libgit2/pull/7568) (commit-graph,
  pack index, multi-pack-index), in v2.0.0:
  - the commit-graph header's hash version, plus a `parent_indices` leak
    in `compute_generation_numbers` that failed libgit2's valgrind CI. The
    20-byte checksum overflow when opening a SHA-256 commit-graph is
    already fixed on libgit2's main (maintainer commit 599cf1d61) and was
    dropped from the PR;
  - the SHA-256 pack index object-id stride in `pack.c`, which caused
    the `NOT_FOUND` from `git_commit_graph_writer_add_index_file` and also
    broke `git_odb_foreach` on packed SHA-256 repositories. libgit4j does
    not wrap `git_odb_foreach` yet (`not-wrapped.txt`); when it does, on
    2.0.0, it needs no refusal for packed SHA-256 repositories.
  - the multi-pack-index (`midx.c`), which hard-coded hash version 1 the
    same way.
- Upstream CI on both PRs first showed `action_required`: GitHub holds
  workflows from a first-time contributor until a maintainer approves them.
  No maintainer was contacted. By 2026-12-16 libgit2#7568's CI had run and
  failed: the `parent_indices` leak under valgrind, and a Windows runner
  unzip problem fixed on libgit2's main (10ae9ebf2). The PR was rebased on
  main and force-pushed as be47088fd after a local run in libgit2's noble CI
  image: offline under valgrind, gitdaemon (SHA-256 push included), ssh,
  auth and fuzzers pass on the GCC and reftable rows; online and proxy tests
  could not run locally (port 80 blocked). A maintainer merged it on
  2026-12-19.
- Clone and fetch of SHA-256 need no push to test: the fixtures come from the
  git CLI and are served by `git http-backend`, end to end over HTTP
  ([both object formats](both-object-formats.md),
  [testing](../concepts/testing.md)).

See the [master plan](../plan/master-plan.md).
