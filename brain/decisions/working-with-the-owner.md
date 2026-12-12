---
type: decision
title: How sessions work with the owner on libgit4j
updated: 2026-12-12
sources:
  - owner 2026-12-10T09:30
  - owner 2026-12-10T09:48
  - owner 2026-12-10T18:45 and dialog "the whole script"
  - owner 2026-12-10T11:57
  - owner 2026-12-10T11:57 (ask in dialog)
  - owner 2026-12-10T12:37
  - owner dialog 2026-12-10 on PR #5's review
---

# How sessions work with the owner on libgit4j

## Orders

- 2026-12-10T11:57: "yes, prune as you go"
- 2026-12-10T11:57: "everytime you need me, use the answer box thing, I might
  lose questions on text"
- 2026-12-10T12:37: "keep going while I'm away, decide any questions agent
  have for me, and once I'm back ask me to double check"
- Dialog, 2026-12-10, on reviewing PR #5: security audit "quick
  (Recommended)", naming check "One per method, everything".
- 2026-12-10T09:30: "code review wise, have a strip down version of /review
  that covers the basics, and assume that as standing orders to review
  anything (record the review instruction to AGENTS.md). You always create a
  new agent to review PRs, and merge on positive review + green CI."
- 2026-12-10T09:48: "when you have a first pass on what the api should look
  like, raise a draft PR and `/review` the draft. The most important part of
  the review for me right now would be the plain text and naming review."
- 2026-12-10T18:45: "I can't understand the command you sent me", then, asked
  which one: "the whole script".

## How it is applied

- Prune a merged PR's branch and worktree right after it merges, without
  asking; never touch unmerged work or `main`.
- Every question or request to the owner goes in the answer dialog, with the
  recommended option first.
- When the owner is away, decide and keep going, then put every call to the
  owner for a double check; see
  [accepted safety defaults](accepted-safety-defaults.md).
- Naming matters: reviews check that each new method's name says what it does.
- The standing review is the basic one in the root AGENTS.md, Code review: a
  fresh agent per PR, merge on `APPROVE` and green CI. A first pass at a new
  API goes up as a draft PR, reviewed for plain text and naming first.
- Commands sent to the owner are explained in plain words, one step at a
  time, never as a dense script.
