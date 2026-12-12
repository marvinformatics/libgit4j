---
type: decision
title: LFS is an opt-in module with a Feign client, active through ServiceLoader
updated: 2026-12-12
sources:
  - owner 2026-12-12 "What about LFS support?"
  - owner dialog 2026-12-12 "In 0.3.0, last (Recommended)"
  - owner 2026-12-12 "If you need to write a LFS client, use feign"
  - manager 2026-12-12 on #57's deprecated filter calls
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

## Decision

- **Its own module:** `libgit4j-lfs`, JPMS and package
  `com.marvinformatics.libgit4j.lfs`. Users opt in by adding it. The owner
  said "consider" a module of its own; the manager settled it as a separate
  module.
- **Feign** writes its LFS HTTP client (the batch API), as the owner asked.
  `libgit4j-api` takes no Feign dependency.
- **Public hooks in the api:** `libgit4j-api` grows a public filter hook and
  a pre-push hook for the module to build on.
- **Zero-config once present:** the module is found through `ServiceLoader`
  and is active as soon as it is on the classpath. This is the manager's
  design, not the owner's words. Under JPMS, `ServiceLoader` needs a `uses`
  clause in `libgit4j-api`'s `module-info`.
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

## Filter streaming, before 0.3.0

Manager's decision, 2026-12-12.
[#57](https://github.com/marvinformatics/libgit4j/pull/57) (filters and push
negotiation, approved, merging after rebase) uses libgit2's deprecated filter `apply` callback and
`git_buf_grow`, against the master plan's "deprecated aliases: won't do".
That is interim. Agent C's `libgit2/` bindings PR generates the 91
struct-field function types the generator skipped, `git_writestream`'s among
them. Then the filter moves to the `stream` callback, which drops the
deprecated calls and the full-file buffering that large LFS files can't
afford. The move lands before 0.3.0.

LFS was first listed as something libgit2 cannot do; that was wrong. See the
[master plan](../plan/master-plan.md) and
[feature complete](feature-complete.md).
