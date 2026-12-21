---
type: decision
title: libgit4j's GitHub repository stays SHA-1 for now
updated: 2026-12-21
sources:
  - owner 2026-12-21 "Can you make ... libgit4j sha 256"
  - owner dialog 2026-12-21 "Leave as is for now. Prefer sha256 in future new repos"
---

# libgit4j's GitHub repository stays SHA-1 for now

## Orders

- 2026-12-21: "Can you make https://github.com/marvinformatics/libgit4j sha
  256 and 256 the default for this org?"
- Dialog, 2026-12-21, told that GitHub can't convert a repository, that
  there is no org-level default, and what a move would cost: "Leave as is
  for now. Prefer sha256 in future new repos".

## Decision

libgit4j's repository on GitHub stays a SHA-1 repository for now. This is
about where libgit4j is hosted, not about the API: libgit4j keeps
supporting and testing both object formats
([both object formats](both-object-formats.md)).

## Why (the manager's findings, 2026-12-21)

- GitHub's SHA-256 repositories are in public preview since 2026-12-03.
  The hash algorithm is chosen when a repository is created and can't be
  changed afterwards; libgit4j was created as SHA-1.
- GitHub has no org-level default for it.
- Moving would mean a new repository with rewritten history: every commit
  ID changes, commit signatures and tags are redone, and the PRs, issues,
  releases, Actions history, rulesets and Pages stay behind. The brain
  cites those commit IDs and numbers throughout.
- libgit2 is a git submodule, and libgit2's repository is SHA-1; a SHA-256
  repository can't reference it
  ([the libgit2 module](../concepts/libgit2-module.md)).

## Scope

The second half of the answer is about future repositories. Those are not
libgit4j, so this brain records no rule for them
([the schema](../AGENTS.md)).

See also [project setup](project-setup.md).
