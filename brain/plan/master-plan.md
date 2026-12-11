---
type: plan
title: libgit4j master plan
updated: 2026-12-11
sources:
  - owner 2026-12-11T15:32
  - owner 2026-12-11 dialog "How should the API phases be released?"
  - api/src/test/resources/not-wrapped.txt
  - https://github.com/marvinformatics/libgit4j/pulls?q=is%3Apr
---

# libgit4j master plan

libgit4j is git for Java 25 on libgit2 2.x through FFM, with SHA-1 and SHA-256
repositories. This page is the plan of features; every status links its PRs
and pages.

## Goals and principles

- **Feature complete with libgit2.** "libgit4j must be feature complete,
  covering what libgit2 offers." Bind every libgit2 symbol and wrap every
  capability; see [bind and wrap everything](../decisions/bind-and-wrap-everything.md).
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
  see [the libgit2 module](../concepts/libgit2-module.md).
- **Documented by tested examples**; see
  [docs by tested examples](../decisions/docs-by-tested-examples.md).

## Feature areas

Status: **done**, **in progress**, **planned**, **won't do**. Counts of
functions left come from `api/src/test/resources/not-wrapped.txt` (712 "not
wrapped yet" of 878 bound on 2026-12-11), which `ApiCoverageTest` keeps honest.

### Foundation

| Area | Status | Where |
|:-----|:-------|:------|
| libgit2 2.0.0-rc.1 built for six platforms, one jar | done | [#2](https://github.com/marvinformatics/libgit4j/pull/2), [libgit2 module](../concepts/libgit2-module.md) |
| Every libgit2 symbol bound, `BindingsCoverageTest` | done | [#2](https://github.com/marvinformatics/libgit4j/pull/2), [#21](https://github.com/marvinformatics/libgit4j/pull/21) |
| Native loading: cache, temp fallback, `LIBGIT4J_LIBRARY_PATH` | done | [#7](https://github.com/marvinformatics/libgit4j/pull/7), [native loading](../concepts/native-loading.md) |
| Handle ownership, `GitException` from `git_error_last()` | done | [#6](https://github.com/marvinformatics/libgit4j/pull/6), [handle ownership](../concepts/handle-ownership.md) |
| `ApiCoverageTest` and `not-wrapped.txt` | done | [#23](https://github.com/marvinformatics/libgit4j/pull/23) |
| HTTPS: OpenSSL on Linux, SecureTransport on macOS, WinHTTP on Windows | done | [#22](https://github.com/marvinformatics/libgit4j/pull/22) table, [follow the other bindings](../decisions/follow-other-bindings.md) |
| SSH through the system `ssh` (`USE_SSH=exec`) | in progress | [#22](https://github.com/marvinformatics/libgit4j/pull/22), [SSH exec](../decisions/ssh-exec.md) |
| `java.io.File` removed from api and tests | in progress | [#24](https://github.com/marvinformatics/libgit4j/pull/24), [NIO Path only](../decisions/nio-path-only.md) |

### API wrapped so far

| Area | Status | Where |
|:-----|:-------|:------|
| `Repository` init (format, bare, initial branch), open, format detection | done | [#6](https://github.com/marvinformatics/libgit4j/pull/6), [#10](https://github.com/marvinformatics/libgit4j/pull/10) |
| `CloneBuilder`: branch, revision, depth, bare; clean-up like `git clone` | done | [#6](https://github.com/marvinformatics/libgit4j/pull/6) |
| Fetch, `addRemote`, `findRemote`, `remoteAnonymous`, `pushUrl` | done | [#6](https://github.com/marvinformatics/libgit4j/pull/6), [#20](https://github.com/marvinformatics/libgit4j/pull/20), [#23](https://github.com/marvinformatics/libgit4j/pull/23) |
| Credentials (user and password), `Retryer`, `Logger`, cancel on interrupt | done | [network operations](../concepts/network-operations.md) |
| Process-wide timeouts and config search paths (`Libgit4j`) | done | [global timeouts](../decisions/global-timeouts.md), [config search path](../decisions/config-search-path.md) |
| `revParse`, `head`, `checkoutTree`, `setHeadDetached` | done | [#6](https://github.com/marvinformatics/libgit4j/pull/6) |
| `Config` get and set | done | [#6](https://github.com/marvinformatics/libgit4j/pull/6) |
| Submodules: list, init, update (shallow like git), add | done | [#9](https://github.com/marvinformatics/libgit4j/pull/9), [#11](https://github.com/marvinformatics/libgit4j/pull/11), [#13](https://github.com/marvinformatics/libgit4j/pull/13), [#20](https://github.com/marvinformatics/libgit4j/pull/20) |
| Write side: `Index`, `Signature`, `commit`, `branch`, `tag`, `reference`, `blob`, `TreeBuilder`, `push` | done | [#20](https://github.com/marvinformatics/libgit4j/pull/20) |

### API still to wrap (0.2.0)

Grouped by libgit2 area, with the functions left.

| Area | Left | Status |
|:-----|-----:|:-------|
| References, branches, reflog, refdb, transactions: list, look up, delete, rename, upstream | 77 | planned |
| Reading objects: commit, tree, blob and tag accessors, tree walks, `git_object`, `git_oid` | 124 | planned |
| Object database and packing: `git_odb`, packbuilder, indexer | 62 | planned |
| History: revwalk, graph (ahead/behind), merge base, describe | 27 | planned |
| Index details | 43 | planned |
| Config details (iterate, multivars, levels) | 39 | planned |
| Remotes: list, delete, rename, set URL, ls-remote, prune, refspecs | 44 | planned |
| Submodule details (sync, status, set URL) | 18 | planned |
| Status, diff, patch, apply, blame, pathspec | 84 | planned |
| Checkout of branches and paths, reset | 5 | planned |
| Merge, rebase, cherry-pick, revert, annotated commits | 45 | planned |
| Stash, notes, worktrees | 40 | planned |
| Attributes, ignore, filters, mailmap | 31 | planned |
| Repository details (discover, state, namespaces, hashing files) | 32 | planned |
| Credential callbacks, SSH keys, certificate checks, proxy | 12 | planned |
| Messages, email, signatures, tree builder, rev-parse, tracing, errors, options, arrays | 29 | planned |
| libgit2's deprecated aliases (`deprecated.h`, 67) | | won't do |

### Delivery

| Area | Status | Where |
|:-----|:-------|:------|
| Docs site on GitHub Pages | done | [#1](https://github.com/marvinformatics/libgit4j/pull/1), [docs site](../decisions/docs-site.md) |
| Tested examples page and "Coming from JGit" | done | [#15](https://github.com/marvinformatics/libgit4j/pull/15), [#20](https://github.com/marvinformatics/libgit4j/pull/20) |
| Docs refresh: `index.md`, `roadmap.md` and `architecture.md` still show the spike as in progress and a `libgit4j-jgit` module as planned | planned | [JGit compatibility dropped](../decisions/jgit-compat-dropped.md) |
| Aggregated Javadoc at `/libgit4j/api/` | planned | `docs/releasing.md` |
| Vanilla GitHub-hosted runners, cached JDK, wrapper and repository | done | [#16](https://github.com/marvinformatics/libgit4j/pull/16), [#18](https://github.com/marvinformatics/libgit4j/pull/18), [CI and caching](../concepts/ci-and-caching.md) |
| Publish to Maven Central through the Central Publisher API | done | [#17](https://github.com/marvinformatics/libgit4j/pull/17), [release and publish](../concepts/release-and-publish.md) |
| Publish to GitHub Packages in parallel with Central | in progress | [#19](https://github.com/marvinformatics/libgit4j/pull/19), [Central and GitHub Packages](../decisions/central-and-github-packages.md) |
| JGit drop-in replacement module | won't do | [JGit compatibility dropped](../decisions/jgit-compat-dropped.md) |

## Milestones

| Milestone | State |
|:----------|:------|
| libgit4j-libgit2 2.0.0-rc.1-1 | on Central, 2026-12-10 |
| libgit4j-libgit2 2.0.0-rc.1-2 (native loading fallback, [#7](https://github.com/marvinformatics/libgit4j/pull/7)) | on Central, 2026-12-11 |
| libgit4j-libgit2 2.0.0-rc.1-3 (SSH exec, [#22](https://github.com/marvinformatics/libgit4j/pull/22)) | open PR; Central refuses uploads until 2027-01-01 (org release size limit), so it goes to GitHub Packages first ([#19](https://github.com/marvinformatics/libgit4j/pull/19)) |
| libgit4j 0.1.0: clone-and-checkout API | done: GitHub release `v0.1.0` on 2026-12-11. Not on Central (usage limit until 2027-01-01); GitHub Packages waits on [#19](https://github.com/marvinformatics/libgit4j/pull/19) |
| libgit4j 0.2.0: the full API, every area above | in progress on `main` (`0.2.0-SNAPSHOT`); one big release, see [one big release](../decisions/one-big-release.md) |

## What libgit2 itself cannot do

Found by the tests, with libgit4j's answer:

- **No protocol v2.** libgit2 never sends `Git-Protocol`; SHA-256 is negotiated
  over protocol v0.
- **SHA-256 push over HTTP or SSH.** The smart transport never sends git's
  `object-format` capability, so `git receive-pack` refuses. `Remote.push`
  fails up front with `NOT_SUPPORTED`; local paths and `file://` work
  ([#20](https://github.com/marvinformatics/libgit4j/pull/20)).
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

JGit tasks with no libgit2 API, to confirm against the headers before 0.2.0
closes: garbage collection, `git clean`, pull as one call, submodule deinit,
archive, LFS, and serving repositories. `docs/coming-from-jgit.md` lists the
JGit tasks libgit4j does not cover yet.

### Worth reporting upstream

The owner asked whether to raise libgit2 issues upstream (dialog on PR #2).
None has been filed. Candidates: the shallow SHA-256 grafts bug, the missing
`object-format` capability in push, and the local transport ignoring the push
URL.

## Open questions

See [conflicts.md](../conflicts.md) for orders that still need the owner.

- Are the JGit examples (68 tasks) the benchmark for "feature complete"? The
  owner asked "are we now covering the 80 examples from jgit?" (2026-12-11);
  today about a dozen are covered plus the write side.
