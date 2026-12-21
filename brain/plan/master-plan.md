---
type: plan
title: libgit4j master plan
updated: 2026-12-21
sources:
  - owner 2026-12-11T15:32
  - owner 2026-12-11 dialog "How should the API phases be released?"
  - api/src/test/resources/not-wrapped.txt
  - https://github.com/marvinformatics/libgit4j/pulls?q=is%3Apr
  - https://github.com/marvinformatics/libgit4j/pull/29
  - https://github.com/marvinformatics/libgit4j/pull/31
  - owner dialog 2026-12-12 "After the next PR (Recommended)"
  - owner dialog 2026-12-12 "Full JGit parity first (Recommended)"
  - owner dialog 2026-12-12 "In 0.3.0, last (Recommended)"
  - owner 2026-12-12 "If you need to write a LFS client, use feign"
  - owner dialog 2026-12-12 "Two agents (Recommended)"
  - owner dialog 2026-12-12 "Switch to libssh2 (Recommended)"
  - owner 2026-12-12 "Are there any other choices when building libgit2"
  - owner 2026-12-12 "Keep working with snapshots"
  - owner dialog 2026-12-12 "Both as snapshots"
  - owner dialog 2026-12-12 "Add musl in 0.3.0 (Recommended)"
  - owner dialog 2026-12-12 "Keep static + auto-bump (Recommended)"
  - owner dialog 2026-12-12 "Allow Alpine for musl only (Recommended)"
  - owner 2026-12-12 "One extra agent to LFS"
  - PRs #32, #38 and #40 to #50
  - docs/coming-from-jgit.md
  - owner dialog 2026-12-11 "v0.1.0 after #15 (Recommended)"
  - owner 2026-12-10T09:15 (pasted handoff)
  - README.md
  - https://github.com/marvinformatics/libgit4j/pull/56
  - owner 2026-12-21 dialog "Commit and push (Recommended)"
  - owner 2026-12-21 dialog "Raise PRs"
  - owner 2026-12-21 "Enable auto merge+squash on 196"
  - owner 2026-12-21 dialog "I already approved the pr"
  - owner 2026-12-21 "Merge dependabot PRs"
  - owner 2026-12-21 "After 196 is published, please fix warning on photo"
  - owner 2026-12-21 dialog "Fix it, plus SHA-256"
  - owner 2026-12-21 "198 is approved"
  - owner 2026-12-21 dialog "After the fixes (Recommended)"
  - owner 2026-12-21 "Is this fixable now?"
  - owner 2026-12-21 dialog "Document it only"
  - owner 2026-12-21 "Merge 202 when ready, then release"
  - owner dialog 2026-12-21 "0.5.0-SNAPSHOT (Recommended)"
  - owner 2026-12-21 dialog "Leave as is for now. Prefer sha256 in future new repos"
  - https://github.com/marvinformatics/libgit4j/issues/192
  - https://github.com/marvinformatics/libgit4j/pull/202
  - https://github.com/marvinformatics/libgit4j/pull/196
  - https://github.com/marvinformatics/libgit4j/pull/198
  - https://github.com/marvinformatics/libgit4j/pull/199
  - https://github.com/libgit2/libgit2/pull/7619
  - owner 2026-12-21 "Brain work can go straight to main without PR or build"
  - owner dialog 2026-12-21 "Direct push, bypass rule (Recommended)"
  - owner dialog 2026-12-21 "Only allow me to bypass it"
  - https://github.com/marvinformatics/libgit4j/pull/201
---

# libgit4j master plan

libgit4j is git for Java 25 on libgit2 2.x through FFM, with SHA-1 and SHA-256
repositories. This page is the plan of features; every status links its PRs
and pages.

## Goals and principles

- **API: JGit feature parity for now.** "libgit4j for now, is good enough with
  jgit feature parity": every JGit example libgit2 can do works. Wrapping the
  rest of libgit2 is the longer-term direction, tracked by `ApiCoverageTest`.
  See [feature complete](../decisions/feature-complete.md).
- **Bindings: everything.** "`libgit4j-libgit2 2.0.0-rc.1-3` must expose
  everything libgit2 offers"; from then on no release adds a symbol that could
  have been bound before. See [bind and wrap everything](../decisions/bind-and-wrap-everything.md).
- **git2-rs-shaped core**, with thin LibGit2Sharp-style sugar only when a real
  caller needs it; see [git2-rs core](../decisions/git2-rs-core.md).
- **Zero-config.** Convention over configuration in the API, the build and CI:
  native library picked by OS and arch, lazy init, object format detected.
  See the [root AGENTS.md](../../AGENTS.md).
- **SHA-1 and SHA-256** everywhere, every test run on both; see
  [both object formats](../decisions/both-object-formats.md).
- **Follow the other bindings.** git2-rs, LibGit2Sharp, pygit2 and Rugged
  decide API shape, behaviour and libgit2 build options by consensus; see
  [follow the other bindings](../decisions/follow-other-bindings.md).
- **Six platforms**: Linux, macOS and Windows on x86_64 and aarch64, one jar;
  see [the libgit2 module](../concepts/libgit2-module.md). Eight in 0.3.0,
  with linux-musl on both architectures
  ([libgit2 build options](../decisions/libgit2-build-options.md)).
- **Documented by tested examples**; see
  [docs by tested examples](../decisions/docs-by-tested-examples.md).

## Modules

| Module | Artifact and JPMS name | Status |
|:-------|:-----------------------|:-------|
| `libgit2/` | `libgit4j-libgit2`, `com.marvinformatics.libgit4j.libgit2`: libgit2 for six platforms and the per-OS bindings | done; see [the libgit2 module](../concepts/libgit2-module.md) |
| `api/` | `libgit4j-api`, `com.marvinformatics.libgit4j`: the public API | done, with public filter and pre-push hooks for LFS ([#57](https://github.com/marvinformatics/libgit4j/pull/57)) |
| `lfs/` | `libgit4j-lfs`, `com.marvinformatics.libgit4j.lfs`: opt-in LFS | in progress for 0.3.0 (module done in #76, release wiring in #107; #99 and the follow-up open); see [LFS module](../decisions/lfs-module.md) |
| `tests/` | `libgit4j-tests`: integration tests, never published | done |

## Feature areas

Status: **done**, **in progress**, **planned**, **won't do**. Counts of
functions left come from `api/src/test/resources/not-wrapped.txt` (629 "not
wrapped yet" after #26, 605 after #49), which `ApiCoverageTest` keeps honest.
The per-area counts below are from #26.

### Foundation

| Area | Status | Where |
|:-----|:-------|:------|
| libgit2 2.0.0-rc.1 built for six platforms, one jar | done | [#2](https://github.com/marvinformatics/libgit4j/pull/2), [libgit2 module](../concepts/libgit2-module.md) |
| Move to libgit2 2.0.0 final once it is released (the handoff the owner pasted on 2026-12-10: "2.0.0-rc.1 now; move to 2.0.0 final when released") | done on 2026-12-21: [#196](https://github.com/marvinformatics/libgit4j/pull/196) (f6fde46) moved the submodule to `v2.0.0` and released libgit4j-libgit2 `2.0.0-1` to Central and GitHub Packages. The bindings follow the new headers: 45 symbols added, among them the new status API and `git_index_update_t`; see [bind and wrap everything](../decisions/bind-and-wrap-everything.md) | [libgit2 versioning](../decisions/libgit2-versioning.md), [#196](https://github.com/marvinformatics/libgit4j/pull/196) |
| Move the api to libgit4j-libgit2 `2.0.0-1` | done on 2026-12-21: the bot's [#198](https://github.com/marvinformatics/libgit4j/pull/198), merged as 4fcec2f after a coding agent made it compile and applied its review's should-fixes (owner's "Fix it, plus SHA-256", "198 is approved" and "After the fixes (Recommended)"; see [conflicts.md](../conflicts.md)). On `main` now: the checkout progress callback returns `int` and skips libgit2's planning calls, an interrupt cancels the checkout and a throwing logger stops it; `statuses()` runs on `git_status_workdir` and writes index stats best-effort; `diffIndexToWorkTree` and `diffTreeToWorkTreeWithIndex` write index stats, `diffTreeToWorkTree` never does; SHA-256 push over HTTP and SSH and SHA-256 commit-graph writing are no longer refused; the remote rename refusals stay ([libgit2#7569](https://github.com/libgit2/libgit2/pull/7569)). `git_status_get_perfdata` is listed in `not-wrapped.txt` as not wrapped yet. The PR ran only the linux-x86_64 row; `main`'s Main run covers the other platforms | [#198](https://github.com/marvinformatics/libgit4j/pull/198), [upstream fixes](../decisions/upstream-libgit2-fixes.md) |
| Security follow-up: untrusted checkout and `safe.directory` | done: a repository owned by another user fails with `OWNER` and git's `safe.directory` hint; a symlinked `.gitmodules` and local submodule URLs are refused, like git | [#9](https://github.com/marvinformatics/libgit4j/pull/9), [#11](https://github.com/marvinformatics/libgit4j/pull/11), `docs/coming-from-jgit.md` |
| Security follow-up: the sideband buffer | done ([#153](https://github.com/marvinformatics/libgit4j/pull/153), 7af2e5f), for 0.3.0 (owner's "Both security fixes, not -i (Recommended)"): `RemoteCallbacks` collected a remote's sideband line with no size limit, so a hostile server could fill memory; the line is now split at 65516 characters (the pkt-line payload limit), in one PR with the next row (manager's decision) | dialog 2026-12-11 "v0.1.0 after #15", dialog 2026-12-13 |
| Security follow-up: libgit2 removing its working directory | done ([#153](https://github.com/marvinformatics/libgit4j/pull/153), 7af2e5f), for 0.3.0 (owner's "Both security fixes, not -i (Recommended)"). A report to libgit2 is pending, sent privately by the owner ([upstream fixes](../decisions/upstream-libgit2-fixes.md)) | dialog 2026-12-11 "v0.1.0 after #15", dialog 2026-12-13 |
| An OpenRewrite pass over the code | listed as open on 2026-12-11; not started | dialog 2026-12-11 "v0.1.0 after #15" |
| Every libgit2 symbol bound, `BindingsCoverageTest` | done in rc.1-3: all 989 exported symbols bound, checked against the export table; see [the gap](../decisions/bind-and-wrap-everything.md) | [#2](https://github.com/marvinformatics/libgit4j/pull/2), [#21](https://github.com/marvinformatics/libgit4j/pull/21), [#22](https://github.com/marvinformatics/libgit4j/pull/22) |
| Native loading: cache, temp fallback, `LIBGIT4J_LIBRARY_PATH` | done | [#7](https://github.com/marvinformatics/libgit4j/pull/7), [native loading](../concepts/native-loading.md) |
| Handle ownership, `GitException` from `git_error_last()` | done | [#6](https://github.com/marvinformatics/libgit4j/pull/6), [handle ownership](../concepts/handle-ownership.md) |
| `ApiCoverageTest` and `not-wrapped.txt` | done | [#23](https://github.com/marvinformatics/libgit4j/pull/23) |
| HTTPS: OpenSSL on Linux, SecureTransport on macOS, WinHTTP on Windows | done | [#2](https://github.com/marvinformatics/libgit4j/pull/2), [follow the other bindings](../decisions/follow-other-bindings.md) |
| SSH through the system `ssh` (`USE_SSH=exec`) | done in rc.1-3; superseded by libssh2 | [#22](https://github.com/marvinformatics/libgit4j/pull/22), [SSH exec](../decisions/ssh-exec.md) |
| Review every libgit2 build option against the consensus of git2-rs, pygit2, Rugged and LibGit2Sharp (owner, 2026-12-12) | done; the changes (Negotiate on macOS, libssh2 on static OpenSSL everywhere, OpenSSL `no-autoload-config` on macOS and Windows, no DSA or SHA-1 `ssh-rsa`, strict `known_hosts`, keyboard-interactive layouts bound) go in the libssh2 PR | [libgit2 build options](../decisions/libgit2-build-options.md) |
| linux-musl on x86_64 and aarch64: two more builds in a pinned musllinux container, musl detection in the loader, a CI test row pair running the full suite in a pinned Alpine container (the owner's one exception to vanilla runners for test rows, "Allow Alpine for musl only (Recommended)"; the native build's manylinux container is an earlier exception, see [conflicts.md](../conflicts.md), and musllinux joins it under this item) | open ([#111](https://github.com/marvinformatics/libgit4j/pull/111)), agent A, at `2.0.0-rc.1-6-SNAPSHOT` | [libgit2 build options](../decisions/libgit2-build-options.md) |
| Daily bump PRs for OpenSSL and libssh2, alongside libgit2's | planned for 0.3.0, agent A, after the libssh2 PR | [libgit2 build options](../decisions/libgit2-build-options.md) |
| SSH through libssh2 on static OpenSSL on all six platforms (not WinCNG, which lacks ed25519; owner-confirmed, "OpenSSL everywhere (Recommended)"), libssh2 1.11.1 on OpenSSL 3.5.10, published as `2.0.0-rc.1-5-SNAPSHOT`, after agent C's bindings PR ([#82](https://github.com/marvinformatics/libgit4j/pull/82)) took `rc.1-4-SNAPSHOT`. `main`'s api has no working SSH until agent A's SSH key PR lands, which was accepted | done ([#96](https://github.com/marvinformatics/libgit4j/pull/96)) | [SSH through libssh2](../decisions/ssh-libssh2.md) |
| The generator PR, a `libgit2/` PR at `2.0.0-rc.1-7-SNAPSHOT`, after the musl PR at `2.0.0-rc.1-6-SNAPSHOT`, carrying #82's review fixes: `mode_t`-style platform-width parameters widened even in single-family builds; `group()` and `widest()` renamed to `widthErasedKey()` and `widenInto()`; a `Git2GeneratorTest` unit test | prepared, agent C, waits for musl | [snapshot phase](../decisions/snapshot-phase.md) |
| `java.io.File` removed from api and tests, rule in AGENTS.md | done | [#24](https://github.com/marvinformatics/libgit4j/pull/24), [NIO Path only](../decisions/nio-path-only.md) |

### API wrapped so far

| Area | Status | Where |
|:-----|:-------|:------|
| `Repository` init (format, bare, initial branch), open, format detection | done | [#6](https://github.com/marvinformatics/libgit4j/pull/6), [#10](https://github.com/marvinformatics/libgit4j/pull/10) |
| `CloneBuilder`: branch, revision, depth, bare; clean-up like `git clone` | done | [#6](https://github.com/marvinformatics/libgit4j/pull/6) |
| Fetch, `addRemote`, `findRemote`, `remoteAnonymous`, `pushUrl` | done | [#6](https://github.com/marvinformatics/libgit4j/pull/6), [#20](https://github.com/marvinformatics/libgit4j/pull/20), [#23](https://github.com/marvinformatics/libgit4j/pull/23) |
| Credentials (user and password), `Retryer`, `Logger`, cancel on interrupt | done | [network operations](../concepts/network-operations.md) |
| Process-wide timeouts and config search paths (`Libgit4j`) | done | [global timeouts](../decisions/global-timeouts.md), [config search path](../decisions/config-search-path.md) |
| Virtual threads: a libgit2 network call pins the virtual thread's carrier for the whole native call ([#192](https://github.com/marvinformatics/libgit4j/issues/192), found while moving the first consumer from JGit) | documented only, by the owner's choice on 2026-12-21 ("Document it only"): the docs and Javadoc say network operations pin the carrier, so callers run them on a platform thread; done in [#202](https://github.com/marvinformatics/libgit4j/pull/202) (97f3ed2), after four reviews, and released in 0.4.0. The api-only fix, running the native call on a small platform-thread pool when the caller is virtual, is not started and waits for the owner's word; #192 stays open | [#192](https://github.com/marvinformatics/libgit4j/issues/192), [#202](https://github.com/marvinformatics/libgit4j/pull/202), [network operations](../concepts/network-operations.md) |
| `revParse`, `head`, `checkoutTree`, `setHeadDetached` | done | [#6](https://github.com/marvinformatics/libgit4j/pull/6) |
| `Config` get and set | done | [#6](https://github.com/marvinformatics/libgit4j/pull/6) |
| Submodules: list, init, update (shallow like git), add | done | [#9](https://github.com/marvinformatics/libgit4j/pull/9), [#11](https://github.com/marvinformatics/libgit4j/pull/11), [#13](https://github.com/marvinformatics/libgit4j/pull/13), [#20](https://github.com/marvinformatics/libgit4j/pull/20) |
| Write side: `Index`, `Signature`, `commit`, `branch`, `tag`, `reference`, `blob`, `TreeBuilder`, `push` | done | [#20](https://github.com/marvinformatics/libgit4j/pull/20) |
| Read side: `Revwalk` and `findCommit` with commit fields, status, diff (tree, index, work tree, stats, text, renames), blame, describe, notes | done | [#26](https://github.com/marvinformatics/libgit4j/pull/26) |
| Push to a local push URL through a duplicate remote, so tracking refs update | done | [#26](https://github.com/marvinformatics/libgit4j/pull/26) |
| Branches and references: list, look up, rename, delete, track | done in 0.3.0 | [#40](https://github.com/marvinformatics/libgit4j/pull/40) |
| Tags: list, read, write, delete | done in 0.3.0 | [#41](https://github.com/marvinformatics/libgit4j/pull/41) |
| Checkout of HEAD or an index, reset, unstage, merge bases | done in 0.3.0 | [#42](https://github.com/marvinformatics/libgit4j/pull/42) |
| Merge in the work tree or in memory, read and resolve conflicts | done in 0.3.0 | [#43](https://github.com/marvinformatics/libgit4j/pull/43) |
| Cherry-pick and revert, in the work tree or in memory | done in 0.3.0 | [#44](https://github.com/marvinformatics/libgit4j/pull/44) |
| Rebase in the work tree or in memory; interactive rebase follows (see below) | done in 0.3.0 | [#45](https://github.com/marvinformatics/libgit4j/pull/45) |
| Stash: save, list, apply, pop, drop | done in 0.3.0; git 2.43 can't reliably stash in a SHA-256 repository, so the stash test compares with the CLI on SHA-1 only ([#159](https://github.com/marvinformatics/libgit4j/pull/159), 73e2475); a private report to git is pending ([upstream fixes](../decisions/upstream-libgit2-fixes.md)) | [#46](https://github.com/marvinformatics/libgit4j/pull/46) |
| Reflog: read and edit | done in 0.3.0 | [#47](https://github.com/marvinformatics/libgit4j/pull/47) |
| ls-remote and push options | done in 0.3.0 | [#48](https://github.com/marvinformatics/libgit4j/pull/48) |
| A credentials request with no credentials given is `AUTH` on every platform | done in 0.3.0 | [#49](https://github.com/marvinformatics/libgit4j/pull/49) |
| Only authentication failures after a refused credentials request become `AUTH`, with libgit2's error as the cause | done in 0.3.0 | [#50](https://github.com/marvinformatics/libgit4j/pull/50) |
| Commit show accessors, children and tags reached as documented compositions, commit-graph writing (SHA-256 refused) | done in 0.3.0 | [#69](https://github.com/marvinformatics/libgit4j/pull/69) |
| Remotes: list, remove, rename and re-URL, fetch with prune, pull by composition | done in 0.3.0 | [#56](https://github.com/marvinformatics/libgit4j/pull/56) |
| Trees: read and walk them, files and their modes at a commit | done in 0.3.0 | [#59](https://github.com/marvinformatics/libgit4j/pull/59) |
| Diffs hunk by hunk and line by line, blob and buffer diffs (`Patch`) | done in 0.3.0 | [#62](https://github.com/marvinformatics/libgit4j/pull/62) |
| Commit signing: `commitCreateBuffer`, `commitSigned` with `gpgsig` or `gpgsig-sha256` by object format, `extractSignature`; no keys in the library | done in 0.3.0 | [#103](https://github.com/marvinformatics/libgit4j/pull/103) |
| Apply a patch to the work tree, the index or a tree, with a check mode | done in 0.3.0 | [#101](https://github.com/marvinformatics/libgit4j/pull/101) |
| LFS: the opt-in `libgit4j-lfs` module and the api's `Extension` SPI | done in 0.3.0 | [#76](https://github.com/marvinformatics/libgit4j/pull/76) |
| Archive: tar, tgz and zip, byte for byte as git | done in 0.3.0 | [#77](https://github.com/marvinformatics/libgit4j/pull/77) |
| Archive follow-up: ZIP64 byte for byte with git, blobs over 2 GiB in chunks, `core.bigFileThreshold` streaming, `Config.getLong` | done in 0.3.0 | [#102](https://github.com/marvinformatics/libgit4j/pull/102) |
| Amend, index entries, log limited to paths (a port of git's history simplification) | done in 0.3.0 | [#95](https://github.com/marvinformatics/libgit4j/pull/95) |
| Submodule deinit and sync, pack references, `PackBuilder` | done in 0.3.0 | [#72](https://github.com/marvinformatics/libgit4j/pull/72) |
| Name-rev, a port of git 2.43's `builtin/name-rev.c`, and six follow-ups from #69 | done in 0.3.0 | [#87](https://github.com/marvinformatics/libgit4j/pull/87) |

### API still to wrap

Grouped by libgit2 area, with the functions left. "JGit tasks" names the
tasks from `docs/coming-from-jgit.md` ("Not supported yet") that need the
area; those libgit2 can do make the 0.3.0 bar
([still needed for 0.3.0](#still-needed-for-030)). The mapping is a first
cut, to refine as each area is wrapped.

| Area | Left | JGit tasks | Status |
|:-----|-----:|:-----------|:-------|
| References, branches, reflog, refdb, transactions | 77 | look up refs, list, delete and rename branches, upstream, list and delete tags, reflog | in progress (branches, tags and reflog done in #40, #41, #47; `packRefs()` done in #72) |
| Reading objects: commit, tree, blob and tag accessors, `git_object`, `git_oid` | 118 | read and walk trees, file at a commit, file modes, annotated tags, show (author, committer and parents done in #26; trees, files and modes in #59; show in #69) | in progress |
| Object database and packing: `git_odb`, packbuilder, indexer | 62 | none directly (gc is not in libgit2) | in progress (`PackBuilder` done in #72) |
| History: graph, the rest of revwalk | 6 | ahead/behind, children (log, ranges and describe done in #26; children and commit-graph writing in #69) | in progress |
| Index details | 43 | inspect or update index entries | in progress (index entries done in #95) |
| Config details (iterate, multivars, levels) | 39 | none listed | planned |
| Remotes: list, delete, rename, set URL, ls-remote, prune, refspecs | 41 | list, remove and change remotes, ls-remote, fetch with prune | in progress (ls-remote and push options done in #48; list, remove, rename, re-URL and prune in #56) |
| Submodule details (sync, status, set URL) | 18 | submodule sync | in progress (sync and deinit done in #72) |
| Patch and hunk iteration, buffer diffs, apply, pathspec | 45 | apply a patch (status, diff and blame done in #26; hunks, lines, blob and buffer diffs in #62; apply in #101) | in progress |
| Checkout of branches and paths, reset | 5 | check out a branch, discard changes, reset | done in #42 |
| Merge, rebase, cherry-pick, revert, annotated commits | 45 | merge, merge base, pull, rebase, revert, cherry-pick | done in #42 to #45, except pull and interactive rebase |
| Stash, worktrees, the rest of notes | 27 | stash (notes done in #26) | in progress (stash done in #46; stashing untracked files of some paths only is not supported) |
| Attributes, ignore, filters, mailmap | 31 | none listed | planned |
| Repository details (discover, state, namespaces, hashing files) | 32 | none listed | planned |
| Credential callbacks, SSH keys, certificate checks, proxy | 12 | SSH transport and keys | in progress (SSH keys done in #110) |
| Messages, email, signatures, tree builder, rev-parse, tracing, errors, options, arrays | 28 | signed commits, amend | in progress (amend done in #95) |
| libgit2's deprecated aliases (`deprecated.h`, 67) | | | won't do; the filter's interim use ends before 0.3.0 (see below) |

Areas with no JGit task are not needed for 0.3.0. They are the longer-term
direction and stay on the tracking list.

### Still needed for 0.3.0

The owner's "Both security fixes, not -i (Recommended)" (2026-12-13): the
sideband buffer and libgit2 removing its working directory must land
before 0.3.0 (both done in #153), beside the musl builds and the
generator PR. Interactive rebase is narrowed to what #105 merged ("Keep
#105, nothing more (Recommended)"): squash and fixup on the core API
ship in 0.3.0, with no further interactive work, `rebase -i` in the Git
facade included, until the owner says so.

Release order: every other 0.3.0 task lands first (the manager's list
on 2026-12-13: the Windows SSH cleanup, the one-fill-job caching, #177,
#172 and #176; #172 merged as 74c4494, #176 as 1f7ca72, #177 as
931d334, the one-fill-job caching, #180, as 7ecaee5 and the Windows
SSH cleanup, #173, as cf10bdf; none is left).
[#156](https://github.com/marvinformatics/libgit4j/pull/156), the 0.3.0
docs, README and site Javadoc, merged as d5dcab6 (owner's "156 before
178"); its docs job restores the Maven cache as an api job on a push
and fills it otherwise, checks out submodules only for its own fill,
and takes the assembled libgit4j-libgit2 from the run's artifact.
Then, back to back, so libgit4j-libgit2 and libgit4j 0.3.0 reach
Central together: first agent C's own PR fixing #180's cache key,
which ignored whether libgit4j-libgit2 was assembled, so after #178's
merge run the `v0.3.0` release and later offline builds would have
missed `2.0.0-rc.1-4` (found by #178's review; manager's order), done
in [#184](https://github.com/marvinformatics/libgit4j/pull/184),
merged as acdbd8c; then
[#178](https://github.com/marvinformatics/libgit4j/pull/178), the
snapshot-end PR, merged as dbffaf7, which ended the snapshot phase and
whose `main` run released libgit4j-libgit2 `2.0.0-rc.1-4` to Central,
GitHub Packages and the `libgit2-v2.0.0-rc.1-4` GitHub release, with
`compare-registries` green (owner's "Renumber to rc.1-4" and "If no
tasks left, merge 178"); that run's docs deploy failed, and #186
fixed it ([docs site](../decisions/docs-site.md)); then the owner's
"Publish 0.3.0": `v0.3.0`, tagged on 09b4f37, is released on Central
and GitHub Packages. Central's 429s stopped libgit4j-api at the probe
that asks Central whether the version exists; the owner chose "Fix
the check, then re-run (Recommended)",
[#188](https://github.com/marvinformatics/libgit4j/pull/188)
(76179d4) moved the probes to the Publisher API, and the by-hand
Release run 49196800610 published the api
([releasing](../concepts/release-and-publish.md)). Then
[#189](https://github.com/marvinformatics/libgit4j/pull/189), #188's
remaining should-fixes, merged as 01a69bd, and
[#190](https://github.com/marvinformatics/libgit4j/pull/190) moved
`main` to `0.4.0-SNAPSHOT` (owner's "0.4.0-SNAPSHOT (Recommended)"),
merged as 3816419, both with admin bypass while `main` was red (owner's
"Admin-bypass the three PRs"). The first consumer is on libgit4j 0.3.0
from Maven Central, with no gaps left. Left for a later PR, from
#189's review: `publish-to-central.sh` sets one trap that also removes
the `bundle` temp directory. The snapshot deletion is
done (owner's "Delete after v0.3.0 (Recommended)", 2026-12-13): agent
C deleted exactly libgit4j-libgit2 `2.0.0-rc.1-4-SNAPSHOT`,
`2.0.0-rc.1-5-SNAPSHOT`, `2.0.0-rc.1-7-SNAPSHOT` and
`2.0.0-rc.1-8-SNAPSHOT`, and libgit4j-api and libgit4j-lfs
`0.3.0-SNAPSHOT`, from GitHub Packages. What remains there:
libgit4j-libgit2 `2.0.0-rc.1-1` to `2.0.0-rc.1-4`, libgit4j-api 0.1.0,
0.2.0 and 0.3.0, and libgit4j-lfs 0.3.0.

"Full JGit parity first": 0.3.0 waits until every JGit task libgit2 can do
works, one PR at a time
([one big release](../decisions/one-big-release.md)). From
`docs/coming-from-jgit.md` "Not supported yet" on `main` (43a12ae), the tasks
in the manager's question that libgit2 can do:

| JGit task | Status |
|:----------|:-------|
| Read trees and walk them; file modes of tree entries | done ([#59](https://github.com/marvinformatics/libgit4j/pull/59)) |
| A file's contents at a commit | done ([#59](https://github.com/marvinformatics/libgit4j/pull/59)) |
| List the files of a commit or tag | done ([#59](https://github.com/marvinformatics/libgit4j/pull/59)) |
| List remotes, remove a remote, change its URL | done ([#56](https://github.com/marvinformatics/libgit4j/pull/56)) |
| Fetch with prune | done ([#56](https://github.com/marvinformatics/libgit4j/pull/56)) |
| Pull (fetch then merge; libgit2 has no single call) | done ([#56](https://github.com/marvinformatics/libgit4j/pull/56)) |
| Amend a commit | done ([#95](https://github.com/marvinformatics/libgit4j/pull/95)) |
| Inspect or update index entries | done ([#95](https://github.com/marvinformatics/libgit4j/pull/95)) |
| Log limited to paths, a port of git's history simplification | done ([#95](https://github.com/marvinformatics/libgit4j/pull/95)) |
| Apply a patch: `Repository.diffFromBuffer`, `apply` to the work tree, the index or both, `applyToTree`, and `ApplyOptions.check`, tested against `git apply`, `--cached`, `--index` and `--check` on SHA-1 and SHA-256; no `--reject`, `--3way` or hunk callbacks | done ([#101](https://github.com/marvinformatics/libgit4j/pull/101)) |
| Signed commits and signature verification. The signature header follows the object format, `gpgsig` or `gpgsig-sha256`, as git does; this departs from libgit2's and git2-rs's `gpgsig` default, with which a SHA-256 commit fails `git verify-commit`. No keys in the library; tests sign with ed25519 SSH keys (manager's decision) | done ([#103](https://github.com/marvinformatics/libgit4j/pull/103)): `commitCreateBuffer`, `commitSigned` and `extractSignature` |
| Diff hunks and lines, and diffs of blobs or buffers, through `Patch`; libgit2's callback-based blob and buffer diff functions are not wrapped, since `Patch` gives the same result | done ([#62](https://github.com/marvinformatics/libgit4j/pull/62)) |
| Show a commit, through new `Commit` accessors and a `git show` docs example; no `show()` method | done ([#69](https://github.com/marvinformatics/libgit4j/pull/69)) |
| Children of a commit and tags a branch reaches, as documented compositions, since libgit2 has no API for either | done ([#69](https://github.com/marvinformatics/libgit4j/pull/69)) |
| Commit-graph file writing; SHA-256 refused with `NOT_SUPPORTED` (see [below](#libgit2-behaviours-worked-around)) | done ([#69](https://github.com/marvinformatics/libgit4j/pull/69)) |
| Submodule sync; submodule deinit, built by hand to match git since libgit2 has none, refusing a submodule with an embedded `.git` directory with `NOT_SUPPORTED` even with force (manager's decision: deleting it would destroy history); update after deinit reuses `.git/modules`; public `Config.remove` and `removeMultivar` | done ([#72](https://github.com/marvinformatics/libgit4j/pull/72)) |
| `Repository.packRefs()` and a `PackBuilder`, covering `pack-refs --all` and `repack -a` without `-d`; gc goes under "Not supported" (manager's decision; see [below](#what-libgit2-itself-cannot-do)) | done ([#72](https://github.com/marvinformatics/libgit4j/pull/72)) |
| Archive (tar, tgz, zip), byte for byte as git, with attributes taken from the archived tree only; a tree with a `.`, `..` or separator-containing component is refused with `INVALID`, and a name the host can't hold gets no directory, so directory patterns don't match under it (manager's decision); an `a:b` tree is archived on every platform, where Git for Windows refuses it | done ([#77](https://github.com/marvinformatics/libgit4j/pull/77)) |
| Archive follow-up: ZIP64 byte for byte with git (git parity since 2.8), blobs over 2 GiB in chunks, `core.bigFileThreshold` streaming, `Config.getLong`, clean-up on `Error` too, `git_attr_options_init`, Windows reserved names treated as unrepresentable (manager's decision) | done ([#102](https://github.com/marvinformatics/libgit4j/pull/102)); its should-fix, that only Windows device-name errors count as unrepresentable and other IO errors fail, landed in #105 |
| Name-rev, a port of git 2.43's `builtin/name-rev.c`, checked against git across 63 objects, 9 option sets, SHA-1 and SHA-256 | done ([#87](https://github.com/marvinformatics/libgit4j/pull/87)) |
| SSH keys (from a file or memory, ssh-agent) and host-key checks through the API, on libssh2 after the libssh2 `libgit2/` PR: default keys from the agent, then ed25519, then ECDSA, never RSA automatically; an explicit RSA key works, SHA-2 only (owner's decision, "Allow explicit RSA (Recommended)"); a `Predicate<HostKey>` host-key check instead of git2-rs's status enum, since `key -> key.knownHost()` keeps libgit2's default, `|| pinned.equals(key.fingerprint())` trusts a pinned key, and the caller sees libgit2's `known_hosts` verdict; SHA-256 fingerprints only: MD5 and SHA-1 fingerprints are left out; OpenSSH has shown SHA-256 by default since 6.8, replacing MD5; `Libgit4j` home-directory methods with a `homeSearchPath()` getter returning `List<Path>`, since libgit2's home is a search path on Windows; `sshKey(username, key)` taking the URL's user when it names one (manager's decisions) | done ([#110](https://github.com/marvinformatics/libgit4j/pull/110), 43870db), agent A; its Main run turned windows-x86_64 red (SshIT's `@TempDir` cleanup failed because the test SSH server didn't wait for its `git upload-pack` processes), fixed by [#150](https://github.com/marvinformatics/libgit4j/pull/150), merged with admin bypass as 1b6cb2e; follow-up done ([#155](https://github.com/marvinformatics/libgit4j/pull/155), 4f457c2: unreadable or encrypted default keys skipped and named, an RSA key under a default name skipped, and on a URL-user mismatch the keys tried as the URL's user with the password never sent); the default-key check allow-lists what libssh2 reads ([#158](https://github.com/marvinformatics/libgit4j/pull/158), 4144f6d, with #148's should-fixes); see [SSH through libssh2](../decisions/ssh-libssh2.md) |
| Interactive rebase: squash and fixup through `git_rebase_options.commit_create_cb`; reword, edit and any other interactive work stop here until the owner says so ("Keep #105, nothing more (Recommended)", 2026-12-13, narrowing the manager's earlier plan of reword and edit through existing calls); no reorder, drop or exec (manager's decision). Exec is out, since libgit2's rebase plan only creates pick steps and runs no commands, and running arbitrary shell commands is out of scope like external diff and merge tools (manager's decision, from "Full JGit parity first"; see [one big release](../decisions/one-big-release.md)) | done ([#105](https://github.com/marvinformatics/libgit4j/pull/105), 1c59b0a): squash and fixup in the work tree and in memory; fixup keeps `#` lines, squash honours `core.commentChar`; after a squash, notes are copied to the replaced commit, a documented limitation; it also carries the archive and apply follow-ups and the GitCli test config (`maintenance.auto=false`, `gc.auto=0`) |
| Git command facade, the main public API that `docs/` presents first, over the git2-rs core, which stays reachable through the bound `Git`'s `repo()` (e.g. `git.repo().index()`); `docs/examples.md` is facade-only and a new `docs/advanced.md` covers the Repository API through `git.repo()` and its complexity (in #122); facade PR 1 adds the matching line to the root AGENTS.md API rules: `Git.local()` (pre-populated from the environment) or `Git.builder().withIdentity(...).withSigner(...).withConfigs(...)`, both a `GitBuilder` whose `open(path)` and `clone(url)` build the `AutoCloseable` repository-bound `Git` (`init(path)` as a third terminal method, `builder()` starting empty, the `Git` name, `CloneOptions` for clone and a reusable builder are the manager's choices); no-argument command methods return builders that act on `call()`, argument forms run at once; `push()`, `fetch()` and `pull()` run at once with no arguments like `addAll()` (the owner's order), advanced settings through argument forms such as `push(options)`; the manager's choices: credentials set once on `GitBuilder` (`withCredentials`) or remembered from the clone and used by every network command, held only in memory and dropped on `close()`, SSH defaults for an `open(path)` without them, with git's credential helper for HTTPS from `Git.local()`, for open and clone alike, read only from the global (including XDG), system and ProgramData levels, never local or worktree (a deliberate deviation matching the git CLI; the bindings offer it as an opt-in, as `Git.builder()` does through `withCredentialHelper()`), push to the upstream or `origin` under the same name (`push.default=simple`), and `pull()` following `pull.rebase` and `pull.ff`, else fast-forward or fail on divergent branches; each command returns its own `GitResult` record (the manager's choice) with the equivalent git command line and a broad-brush output. First batch, the manager's pick from "top 20": init, clone, add, rm, mv, commit, status, log, diff, show; branch, checkout/switch, restore, reset, tag; fetch, pull, push, merge, rebase, stash, remote; then most git commands. Which environment settings drive signing for `Git.local()` is open (owner's decision; see [Git facade](../decisions/git-facade.md)) | PR 1 done ([#116](https://github.com/marvinformatics/libgit4j/pull/116), 6a1b906); docs split done ([#122](https://github.com/marvinformatics/libgit4j/pull/122), 0c44e40; [#137](https://github.com/marvinformatics/libgit4j/pull/137), e62c1e2); credential helper done ([#139](https://github.com/marvinformatics/libgit4j/pull/139), 0ed7119), approve and reject done ([#151](https://github.com/marvinformatics/libgit4j/pull/151), b28f610), helper calls killed only when abandoned ([#177](https://github.com/marvinformatics/libgit4j/pull/177), 931d334); PR 2 done ([#141](https://github.com/marvinformatics/libgit4j/pull/141), b496b8a); `Submodule.setUrl` done ([#142](https://github.com/marvinformatics/libgit4j/pull/142), 56a785d); PR 3 done ([#147](https://github.com/marvinformatics/libgit4j/pull/147), 8ebca53; Windows fix [#152](https://github.com/marvinformatics/libgit4j/pull/152), fc97c12); `rebase -i` not planned until the owner says so; agent B. Decisions: [Git facade](../decisions/git-facade.md) |
| LFS, built last, in the opt-in `libgit4j-lfs` module with a Feign client, on public filter and pre-push hooks in the api and libgit2's filter API. About 2 to 3 PRs. Module and `Extension` SPI done ([#76](https://github.com/marvinformatics/libgit4j/pull/76)): all HTTP through Feign, uploads held in memory (owner's choice; streaming tracked upstream in [OpenFeign/feign#2734](https://github.com/OpenFeign/feign/issues/2734)), so objects over 2,147,483,639 bytes fail the push before any reference moves, with an error naming the limit and #2734; server-supplied oids and paths never trusted; no ssh `git-lfs-authenticate`, non-`basic` transfer adapters, locking or prune. Smudge downloads per file through one shared HTTP client, with no batching (libgit2 never gives the filter the operation's file set) and no client cache (manager's decision). Release wiring is done ([#107](https://github.com/marvinformatics/libgit4j/pull/107), a reusable `release-artifact.yml`; follow-up [#109](https://github.com/marvinformatics/libgit4j/pull/109), f8e2be9: a tag without a module's pom publishes nothing for it, `packages: read` dropped). The follow-up is done ([#108](https://github.com/marvinformatics/libgit4j/pull/108), 02771be): `.lfsconfig` from the index entry then `HEAD`, `href`s absolute `http(s)` and never echoed, `Extensions` through `Extension.class`'s loader, no pre-push skip so a push always walks (manager's rule). The filter stream switch is done ([#99](https://github.com/marvinformatics/libgit4j/pull/99), next row). Should-fixes and test tightening are done ([#129](https://github.com/marvinformatics/libgit4j/pull/129), bfe5dbc: `FilterRegistration`'s upcalls final, unknown streams set a filter error, `LfsIT` assertions tightened). The tiny follow-up is done too ([#132](https://github.com/marvinformatics/libgit4j/pull/132), 1d488ed: a failed stream setup no longer escapes the upcall, and the unknown-stream message is tested); see [LFS module](../decisions/lfs-module.md) | done for 0.3.0 |
| Filter moves from libgit2's deprecated `apply` callback and `git_buf_grow` ([#57](https://github.com/marvinformatics/libgit4j/pull/57), merged) to the `stream` callback, once a `libgit2/` PR generates the 91 struct-field function types the generator skipped, `git_writestream`'s among them (agent C's bindings PR, [#82](https://github.com/marvinformatics/libgit4j/pull/82), the first libgit4j-libgit2 snapshot, `2.0.0-rc.1-4-SNAPSHOT`); this ends the full-file buffering that large LFS files can't afford (manager's decision; see [LFS module](../decisions/lfs-module.md)) | done ([#99](https://github.com/marvinformatics/libgit4j/pull/99), fec2d08): filters stream through `git_writestream`, spilling to an owner-only temp file past 1 MiB; a failed write closes the next stream once and keeps the error, and nothing runs on truncated input; the bindings came from [#82](https://github.com/marvinformatics/libgit4j/pull/82) |

The rest of that list, to check against the headers: clone into memory.
Tasks libgit2 cannot do are listed under
[what libgit2 itself cannot do](#what-libgit2-itself-cannot-do).

### Delivery

| Area | Status | Where |
|:-----|:-------|:------|
| Snapshot phase: libgit4j `0.3.0-SNAPSHOT` and libgit4j-libgit2 snapshots publish to GitHub Packages only, nothing to Central, until every planned 0.3.0 example works; then both go to Central together: once no other 0.3.0 task is left, #156 (merged as d5dcab6), then agent C's fix to #180's cache key (manager's order; done in [#184](https://github.com/marvinformatics/libgit4j/pull/184), acdbd8c), then [#178](https://github.com/marvinformatics/libgit4j/pull/178), releasing libgit4j-libgit2 `2.0.0-rc.1-4`, then the owner's `v0.3.0`, back to back ("If no tasks left, merge 178", "156 before 178"). CI change by agent A, before the libssh2 PR | done ([#66](https://github.com/marvinformatics/libgit4j/pull/66), a2b990e; its proof run, [#74](https://github.com/marvinformatics/libgit4j/pull/74), passed all 27 checks); the phase ended with #178, merged as dbffaf7, whose `main` run released `2.0.0-rc.1-4`; `v0.3.0` is released, and the six snapshot versions are deleted from GitHub Packages | [snapshot phase](../decisions/snapshot-phase.md) |
| Docs site on GitHub Pages | done; after a re-run left two `github-pages` artifacts and deploy-pages refused, [#186](https://github.com/marvinformatics/libgit4j/pull/186) (09b4f37) names the artifact `github-pages-<attempt>`, and the manual `docs.yml` run deployed the rc.1-4 Javadoc (owner's "Fix PR + manual run (Recommended)") | [#1](https://github.com/marvinformatics/libgit4j/pull/1), [docs site](../decisions/docs-site.md) |
| Tested examples page and "Coming from JGit" | done | [#15](https://github.com/marvinformatics/libgit4j/pull/15), [#20](https://github.com/marvinformatics/libgit4j/pull/20) |
| Docs refresh: `index.md`, `roadmap.md` and `architecture.md` still show the spike as in progress and a `libgit4j-jgit` module as planned. `README.md` on `main` still says libgit2 ships "as per-platform native jars", "nothing is published yet", and announces the `libgit4j-jgit` module | planned | [JGit compatibility dropped](../decisions/jgit-compat-dropped.md) |
| Aggregated Javadoc at `/libgit4j/api/`, tracking `main`; each release's Javadoc stays on Central (manager's decision) | planned | `docs/releasing.md` |
| Vanilla GitHub-hosted runners, cached JDK, wrapper and repository | done | [#16](https://github.com/marvinformatics/libgit4j/pull/16), [#18](https://github.com/marvinformatics/libgit4j/pull/18), [CI and caching](../concepts/ci-and-caching.md) |
| Only `main` saves caches, one row per cache family; elsewhere each job restores main's nearest cache and fills the rest itself | done (#27; same-runner fill in #125); replaced by the one cross-OS cache in #148 (next rows) | [#27](https://github.com/marvinformatics/libgit4j/pull/27), [CI and caching](../concepts/ci-and-caching.md) |
| Automatic re-runs of macOS jobs GitHub never gives a runner (`macos-runner-retry.yml`) | done | [#27](https://github.com/marvinformatics/libgit4j/pull/27), [macOS runner capacity](../decisions/macos-runner-capacity.md) |
| PRs that change only `.md` files (not `docs/examples.md`, `docs/introduction.md` or `docs/advanced.md`, nothing under `libgit2/`; the two added pages are the manager's reading, from [#137](https://github.com/marvinformatics/libgit4j/pull/137)) run only the brain validation; `ci` still reports | done, [#52](https://github.com/marvinformatics/libgit4j/pull/52) | [light CI for docs-only PRs](../decisions/light-ci-for-docs-only.md) |
| Brain changes straight to `main`, with no PR and no build (owner, 2026-12-21: "Brain work can go straight to main without PR or build", "Direct push, bypass rule (Recommended)", "Only allow me to bypass it") | done on 2026-12-21: [#201](https://github.com/marvinformatics/libgit4j/pull/201) (51d10bc) added `.githooks/pre-push`, made `main.yml` ignore brain-only pushes and changed both AGENTS.md files; the ruleset's only bypass is now the organization admin role in `always` mode, its rules otherwise unchanged; the brain agent pushes with the hook set for that push only | [the OKF brain](../decisions/okf-brain.md), [protect main](../decisions/protect-main.md), [conflicts.md](../conflicts.md) |
| Faster build, target "2 minutes it's your goal on PRs" (owner; per PR row, excluding runner queueing, is the manager's reading): full suite on `main` only; a PR that changes nothing under `libgit2/` runs only linux-x86_64 (`ubuntu-24.04`), full suite, and a PR touching `libgit2/` runs every row with the full suite (owner's orders); while `main` is red the required `ci` check fails on every PR; only the fix PR is merged, with admin bypass (owner's "Fail, admin bypass"), through the ruleset's one bypass actor, the repository admin role in `pull_request` mode (owner's "Admin bypass, PRs only (Recommended)", 2026-12-13; [protect main](../decisions/protect-main.md)); a PR that takes the light path (only `.md` files, not `docs/examples.md`, `docs/introduction.md` or `docs/advanced.md`, nothing under `libgit2/`; [light CI for docs-only PRs](../decisions/light-ci-for-docs-only.md)) skips the gate (owner's "Except docs and brain only prs"); rows and gate applied in [#127](https://github.com/marvinformatics/libgit4j/pull/127) with the root AGENTS.md merge exception (warm cache: linux row 1:09, PR 1:38 wall clock); "red" means the latest finished Main run's tests failed (its `build / ci` check not success and a test row failed or skipped), a cancelled run passed over only when none of its test rows ran a step, not a failed deploy or publish job or a macOS row cancelled before any step ran (macOS only); a Main run in progress for the PR's base only adds a notice; an API failure or a run with no recognisable test jobs fails the gate closed; the merger checks `main`'s latest finished tests before every merge (manager's readings, refined in [#135](https://github.com/marvinformatics/libgit4j/pull/135) and [#145](https://github.com/marvinformatics/libgit4j/pull/145)); JUnit runs tests concurrently in every module, process-wide tests in small `@Isolated` classes and named locks for the filter-temp and "shout" filter cases; Maven `-T` stays off, the owner's "Keep -T off (Recommended)", since the modules form a chain and #125 measured no gain, confirmed on Maven 4.0.0-rc-7 (default and `-T 1C` equal, about 29 s locally and 59 s against 61 s on 4 CPUs, the ITs module 75 to 80% of the wall time; `-b concurrent` skips testCompile, surefire and failsafe on `clean install` while reporting BUILD SUCCESS, and installs without jars on `verify`); warm-up and build in the same runner (owner's decision, confirmed in a dialog): no warm-up jobs, each job's `setup-build` restores the cache and fills a miss, then builds with `-o`, and one cross-OS Maven repository cache saved by the first api job to finish filling it, and a per-OS jextract cache (#148); fast-import test fixtures | #125 (6759b43), #126 (71b7bb6) and [#127](https://github.com/marvinformatics/libgit4j/pull/127) (31ce2a1) done; the gate follow-up done ([#135](https://github.com/marvinformatics/libgit4j/pull/135), dbdb708); #116 and #110 merged after them; #111 is next | [full suite on main](../decisions/full-suite-on-main.md) |
| Heavy caching of Maven Central in GitHub Actions, the owner's order: "Make sure GHA in the project heavily cache central", after Central throttled #110's cache-fill step past #140's 10 retries. One cross-OS Maven repository cache keyed on the hash of every `**/pom.xml` (agent A's call), restored by every row on every OS, PRs and `main` alike, the owner's "One single cache shared by all builds based on pom.xm hash." and "One cross-OS cache (Recommended)"; no job waits on a hit, and on a miss one fill job downloads and saves while the other rows wait ("One fill job, only on a miss (Recommended)", replacing Q4's miss case and "Only `main` saves caches", the owner's informed change, and superseding Q2's "Yes, 4 rows (Recommended)"); saved and restored with `enableCrossOsArchive`, the Maven repository at a workspace-relative path because Windows' `~/.m2` is on another drive; falls back to per-family caches if the cross-OS archive doesn't work; jextract in its own small per-platform cache restored only by the libgit2 jobs ("Own per-OS cache (Recommended)"); no Google mirror after a 429 ("No"); agent A updates AGENTS.md in the implementing PR | done ([#148](https://github.com/marvinformatics/libgit4j/pull/148), dc454c0), agent A; then, after three Central 429s, one fill job on a miss, done ([#180](https://github.com/marvinformatics/libgit4j/pull/180), 7ecaee5), agent C: on a hit nothing waits; on a miss one Linux fill job downloads and saves while the other rows wait, then build offline (owner's "One fill job, only on a miss (Recommended)", replacing Q4's miss case); the wrapper's distribution shares the same cross-OS cache entry (owner's "Make sure to cache mvnw download too"); prune keeps a superseded key for a day; a manual Release run fills for itself and saves nothing. The key covers every `pom.xml`, the `.mvn` config, `mvnw`, `mvnw.cmd` and the `setup-build` action, and only the fill job saves it; since [#184](https://github.com/marvinformatics/libgit4j/pull/184) (acdbd8c) the key ends in `-assembled` when the run assembles the libgit4j-libgit2 the api depends on; jextract restored by the libgit2 jobs and, while libgit4j-libgit2 is unpublished, by the api rows too (`build.yml`); one `prune-caches` job deleting superseded Maven repository keys on `main`, the only job in `main.yml` with `actions: write`; see [CI and caching](../concepts/ci-and-caching.md) | [Maven Central cache](../decisions/maven-central-cache.md) |
| Windows SSH test cleanup: the test SSH server's repository folder stays locked after its git process has exited, so the test's cleanup fails at random and keeps `main` and PRs red. A bounded wait in `SshGitServer.close()` was proposed; the owner first chose "Investigate further first", now superseded by the 1 s sleep below. File tracing proved the cause: the server's own git process exits normally (code 0), Java is told, and the Windows kernel closes that dead process's handle on `repo.git` 47 to 77 ms later, with no other holder and no signal to Java. The owner: "Screw windows. Raise an issue, but leave as is", then "Can we just thread sleep 1 s?": [#182](https://github.com/marvinformatics/libgit4j/issues/182) records the lock and its cause, and `SshGitServer.close()` sleeps a fixed 1 s after its git processes exit, only on Windows and only when the server started a git process, the owner's own exception to "no timeout bumps, fix the mechanism", in test code only | done ([#173](https://github.com/marvinformatics/libgit4j/pull/173), cf10bdf), agent A, with the grace named as the rule's second exception in AGENTS.md; issue [#182](https://github.com/marvinformatics/libgit4j/issues/182) stays open for the real fix. On #188's merge run, `SshIT.failsWithAuthWhenTheServerAcceptsNoneOfTheKeys` on Windows x86 could not delete its temp folder `stranger`, a folder the 1 s grace does not cover (likely the client-side ssh process's key folder); the owner chose "Admin-bypass the three PRs", Windows stays as is, and this case belongs under #182 | dialogs 2026-12-13 |
| Publish to Maven Central through the Central Publisher API | done | [#17](https://github.com/marvinformatics/libgit4j/pull/17), [release and publish](../concepts/release-and-publish.md) |
| Publish to GitHub Packages in parallel with Central, every registry taking a version's files from whichever registry has it | done; first run after merge in progress | [#19](https://github.com/marvinformatics/libgit4j/pull/19), [Central and GitHub Packages](../decisions/central-and-github-packages.md) |
| Same artifacts and `.asc` signatures on every registry, checksums equal by value: sign each version once, verify across registries | done in [#31](https://github.com/marvinformatics/libgit4j/pull/31); adding the missing GitHub Packages files for rc.1-1, rc.1-2 and 0.1.0 is planned | [identical artifacts and signatures](../decisions/identical-artifacts-and-signatures.md) |
| The warm-up's go-offline warning: `go-offline-maven-plugin` 1.2.8 logs a `ClassNotFoundException` for Maven's `WagonExcluder` on Maven 4 (owner, 2026-12-21: "After 196 is published, please fix warning on photo") | done: [#199](https://github.com/marvinformatics/libgit4j/pull/199) (3990ac7), merged on a fresh-agent `APPROVE` and green CI, fills the cache with `maven-dependency-plugin` 3.11.0's `dependency:go-offline`, its version managed in the parent pom; the fill log shows no `WagonExcluder` warning | [CI and caching](../concepts/ci-and-caching.md) |
| JGit drop-in replacement module | won't do | [JGit compatibility dropped](../decisions/jgit-compat-dropped.md) |
| The remaining 0.3.0 work, about 9 to 11 PRs, by three coding agents in parallel | in progress | see below |

#### Three coding agents in parallel

Owner, 2026-12-12: "How many agents working in parallel on examples?"
Dialog, asked whether to run several agents on the remaining JGit-parity
work: "Two agents (Recommended)". The option read: "One takes groups 1, 3
and 5 (read-side: trees, files, log by path, diffs, patches). The other takes
groups 2, 4 and 6 plus the LFS hooks (remotes, pull, maintenance). Each gets
its own worktree, Maven repository and ports. Each rebases on main before
review, and I merge in order. Merge conflicts on shared files are expected
but small."

The option text was loose: diffs are in group 4. Then, 2026-12-12: "One
extra agent to LFS". The split as the manager runs it:

- **Agent A:** group 1, the snapshot-phase CI change, and SSH through
  libssh2: the `libgit2/` PR with the build-option changes
  ([#96](https://github.com/marvinformatics/libgit4j/pull/96)), then the
  key and host-key API (SSH PR 2); after it, linux-musl and the OpenSSL
  and libssh2 auto-bump.
- **Agent B:** groups 2 to 6 and interactive rebase; group 3, then group 5
  and interactive rebase, moved here from agent A (manager's decision).
  Interactive rebase stops at #105 until the owner says so.
- **Agent C:** LFS end to end: the api's filter and pre-push hooks, then the
  `libgit4j-lfs` module ([LFS module](../decisions/lfs-module.md)). The hooks
  moved here from agent B. The filter and pre-push hooks are done
  ([#57](https://github.com/marvinformatics/libgit4j/pull/57)); the skipped
  struct-field function types are bound
  ([#82](https://github.com/marvinformatics/libgit4j/pull/82)). The module
  ([#76](https://github.com/marvinformatics/libgit4j/pull/76)) is done; the
  filter's move to the `stream` callback
  ([#99](https://github.com/marvinformatics/libgit4j/pull/99)), the LFS
  follow-up ([#108](https://github.com/marvinformatics/libgit4j/pull/108))
  and the release wiring
  ([#107](https://github.com/marvinformatics/libgit4j/pull/107),
  [#109](https://github.com/marvinformatics/libgit4j/pull/109)) and the
  should-fixes ([#129](https://github.com/marvinformatics/libgit4j/pull/129),
  [#132](https://github.com/marvinformatics/libgit4j/pull/132)) are done:
  LFS for 0.3.0 is complete. Only the generator PR waits, for #111.
- **Dependabot agent** (owner, 2026-12-13: "Please get me a new agent
  reviewing and merging dependabot PRs"): a standing agent reviews
  Dependabot PRs and merges each on `APPROVE` plus green CI, as the root
  AGENTS.md's merge rules say. Bumps of the `libgit2/` images are out of
  its scope; they go into the one combined images PR at `8-SNAPSHOT`,
  [#175](https://github.com/marvinformatics/libgit4j/pull/175), merged
  as 84d74b9 (manager's reading; see
  [libgit2 versioning](../decisions/libgit2-versioning.md)).
  On 2026-12-21 the owner said "Merge dependabot PRs":
  [#197](https://github.com/marvinformatics/libgit4j/pull/197) (f271bb4) and
  [#195](https://github.com/marvinformatics/libgit4j/pull/195) (ba23f28) merged on a
  fresh-agent `APPROVE` and green CI.
  [#194](https://github.com/marvinformatics/libgit4j/pull/194) (e483338), approved
  and held by the manager because it edits the publishing workflows,
  was merged by the owner as #196's `main` run was finishing.

The groups:

1. Trees, a commit's files, file modes, a file at a commit.
2. List, remove or re-URL remotes; fetch with prune; pull.
3. Amend, index entries, log by path.
4. Diff hunks and lines, blob and buffer diffs, show an object, children of a
   commit, commit-graph file writing, tags reachable from a branch.
5. Apply a patch, signed commits.
6. Submodule deinit and sync, pack-refs and repack (gc is not supported),
   archive, name-rev.

The SSH design note asked whether a per-operation SSH identity and
`known_hosts` are worth a generated wrapper program. libgit2's `exec`
transport runs `core.sshCommand` and `GIT_SSH` without a shell, and
`GIT_SSH_COMMAND` is process-wide, so agent B judged a wrapper not worth it.
The owner then chose to switch to libssh2
([SSH through libssh2](../decisions/ssh-libssh2.md)); agent A owns that work.

Each agent has its own worktree, Maven repository and ports. Each rebases on
`main` before review, and the manager merges in order.

## Milestones

| Milestone | State |
|:----------|:------|
| libgit4j-libgit2 2.0.0-rc.1-1 | on Central only, 2026-12-10. Under the rule it needs a GitHub Packages copy (Central's exact files plus `.asc`), planned with the rc.1-2 and 0.1.0 repair |
| libgit4j-libgit2 2.0.0-rc.1-2 (native loading fallback, [#7](https://github.com/marvinformatics/libgit4j/pull/7)) | on Central, 2026-12-11. Its GitHub Packages copy has no `.asc` yet; the `.asc` files are to be added. Checksums match by value, and Central's trailing newline stays |
| libgit4j-libgit2 2.0.0-rc.1-3 (SSH exec, [#22](https://github.com/marvinformatics/libgit4j/pull/22)): exposes everything libgit2 offers, the first release that binds every exported symbol | published 2026-12-12 by Main run 48909307494 (on 71196cc, #29's merge) under the flow before #31, with the `libgit2-v2.0.0-rc.1-3` release: signed on Central, and on GitHub Packages without `.asc`. Main run 48912947131 added the `.asc` files to GitHub Packages; its compare passed and all eight files are identical on both registries |
| libgit4j 0.1.0: clone-and-checkout API | GitHub release `v0.1.0` on 2026-12-11. Only on GitHub Packages, with no `.asc`. Its `.asc` files are to be added there, and it is to be published to Central for the first time, with the same single signing |
| libgit4j 0.2.0: `main` as it stood, with the write and read sides, NIO only, and publishing | GitHub release `v0.2.0`, cut at 3b5dd1a against rc.1-2. Published to Central and GitHub Packages by release run 48912961281: all eight files byte-identical, compare passed. The first publish run failed when the package job's `wget` of `apache-maven-4.0.0-rc-7-bin.zip` failed; #31 restores the wrapper from the cache instead. See [one big release](../decisions/one-big-release.md) |
| libgit4j 0.3.0: JGit parity, interactive rebase narrowed to #105's squash and fixup on the core API (no facade `rebase -i` or other interactive work until the owner says so), both security follow-ups, against the libssh2 build of libgit4j-libgit2, released to Central as `2.0.0-rc.1-4` (owner's "Renumber to rc.1-4", a one-time exception to the build-number rule; [snapshot phase](../decisions/snapshot-phase.md); [SSH through libssh2](../decisions/ssh-libssh2.md)) | done: `v0.3.0` released on Central and GitHub Packages on 2026-12-13 (tag on 09b4f37; libgit4j-api by the by-hand Release run 49196800610 after [#188](https://github.com/marvinformatics/libgit4j/pull/188)); [#190](https://github.com/marvinformatics/libgit4j/pull/190) moved `main` to `0.4.0-SNAPSHOT` (3816419); the first consumer is on 0.3.0 from Central with no gaps left; the six snapshot versions are deleted. #40 to #49 merged. #178 merged as dbffaf7: the snapshot phase is over and libgit4j-libgit2 `2.0.0-rc.1-4` is released. Snapshots went to GitHub Packages only until every planned example worked ([snapshot phase](../decisions/snapshot-phase.md)); then `v0.3.0` and libgit4j-libgit2 `2.0.0-rc.1-4` went to Central and GitHub Packages together, signatures checked on both: once no other 0.3.0 task was left, #156 (merged as d5dcab6), then agent C's fix to #180's cache key (manager's order; done in [#184](https://github.com/marvinformatics/libgit4j/pull/184), acdbd8c), then [#178](https://github.com/marvinformatics/libgit4j/pull/178), then the owner's `v0.3.0`, back to back ([still needed for 0.3.0](#still-needed-for-030)). The 0.3.0 docs ([#156](https://github.com/marvinformatics/libgit4j/pull/156)) merged as d5dcab6, before the snapshot-end PR (owner's "156 before 178"). `main` was on `0.3.0-SNAPSHOT` ([#29](https://github.com/marvinformatics/libgit4j/pull/29)) until #190. See [one big release](../decisions/one-big-release.md) and [feature complete](../decisions/feature-complete.md) |
| libgit4j-libgit2 2.0.0-1: libgit2 2.0.0 final ([#196](https://github.com/marvinformatics/libgit4j/pull/196)) | released on 2026-12-21 by Main run 50841150371 to Central and GitHub Packages, signed once, with `compare-registries` green and the `libgit2-v2.0.0-1` release. The api moved to it with [#198](https://github.com/marvinformatics/libgit4j/pull/198) (4fcec2f), on `main` as `0.4.0-SNAPSHOT` |
| libgit4j 0.4.0: the api on libgit2 2.0.0 final (libgit4j-libgit2 `2.0.0-1`): SHA-256 push over HTTP and SSH and SHA-256 commit-graph writing, checkout cancellation and progress, status and diff refreshing index stats, pinned status defaults, the virtual-thread docs; remote rename still refused, pending [libgit2#7569](https://github.com/libgit2/libgit2/pull/7569) | done: `v0.4.0` released on 2026-12-21 on 97f3ed2 (owner's "Merge 202 when ready, then release"), libgit4j-api and libgit4j-lfs on Central and GitHub Packages, by Release run 50865680278's second attempt; see [releasing](../concepts/release-and-publish.md). `main` then moved to `0.5.0-SNAPSHOT` in [#203](https://github.com/marvinformatics/libgit4j/pull/203) (20866b8) (owner's "0.5.0-SNAPSHOT (Recommended)"), and [#204](https://github.com/marvinformatics/libgit4j/pull/204) (a735c1d) pointed the README's dependency at 0.4.0 |

## What libgit2 itself cannot do

Found by the tests, with libgit4j's answer:

- **No protocol v2.** libgit2 never sends `Git-Protocol`; SHA-256 is negotiated
  over protocol v0.
- **SHA-256 push over HTTP or SSH works since libgit2 2.0.0.**
  2.0.0-rc.1 never sent `object-format` on push (`gen_pktline` in
  `smart_protocol.c`), which `git receive-pack` requires for SHA-256;
  [libgit2#7568](https://github.com/libgit2/libgit2/pull/7568) fixed it.
  `Remote.push` refused it with `NOT_SUPPORTED`
  ([#20](https://github.com/marvinformatics/libgit4j/pull/20)) until
  [#198](https://github.com/marvinformatics/libgit4j/pull/198) moved the api to
  `2.0.0-1` and lifted the refusal, with HTTP and SSH push tests
  ([upstream fixes](../decisions/upstream-libgit2-fixes.md)).
- **Shallow fetch over the local transport** (`file://`) fails with
  `NOT_SUPPORTED`. A plain local path clone ignores the depth, as git does.
- **Shallow SHA-256 clone through `git_clone`** fails ("invalid parent OID"):
  grafts load as SHA-1 before the format switch. libgit4j probes the remote's
  format and creates the repository in it first.
- **The local transport ignores the push URL**, so libgit4j refuses a local
  push URL that differs from the URL
  ([#23](https://github.com/marvinformatics/libgit4j/pull/23)).
- **Timeouts are process-wide** (`git_libgit2_opts`); WinHTTP on Windows uses
  the system's.
- **libgit2's Windows transport follows only redirects to `https://`**; see
  [redirects](../decisions/redirects-follow-libgit2.md).
- **No ProgramData config level** in libgit2 2.0.
- **No history graph layout**, so JGit's `PlotWalk` (lanes for drawing a
  commit graph) has no counterpart; libgit4j wraps only commit-graph file
  writing, and `docs/` lists `PlotWalk` under "Not supported"
  ([#69](https://github.com/marvinformatics/libgit4j/pull/69)).
- **No garbage collection**: libgit2 can't delete loose objects, old packs or
  unreachable objects, so gc goes under "Not supported" (manager's
  decision). `Repository.packRefs()` and `PackBuilder` cover
  `git pack-refs --all` and `git repack -a` without `-d`
  ([#72](https://github.com/marvinformatics/libgit4j/pull/72)).

### libgit2 behaviours worked around

Found while wrapping the 0.3.0 areas:

- **A stash of some paths resets the whole work tree.**
  `git_stash_save_with_opts` limits only the work-tree commit to the paths,
  then force-resets every file to HEAD, so changes to other files are lost.
  libgit4j saves with `KEEP_ALL` and then resets only the given paths, as
  `git stash push -- <path>` does. libgit2 also stashes every untracked or
  ignored file whatever the paths, so paths with `includeUntracked` or
  `includeIgnored` throw `IllegalArgumentException`
  ([#46](https://github.com/marvinformatics/libgit4j/pull/46)).
- **`REMOVE_UNTRACKED` does not need `FORCE`.** `git clean` is a checkout of
  HEAD with `removeUntracked` alone; `force` would also discard changes to
  tracked files, which `git clean` never does. A `HARD` reset ignores the
  caller's strategy flags and forces
  ([#42](https://github.com/marvinformatics/libgit4j/pull/42)).
- **`git_remote_rename` has two bugs, in 2.0.0 as in 2.0.0-rc.1.** A remote with several
  fetch refspecs ends up half renamed: only the old default refspec is
  replaced.
  Config values are written back unescaped, so a backslash, quote or control
  character corrupts `.git/config`; the root cause is
  `git_config_set_multivar` in `config_file.c`, not rename. Both are fixed
  in [libgit2#7569](https://github.com/libgit2/libgit2/pull/7569), still
  open and not in v2.0.0. libgit4j
  refuses both cases with `NOT_SUPPORTED`
  ([#56](https://github.com/marvinformatics/libgit4j/pull/56)) until a
  libgit2 release contains the fixes.
- **SHA-256 commit-graph files work since libgit2 2.0.0.** 2.0.0-rc.1
  wrote them with a SHA-1 header, which git rejects. libgit4j's
  `commitGraphWriter()` refused SHA-256 repositories with
  `NOT_SUPPORTED`
  ([#69](https://github.com/marvinformatics/libgit4j/pull/69)) until
  [#198](https://github.com/marvinformatics/libgit4j/pull/198) lifted the
  refusal. The fixes are the
  SHA-256 group,
  [libgit2#7568](https://github.com/libgit2/libgit2/pull/7568): the
  header's hash version (the 20-byte checksum overflow when opening one
  was fixed separately by a maintainer, 599cf1d61);
  the SHA-256 pack index stride in `pack.c`, which also broke
  `git_odb_foreach` on packed SHA-256 repositories (libgit4j doesn't wrap it
  yet, and needs no refusal when it does, on 2.0.0); and the
  multi-pack-index (`midx.c`), which hard-coded hash version 1 too.
- **libgit2 accepts tree entry names like `..` when reading a fetched tree
  and checks them only when building one.** Archive writes through a temp
  dir, where a `..` entry passed to `Files.createDirectories` would escape
  it and Windows-invalid names throw. libgit4j refuses a tree with a `.`,
  `..` or separator-containing component with `INVALID`, and archives a
  name the host filesystem can't hold without creating a directory for it,
  so directory patterns don't match under it (manager's decision;
  [#77](https://github.com/marvinformatics/libgit4j/pull/77)).
- **libgit2 has no submodule deinit**, so libgit4j builds it by hand to
  match git. It refuses a submodule with an embedded `.git` directory with
  `NOT_SUPPORTED`, even with force, since deleting it would destroy history
  (manager's decision). Update after deinit reuses `.git/modules`
  ([#72](https://github.com/marvinformatics/libgit4j/pull/72)).
- **A rename or copy threshold of 0 means the default, 50**
  (`USE_DEFAULT` in `diff_tform.c`), so libgit4j accepts only 1 to 100
  ([#38](https://github.com/marvinformatics/libgit4j/pull/38)).
- **WinHTTP turns a 401 without credentials into `GENERIC`**, where libgit2's
  own `http.c` returns `GIT_EAUTH`. libgit4j always installs the credentials
  callback; with nothing to give it returns `GIT_PASSTHROUGH` and reports
  `AUTH`, but only when the failure is about authentication. A request that
  allows default credentials is left to libgit2: on Windows it falls back to
  the user's Windows credentials for NTLM or Negotiate, and the server may
  accept them. A 401 offering only schemes libgit2 does not know stays
  `GENERIC` on Windows
  ([#49](https://github.com/marvinformatics/libgit4j/pull/49),
  [#50](https://github.com/marvinformatics/libgit4j/pull/50)).

JGit tasks with no libgit2 API, to confirm against the headers before 0.3.0
closes: pull as one call, external diff and merge tools, and serving
repositories. Garbage collection is confirmed and listed above; archive
([#77](https://github.com/marvinformatics/libgit4j/pull/77)) and name-rev
([#87](https://github.com/marvinformatics/libgit4j/pull/87)) are built in
Java; submodule deinit is built by hand
([#72](https://github.com/marvinformatics/libgit4j/pull/72)). LFS was listed
here wrongly: libgit2 has no LFS and runs no external filter
commands, but its filter API lets libgit4j build LFS in Java, so it moved
to [still needed for 0.3.0](#still-needed-for-030).
`git clean` turned out to be a checkout with `removeUntracked` (#42).
`docs/coming-from-jgit.md` lists the JGit tasks libgit4j does not cover yet.

### Worth reporting upstream

The owner asked whether to raise libgit2 issues upstream (dialog on PR #2).
libgit2 bugs are fixed upstream and never patched locally
([upstream fixes](../decisions/upstream-libgit2-fixes.md)). Related fixes
are grouped into as few PRs as possible, one commit and test per fix,
extending an open PR rather than opening a new one. Three PRs, one merged
and two pending:

- [libgit2#7568](https://github.com/libgit2/libgit2/pull/7568), "SHA-256
  fixes", merged upstream on 2026-12-19 (37256d703) and part of v2.0.0:
  `object-format` on push (tested over `git://`, not HTTP or SSH),
  the commit-graph header with a generation-number leak fix and the pack
  index stride ([#69](https://github.com/marvinformatics/libgit4j/pull/69)),
  and the multi-pack-index header. The push format-mismatch check and the
  commit-graph checksum sizing were dropped: a maintainer committed both to
  libgit2's main.
- [libgit2#7569](https://github.com/libgit2/libgit2/pull/7569), "remote
  rename": several fetch refspecs and escaped config values
  ([#56](https://github.com/marvinformatics/libgit4j/pull/56)); two commits.
  Pending, and not in v2.0.0.
- [libgit2#7619](https://github.com/libgit2/libgit2/pull/7619), the
  `deprecated.h` group, raised on 2026-12-21 (owner's "Raise PRs"), pending;
  two commits: `GIT_STATUS_OPT_NO_REFRESH` mapped to
  `GIT_STATUS_NO_RELOAD_INDEX` instead of the undefined
  `GIT_STATUS_NO_REFRESH`, and the missing `git_status_list_byindex` shim.

#7570, #7571 and #7572 are closed into the first two. Upstream CI first
showed `action_required` on both: GitHub holds a first-time contributor's
workflows until a maintainer approves them. No maintainer was contacted
([upstream fixes](../decisions/upstream-libgit2-fixes.md)).

Other candidates: the shallow SHA-256 grafts bug and the local transport
ignoring the push URL.

## Open questions

See [conflicts.md](../conflicts.md) for orders that still need the owner.

Closed on 2026-12-21: the version `main` moves to after 0.4.0. The owner
chose "0.5.0-SNAPSHOT (Recommended)", the next minor as after 0.3.0;
done in [#203](https://github.com/marvinformatics/libgit4j/pull/203) (20866b8).

Closed on 2026-12-21: libgit4j's GitHub repository stays SHA-1 for now
([the decision](../decisions/github-repository-stays-sha1.md)).

Open: which environment settings drive signing for `Git.local()`; the
owner has not answered ([Git facade](../decisions/git-facade.md)).

Open, for the owner: Central's monthly publishing limits. Agent C
found that Central enforces them per calendar month since 2026-10-01.
The public page gives no numbers; its guide is the 90th percentile,
about 7 releases, 78 MB and 1,167 files a month. December up to
2026-12-14: about 8 published releases and about 135 MB, mostly the
libgit2 jars; libgit4j-libgit2 `2.0.0-1` and libgit4j 0.4.0 came on top
on 2026-12-21, their sizes not counted here.
Going over starts a 30-day grace period. The real limits are only in
the owner's Usage Center; the owner is told to check it and request
an exemption if needed. No decision yet
([releasing](../concepts/release-and-publish.md)).

Closed on 2026-12-12: how CI handles Maven Central throttling a runner
past #140's 10 retries. The owner chose no Google mirror, and on
2026-12-13 one cross-OS cache keyed on the `pom.xml` hash plus a per-OS
jextract cache ([Maven Central cache](../decisions/maven-central-cache.md)).

Closed on 2026-12-12: SSH keys through the API. libgit2's `exec` SSH can't
take a per-repository identity, and `exec` went against the four-bindings
consensus. The owner chose "Switch to libssh2 (Recommended)"; see
[SSH through libssh2](../decisions/ssh-libssh2.md).

Closed on 2026-12-11: the JGit examples (68 tasks) are the bar for the API;
see [feature complete](../decisions/feature-complete.md). About a dozen were
covered at that point, plus the write side.
