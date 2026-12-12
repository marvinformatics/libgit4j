---
type: decision
title: libgit2 build options reviewed against git2-rs, pygit2, Rugged and LibGit2Sharp
updated: 2026-12-12
sources:
  - owner 2026-12-12 "Are there any other choices when building libgit2"
  - owner dialog 2026-12-12 "Add musl in 0.3.0 (Recommended)"
  - owner dialog 2026-12-12 "Keep static + auto-bump (Recommended)"
  - git2-rs libgit2-sys-0.19.0-rc.1+2.0.0-rc.1, pygit2 v1.21.0, Rugged v1.9.6, LibGit2Sharp.NativeBinaries 2.0.324
---

# libgit2 build options reviewed against git2-rs, pygit2, Rugged and LibGit2Sharp

## Order

2026-12-12: "Are there any other choices when building libgit2 that we must
revisit/draw inspiration/follow consensus from other projects that use
libgit2". A research agent compared every build option against git2-rs
(libgit2-sys 0.19.0-rc.1+2.0.0-rc.1), pygit2 v1.21.0, Rugged v1.9.6 and
LibGit2Sharp.NativeBinaries 2.0.324. The review is done.

## Already the consensus, kept

SecureTransport on macOS, WinHTTP on Windows, sha1dc, SHA-256 following the
HTTPS backend, NTLM builtin, builtin regex, llhttp and xdiff, deprecated APIs
kept, hidden symbols.

Linux CA certificates also stay as they are. The static OpenSSL looks only in
`/etc/ssl`, but `CertificateAuthorities` falls back to the distro bundle
(such as RHEL's `/etc/pki`), as `openssl-probe` does in git2-rs.

## Manager decisions, following the consensus

- **Negotiate on macOS** (GSS.framework, which pygit2, Rugged and
  LibGit2Sharp get by default). Linux stays off, which avoids a libgssapi
  dependency. On Windows the flag does nothing: WinHTTP handles Negotiate.
- **libssh2 on static OpenSSL on all six platforms**, since WinCNG lacks
  ed25519. This changes the owner's chosen option, which said WinCNG on
  Windows ([SSH through libssh2](ssh-libssh2.md)).
- **OpenSSL built with `no-autoload-config`** on macOS and Windows; Linux
  keeps the root-owned distro config.
- **DSA and SHA-1 `ssh-rsa` off**, following OpenSSH.
- **Strict `known_hosts`.**
- **Bind the keyboard-interactive struct layouts.**

All of these go in agent A's libssh2 `libgit2/` PR.

## Owner decisions

- Dialog, 2026-12-12, on a musl build, since pygit2 and LibGit2Sharp ship one
  and libgit4j's glibc builds fail to load on Alpine: "Add musl in 0.3.0
  (Recommended)". The option read: "Two more Linux builds in a pinned
  musllinux container, one more test row pair in CI, picked at runtime like
  today's six. Follows pygit2 and LibGit2Sharp; the loader needs musl
  detection."
- Dialog, 2026-12-12, on static OpenSSL (git2-rs by default, pygit2) against
  loading the system libssl at runtime (LibGit2Sharp): "Keep static +
  auto-bump (Recommended)". The option read: "Stay self-contained, the
  majority choice. Extend the daily libgit2 release workflow to open bump PRs
  for OpenSSL and libssh2 too, so CVE fixes arrive quickly."

## How it is applied

- linux-musl on x86_64 and aarch64 joins the jar, making eight platforms, with
  musl detection in the loader and a CI test row pair. It is a 0.3.0 item.
- The daily libgit2 release workflow also opens bump PRs for OpenSSL and
  libssh2. It is a 0.3.0 item.
- Agent A owns both, after the libssh2 PR; see the
  [master plan](../plan/master-plan.md).

Related: [follow the other bindings](follow-other-bindings.md),
[build libgit2 once](build-libgit2-once.md),
[native loading](../concepts/native-loading.md).
