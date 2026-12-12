---
type: decision
title: libgit4j keeps an OKF brain, updated by a dedicated agent
updated: 2026-12-12
sources:
  - owner 2026-12-11 (brain request)
  - owner dialog 2026-12-11 "Keep it as it is"
  - owner dialog 2026-12-12 "Keep it through me"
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

## What it means

- `brain/` at the repo root, committed and changed through PRs, each with a
  fresh review and merged by the manager. The owner first allowed brain
  changes straight to `main`, then kept PRs when told that would need a
  ruleset bypass ([conflicts.md](../conflicts.md)).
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
