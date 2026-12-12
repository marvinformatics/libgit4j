---
type: decision
title: LFS is an opt-in module with a Feign client, active through ServiceLoader
updated: 2026-12-12
sources:
  - owner 2026-12-12 "What about LFS support?"
  - owner dialog 2026-12-12 "In 0.3.0, last (Recommended)"
  - owner 2026-12-12 "If you need to write a LFS client, use feign"
  - manager 2026-12-12 on #57's deprecated filter calls
  - owner dialog 2026-12-12 "Feign only, raise issue with feign project"
  - https://github.com/marvinformatics/libgit4j/pull/76
  - manager 2026-12-12 on #76's review (oid trust, extension start)
  - https://github.com/marvinformatics/libgit4j/pull/78
  - https://github.com/marvinformatics/libgit4j/pull/57
  - https://github.com/OpenFeign/feign/issues/2734
  - manager 2026-12-12 on #76's re-review
  - https://github.com/marvinformatics/libgit4j/pull/88
  - manager 2026-12-12 on #76's round-4 review
  - https://github.com/marvinformatics/libgit4j/pull/99
  - manager 2026-12-12 on #76's round-5 review
---

# LFS is an opt-in module with a Feign client, active through ServiceLoader

## Orders

- 2026-12-12: "What about LFS support?"
- Dialog, 2026-12-12, told that libgit2 has no LFS but its bound filter API
  lets libgit4j build LFS in Java: "In 0.3.0, last (Recommended)". The
  option read: "It counts as JGit parity, since JGit has LFS. It's built
  after the other parity groups, so the everyday tasks land first, and 0.3.0
  waits for it."
- 2026-12-12: "If you need to write a LFS client, use feign and consider
  doing LFS on its own module, so opt in".
- Dialog, 2026-12-12, told that Feign sends a request body as one byte
  array, so every LFS upload is read whole into memory and objects over
  2 GiB can't be pushed (downloads already stream), and asked how uploads
  should work. Options: "Feign + JDK upload (Recommended)" (Feign for the
  batch API, only the upload PUT through the JDK HttpClient, streaming) and
  "Feign only, keep limit". Answer: "Feign only, raise issue with feign
  project to supported streaming for large files".

## Decision

- **Its own module:** `libgit4j-lfs`, JPMS and package
  `com.marvinformatics.libgit4j.lfs`. Users opt in by adding it. The owner
  said "consider" a module of its own; the manager settled it as a separate
  module.
- **Feign** carries all LFS HTTP, as the owner asked: the batch API,
  downloads and uploads. `libgit4j-api` takes no Feign dependency.
- **Uploads are held in memory**, since Feign sends a request body as one
  byte array; downloads stream. The owner chose this over sending uploads
  through the JDK HttpClient. Streaming is tracked upstream in
  [OpenFeign/feign#2734](https://github.com/OpenFeign/feign/issues/2734)
  (with [feign#220](https://github.com/OpenFeign/feign/issues/220)); Feign
  PRs #3360 and #3396 in 14.x make `Request.Body` streaming-ready.
  `docs/lfs.md` and the over-limit error link #2734.
- **Upload size limit** (the manager's addition): #76 checks the size, so an
  object over 2,147,483,639 bytes fails the push before any reference moves,
  with an error naming the object, its size, the limit and #2734. The limit
  is documented in `docs/lfs.md`.
- **Public hooks in the api:** `libgit4j-api` has a public filter hook and
  a pre-push hook for the module to build on
  ([#57](https://github.com/marvinformatics/libgit4j/pull/57)).
- **Zero-config once present:** the module is found through `ServiceLoader`
  and is active as soon as it is on the classpath. This is the manager's
  design, not the owner's words. Under JPMS, `ServiceLoader` needs a `uses`
  clause in `libgit4j-api`'s `module-info`.
- **Never trust server-supplied oids or paths** (manager's rule, from #76's
  review). A hostile LFS server's batch response could name any local path
  as an oid and get that file uploaded. The module acts only on the
  (oid, size) pairs it requested, and validates every oid as 64 hex
  characters.
- **Extensions start fail-closed** (manager's decision): if an extension
  fails to start, calls fail rather than run without LFS and commit files
  raw. `start()` never runs under the class lock, and the first failure is
  recorded and rethrown, not retried on every call.
- **The other bindings agree:** git2-rs, LibGit2Sharp, pygit2 and Rugged ship
  no LFS in their core, and LibGit2Sharp users plug LFS in through its filter
  API. That supports an opt-in module on a filter hook
  ([follow the other bindings](follow-other-bindings.md)).
- **How it works**, as JGit's `org.eclipse.jgit.lfs`: smudge downloads
  through the LFS batch API, clean stores the object and stages a pointer,
  and push uploads objects first. It sits on libgit2's filter API
  (`git_filter_register` and friends), already bound in libgit4j-libgit2;
  libgit2 itself has no LFS and runs no external filter commands.
- **When:** in 0.3.0, built after the other JGit-parity tasks, about 2 to 3
  PRs. 0.3.0 waits for it.

## What #76 built

[#76](https://github.com/marvinformatics/libgit4j/pull/76), LFS PR 2, the
LFS module and the api's `Extension` SPI, merged as 9688938 after five
review rounds. Its reviewed safeguards:

- the oid trust fix, the extension start rules and the size check above:
  `LocalStore` rejects anything but 64 lowercase hex, only batch answers
  matching the requested oid and size are acted on, an IT covers a hostile
  path, and the first extension failure is cached and rethrown without the
  class lock;
- uploads with no 60 s total timeout (batch, verify and download keep
  60 s), the store in the common dir (`.git/lfs/objects`), batch requests in
  chunks of 100, and `PushContext.credentialsFor`'s Javadoc matching its
  behaviour, each with its ITs;
- a pointer whose size overflows `Long` (19 digits) is treated as a
  non-pointer, as git-lfs does.

It built:

- the opt-in `libgit4j-lfs` module: Feign 13.19 on the JDK HttpClient,
  Gson 2.15.0, extensions found through `ServiceLoader`;
- a public `Extension` API with `beforePush`;
- credentials scoped to the operation and handed only to same-origin URLs;
- git-lfs endpoint discovery;
- pre-push offers only objects the remote lacks: the remote tips' trees and
  blobs are marked as seen, as `git rev-list --objects new ^old` does;
- not supported: ssh `git-lfs-authenticate`, transfer adapters other than
  `basic`, locking, prune.

## Status

LFS for 0.3.0 is complete.

## Follow-ups done

- **The tiny follow-up**,
  [#132](https://github.com/marvinformatics/libgit4j/pull/132), merged as
  1d488ed: a failed stream setup no longer escapes the upcall, and the
  unknown-stream message is tested.
- **Should-fixes and test tightening**,
  [#129](https://github.com/marvinformatics/libgit4j/pull/129), merged as
  bfe5dbc: `FilterRegistration`'s upcalls are final, an unknown stream
  sets a filter error, and the `LfsIT` assertions are tightened.

- **The LFS follow-up**,
  [#108](https://github.com/marvinformatics/libgit4j/pull/108), merged as
  02771be:
  - `.lfsconfig` is read from the index entry, then from `HEAD`;
  - `href`s must be absolute `http(s)` URLs and are never echoed in
    errors;
  - `Extensions` loads through `Extension.class`'s class loader;
  - the pre-push skip is dropped, so a push always walks (manager's rule:
    if a correct skip isn't modest, always walk);
  - smudge stays per file through one shared client.
- **Release wiring** for `libgit4j-lfs`:
  [#107](https://github.com/marvinformatics/libgit4j/pull/107), merged as
  cff189b, joins lfs to the snapshot deploy and the release through a
  reusable `release-artifact.yml`. Its follow-up,
  [#109](https://github.com/marvinformatics/libgit4j/pull/109), merged as
  f8e2be9: a tag without a module's pom publishes nothing for that
  artifact, the `packages: read` permission is dropped, and the docs are
  updated.

## Smudge downloads one file at a time

Manager's decision, revising its earlier plan to batch downloads. Smudge
downloads one file at a time through one shared HTTP client: every
`LfsClient` uses the same static Feign `Http2Client`, one JDK `HttpClient`
with its connections reused. There is no client cache: it would save only
building the Feign proxy, and it would need credentials on every call and
an end-of-operation point that libgit2 doesn't give a filter. No batched
downloads either:

- libgit2 runs the filter one file at a time and never gives it the
  operation's file set;
- git-lfs batches only through the filter-process delay capability, which
  libgit2 lacks;
- JGit also downloads per object;
- guessing the set would download files the checkout doesn't need.

## Filter streaming

Manager's decision, 2026-12-12.
[#57](https://github.com/marvinformatics/libgit4j/pull/57) (filters and push
negotiation, merged) uses libgit2's deprecated
filter `apply` callback and `git_buf_grow`, against the master plan's
"deprecated aliases: won't do".
That is interim. Agent C's `libgit2/` bindings PR,
[#82](https://github.com/marvinformatics/libgit4j/pull/82), merged, generated the 91
struct-field function types the generator skipped, `git_writestream`'s among
them. The filter then moved to the `stream` callback, which drops the
deprecated calls and the full-file buffering that large LFS files can't
afford. Done in [#99](https://github.com/marvinformatics/libgit4j/pull/99),
merged as fec2d08: filters stream through `git_writestream`, input spills
to an owner-only temp file past 1 MiB, output goes out in 64 KiB chunks, a
failed write closes the next stream once and keeps the error, nothing runs
on truncated input, the deprecated `apply` callback and `git_buf_grow` are
gone, and the public API is unchanged.

LFS was first listed as something libgit2 cannot do; that was wrong. See the
[master plan](../plan/master-plan.md) and
[feature complete](feature-complete.md).
