---
type: decision
title: Git commands through a separate Git facade over the git2-rs core
updated: 2026-12-12
sources:
  - owner 2026-12-12 "I would like to fold Index into  Reposity"
  - owner dialog 2026-12-12 "Separate Git facade"
  - owner dialog 2026-12-12 "Overload constructor"
  - owner 2026-12-12 "Maybe constructor methods."
---

# Git commands through a separate Git facade over the git2-rs core

## Orders

- 2026-12-12: "I would like to fold Index into  Reposity

  And simplify the api to allow commands to be given straight repo.

  Can you make me a proposal for that?!"
- Dialog, 2026-12-12, "How should libgit4j add git-style commands (add,
  commit -s -S, push, pull)? My proposal keeps the Index class for merge
  results and conflicts, which AGENTS.md's git2-rs rule requires.":
  "Separate Git facade". The option read: "new Git(repo).add(\".\")
  .commit(...).push(), JGit-porcelain style. Keeps Repository's 124 methods
  from growing."
- Dialog, 2026-12-12, "Should the new commit command read
  user.name/user.email from git config and include a built-in ssh-keygen
  signer?": "Overload constructor. User might just use whatever is on
  environment or set details."
- 2026-12-12, refining that answer: "Maybe constructor methods."

## Decision

- **A `Git` facade**, layered on top: `Git.of(repo).add(".").commit(...)
  .push()`, JGit-porcelain style, so `Repository` does not grow.
- **`Index` stays a class**, and `Repository` keeps its git2-rs core. The
  owner chose the facade instead of folding `Index` in, so the root
  AGENTS.md rule ("The core is git2-rs-shaped… never replacing the git2-rs
  layer") stands unchanged ([git2-rs core](git2-rs-core.md)).
- **Static factory methods, private constructor** ("Maybe constructor
  methods."):
  - `Git.of(repo)` takes identity and signing from the environment, as git
    does: `user.name` and `user.email` from config or the `GIT_AUTHOR_*`
    and `GIT_COMMITTER_*` variables, and signing from `commit.gpgSign`,
    `gpg.format=ssh` and `user.signingKey`. Reading signing from the
    environment is the manager's interpretation of "whatever is on
    environment".
  - `Git.of(repo, identity)` and `Git.of(repo, identity, signer)` set them
    explicitly.
  - `Git.open(path)` and `Git.clone(url, dir)` own the repository they
    create.
  - If needed, immutable withers (`withIdentity`, `withSigner`), the
    manager's choice.
- **Who and when:** agent B, after #105 and the signing follow-up.

See the [master plan](../plan/master-plan.md) and
[conflicts.md](../conflicts.md).
