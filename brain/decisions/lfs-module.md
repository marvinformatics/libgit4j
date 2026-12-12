---
type: decision
title: LFS is an opt-in module with a Feign client, active through ServiceLoader
updated: 2026-12-12
sources:
  - owner 2026-12-12 "What about LFS support?"
  - owner dialog 2026-12-12 "In 0.3.0, last (Recommended)"
  - owner 2026-12-12 "If you need to write a LFS client, use feign"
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
  `com.marvinformatics.libgit4j.lfs`. Users opt in by adding it.
- **Feign** writes its LFS HTTP client (the batch API). `libgit4j-api` takes
  no Feign dependency.
- **Public hooks in the api:** `libgit4j-api` grows a public filter hook and
  a pre-push hook for the module to build on.
- **Zero-config once present:** the module is found through `ServiceLoader`
  and is active as soon as it is on the classpath.
- **How it works**, as JGit's `org.eclipse.jgit.lfs`: smudge downloads
  through the LFS batch API, clean stores the object and stages a pointer,
  and push uploads objects first. It sits on libgit2's filter API
  (`git_filter_register` and friends), already bound in libgit4j-libgit2;
  libgit2 itself has no LFS and runs no external filter commands.
- **When:** in 0.3.0, built after the other JGit-parity tasks, about 2 to 3
  PRs. 0.3.0 waits for it.

LFS was first listed as something libgit2 cannot do; that was wrong. See the
[master plan](../plan/master-plan.md) and
[feature complete](feature-complete.md).
