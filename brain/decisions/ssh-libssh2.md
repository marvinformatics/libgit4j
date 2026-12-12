---
type: decision
title: SSH through libssh2, following git2-rs, pygit2 and Rugged
updated: 2026-12-12
sources:
  - owner dialog 2026-12-12 on SSH keys through the API
  - owner dialog 2026-12-12 "Switch to libssh2 (Recommended)"
  - owner dialog 2026-12-12 "OpenSSL everywhere (Recommended)"
  - manager 2026-12-12 on the SSH api, for agent A's PR 2
---

# SSH through libssh2, following git2-rs, pygit2 and Rugged

## Orders

- Dialog, 2026-12-12, asked what 0.3.0 should do about SSH keys through the
  API, which libgit2's `exec` SSH can't take: "Let's see if I understand
  this. We picked a ssh implementation that lead into this limitation?! And
  picking a different implementation (libssh2) is a very of jail card?"
- The manager answered: yes, the `exec` choice in #22 caused the limitation
  and went against the consensus (git2-rs, pygit2 and Rugged use libssh2;
  only LibGit2Sharp uses `exec`). libssh2 is the way out for keys, at the
  cost of no `~/.ssh/config`, no FIDO keys, and libssh2 plus a crypto
  library to build.
- Dialog, 2026-12-12, "libgit2 is built with one or the other. Which way?":
  "Switch to libssh2 (Recommended)". The option read: "Follow the
  git2-rs/pygit2/Rugged consensus. One libgit2/ PR builds libssh2 (with
  WinCNG on Windows; OpenSSL or mbedTLS statically on Linux and macOS),
  publishes rc.1-4, then the api wraps SSH keys and host-key checks for JGit
  parity in 0.3.0."

## Decision

- libgit4j-libgit2 builds libgit2 with libssh2 instead of `exec`, on
  OpenSSL linked statically on all six platforms. The owner's option said
  WinCNG on Windows; the build-option review changed that because WinCNG
  lacks ed25519, and the owner confirmed it in a dialog on 2026-12-12:
  "OpenSSL everywhere (Recommended)"
  ([libgit2 build options](libgit2-build-options.md)).
- What it gives: keys from a file or from memory, ssh-agent, and
  per-operation host-key checks. What it loses: `~/.ssh/config` and FIDO
  keys.
- One `libgit2/` PR builds it and publishes the next libgit4j-libgit2,
  expected as `2.0.0-rc.1-4`; the number shifts if another `libgit2/` PR
  lands first ([libgit2 versioning](libgit2-versioning.md)).
- Then the api wraps SSH keys and host-key checks, for JGit parity in 0.3.0.
  Agent A owns both; see the [master plan](../plan/master-plan.md).

## The api (manager's decisions)

For agent A's second SSH PR, which wraps keys and host-key checks:

- **Default keys:** the ssh-agent, then `~/.ssh/id_ed25519`, then
  `~/.ssh/id_ecdsa`. An RSA key is never tried automatically; an explicit
  RSA key still works, with SHA-2 signatures.
- **Host-key check:** a `Predicate<HostKey>`, where `HostKey` exposes
  `knownHost()` and only the SHA-256 hash. This departs from git2-rs's
  status enum; the PR body gives the reason.
- **Home directory:** `Libgit4j.setHomeDirectory`, `resetHomeDirectory` and
  `homeDirectory` wrap libgit2's homedir option, following pygit2's
  `settings.homedir`.
- **Credentials per host:** a password over SSH is used only for the
  original host; keys are offered to any SSH host, as ssh does.
- **Errors:** a rejected host key throws `CERTIFICATE` with class `SSH`; no
  accepted key throws `AUTH` with class `SSH`.

## Replaced

[SSH through the system ssh binary](ssh-exec.md), from #22. That choice went
against the four-bindings consensus with only "no new native dependency" as
the reason; the manager calls it its own slip.

Related: [follow the other bindings](follow-other-bindings.md),
[bind and wrap everything](bind-and-wrap-everything.md).
