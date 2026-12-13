---
type: decision
title: SSH through libssh2, following git2-rs, pygit2 and Rugged
updated: 2026-12-13
sources:
  - owner dialog 2026-12-12 on SSH keys through the API
  - owner dialog 2026-12-12 "Switch to libssh2 (Recommended)"
  - owner dialog 2026-12-12 "OpenSSL everywhere (Recommended)"
  - manager 2026-12-12 on the SSH api, for agent A's PR 2
  - owner dialog 2026-12-12 "Allow explicit RSA (Recommended)"
  - https://github.com/marvinformatics/libgit4j/pull/110
  - https://github.com/marvinformatics/libgit4j/pull/155
  - https://github.com/marvinformatics/libgit4j/pull/158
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
- Dialog, 2026-12-12, asked whether libgit4j should still accept an RSA key
  a caller passes explicitly, signed with SHA-2 and never SHA-1, for servers
  or users that only have RSA keys: "Allow explicit RSA (Recommended)". The
  option read: "Like OpenSSH today: RSA works only when the caller hands one
  in, always with rsa-sha2-256/512. Keeps old deployments working; docs
  steer to ed25519."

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
  first expected as `2.0.0-rc.1-4`; the number shifts if another `libgit2/`
  PR lands first ([libgit2 versioning](libgit2-versioning.md)). Agent C's
  bindings PR ([#82](https://github.com/marvinformatics/libgit4j/pull/82))
  took `2.0.0-rc.1-4-SNAPSHOT`, so the libssh2 PR,
  [#96](https://github.com/marvinformatics/libgit4j/pull/96), merged as
  c9730d5 at `2.0.0-rc.1-5-SNAPSHOT` ([snapshot phase](snapshot-phase.md)): libssh2
  1.11.1 on static OpenSSL 3.5.10 on all six platforms. `main`'s api has no
  working SSH until the SSH key PR lands, which was accepted.
- Then the api wraps SSH keys and host-key checks, for JGit parity in 0.3.0.
  Agent A owns both; see the [master plan](../plan/master-plan.md).

## The api

For agent A's second SSH PR, which wraps keys and host-key checks. The
manager's decisions, except explicit RSA, which is the owner's:

- **Default keys:** the ssh-agent, then `~/.ssh/id_ed25519`, then
  `~/.ssh/id_ecdsa`. An RSA key is never tried automatically: an RSA key
  under a default name is skipped. A default key that is unreadable or
  encrypted is skipped and named in the error
  ([#155](https://github.com/marvinformatics/libgit4j/pull/155)). The
  check allow-lists what libssh2 reads
  ([#158](https://github.com/marvinformatics/libgit4j/pull/158)): PKCS#8
  and SEC1 EC keys on P-256, P-384 and P-521 are usable; PKCS#8
  Ed25519, Ed448, X25519, other curves and malformed keys are skipped
  and named. libssh2 signs Ed25519 key files only in OpenSSH format.
- **Explicit RSA (owner's decision, "Allow explicit RSA (Recommended)"):**
  an RSA key works only when the caller hands one in, always signed with
  `rsa-sha2-256` or `rsa-sha2-512`, never SHA-1, as OpenSSH does today. It
  keeps old deployments working; the docs steer to ed25519.
- **Host-key check:** a `Predicate<HostKey>`, where `HostKey` exposes
  `knownHost()` and only the SHA-256 fingerprint. This departs from
  git2-rs's status enum. `key -> key.knownHost()` keeps libgit2's default,
  and `|| pinned.equals(key.fingerprint())` trusts a pinned key. A yes/no
  answer covers every case without a status enum, and the caller sees
  libgit2's `known_hosts` verdict instead of guessing what passthrough
  does. MD5 and SHA-1 fingerprints are left out; OpenSSH has shown SHA-256
  by default since 6.8, replacing MD5.
- **Home directory:** `Libgit4j.setHomeDirectory`, `resetHomeDirectory` and
  `homeSearchPath()` wrap libgit2's homedir option, following pygit2's
  `settings.homedir`. The getter is `homeSearchPath()`, returning a
  `List<Path>`, not `homeDirectory`, because on Windows libgit2's home is
  a search path ([#110](https://github.com/marvinformatics/libgit4j/pull/110)).
- **Key user:** `sshKey(username, key)` uses the URL's user when the URL
  names one, and the given user otherwise, as git and ssh do (#110).
  When the credentials name another user than the URL, the keys are
  tried as the URL's user and the password is never sent (#155).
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
