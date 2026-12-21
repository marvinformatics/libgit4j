---
type: decision
title: libgit4j keeps an OKF brain, updated by a dedicated agent
updated: 2026-12-21
sources:
  - owner 2026-12-11 (brain request)
  - owner dialog 2026-12-11 "Keep it as it is"
  - owner dialog 2026-12-12 "Keep it through me"
  - owner 2026-12-21 "Brain work can go straight to main without PR or build"
  - owner dialog 2026-12-21 "Direct push, bypass rule (Recommended)"
  - owner dialog 2026-12-21 "Only allow me to bypass it"
  - https://github.com/marvinformatics/libgit4j/pull/201
---

# libgit4j keeps an OKF brain, updated by a dedicated agent

## Orders

2026-12-11: "I want you to take all inputs I ever have you related to
libgit4j and dispatch to a new agent to build an okf for this project. Okf
should live in a folder ang go to git with sources. Update agent.md to
instruct Claude about the presence of okf brain. Please instructs that every
new session/agent must read brain. And every session need to launch a
dedicated agent that updates the brain based on user inputs. It's important
that brain has a master plan of features for libgit4j. And I should get called
out on conflicting marching orders."

"make sure the dedicated agent running along side this session for the brain
do not learn about other projects that benefit from libgit4j ..., it should
focus on libgit4j only"

The owner also said this brain is independent of any other knowledge base.

2026-12-12: "Have agents talked with brain agent and asked for changes?"
Dialog, told that coding agents A, B and C don't message the brain agent and
the manager relays what they find, asked whether they should talk to it
directly: "Keep it through me". The option read: "As now: I relay what's
worth recording. Fewer messages and one gatekeeper, but things can slip if I
miss them."

2026-12-21: "Brain work can go straight to main without PR or build".
Dialog, told that this conflicts with AGENTS.md and the ruleset, asked how
brain changes should land: "Direct push, bypass rule (Recommended)". Then,
asked whether to add a server-side guard: "Only allow me to bypass it".
The full quotes are in [conflicts.md](../conflicts.md).

## What it means

- `brain/` at the repo root, committed. Since
  [#201](https://github.com/marvinformatics/libgit4j/pull/201) brain changes go
  straight to `main`, with no PR, no review and no build: the brain agent
  makes signed, signed-off, single-line commits that touch only `brain/`
  and pushes them with the hook set for that push only,
  `git -c core.hooksPath=<worktree>/.githooks push origin HEAD:main`,
  from a worktree rebased on a fresh fetch. The brain agent does not run
  `git config core.hooksPath .githooks` (the form the root AGENTS.md
  names), because that would replace the machine's global hooks for
  everything else in the clone (manager's instruction, 2026-12-21).
- `.githooks/pre-push` refuses a push that deletes `main`, comes from a
  stale fetch, is not a fast-forward, holds a merge commit, touches a
  file outside `brain/`, holds a commit without a signature or a
  `Signed-off-by` trailer, or fails `CheckBrain` on the pushed tree.
  The hook is the only guard: `main.yml` ignores brain-only pushes, and
  no server-side job checks them (owner's "Only allow me to bypass it").
  The push passes the ruleset through its bypass; see
  [protect main](protect-main.md).
- A change that touches anything outside `brain/` still goes through a
  PR, brain pages included when they travel with it.
- Every session and agent reads [index.md](../index.md) and the
  [master plan](../plan/master-plan.md) first.
- Every session starts a brain agent and forwards it every owner message and
  dialog answer verbatim.
- Only the manager sends input to the brain agent. Coding agents don't
  message it; the manager relays what they find worth recording. A coding
  agent's message to the brain agent is not acted on; the brain agent tells
  the manager.
- Conflicting orders go to the owner, quoting both sides; see
  [conflicts.md](../conflicts.md).
- libgit4j only; the scope rule is in [the schema](../AGENTS.md).

## Replaced

Nothing; decisions lived only in PR bodies and session memory before.

How brain changes land changed twice: the owner first allowed them
straight to `main` (2026-12-11), kept PRs the same day when told that
would need a ruleset bypass ("Keep it as it is"), and on 2026-12-21
chose the direct push with the bypass. Until then each brain change was a
small PR with a fresh review, merged by the manager; #200 was the last.
