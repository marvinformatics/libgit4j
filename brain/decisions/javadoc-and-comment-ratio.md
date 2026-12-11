---
type: decision
title: Public Javadoc is required and does not count toward the comment ratio
updated: 2026-12-11
sources:
  - owner dialog 2026-12-10 on PR #6's Javadoc rule
  - https://github.com/marvinformatics/libgit4j/pull/6
---

# Public Javadoc is required and does not count toward the comment ratio

## Order

Dialog, 2026-12-10. Reviewers kept flagging the comment ratio, and PR #6
proposed: "Javadoc on the public API and one class-level Javadoc per class are
required; they don't count toward the comment-ratio rule, which covers
implementation comments." Answer: "keep the rule, but for this session let
comment ratio run wild".

## How it is applied

- The rule is in the root AGENTS.md (Code style and Code review).
- Implementation comments must never rise; the "run wild" ended with that
  session. See [conflicts.md](../conflicts.md).
