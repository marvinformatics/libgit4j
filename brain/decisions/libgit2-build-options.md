---
type: decision
title: libgit2 build options reviewed against git2-rs, pygit2, Rugged and LibGit2Sharp
updated: 2026-12-12
sources:
  - owner 2026-12-12 "Are there any other choices when building libgit2"
  - owner dialog 2026-12-12 "Add musl in 0.3.0 (Recommended)"
  - owner dialog 2026-12-12 "Keep static + auto-bump (Recommended)"
  - owner dialog 2026-12-12 "OpenSSL everywhere (Recommended)"
  - owner dialog 2026-12-12 "Allow Alpine for musl only (Recommended)"
  - https://github.com/marvinformatics/libgit4j/pull/96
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

## Manager decisions

- **Negotiate on macOS.** Follows pygit2, Rugged and LibGit2Sharp, which get
  GSS.framework by default. Linux stays off, which avoids a libgssapi
  dependency. Windows reports Negotiate through SSPI, since #96 removed the
  old flag that turned it off.
- **OpenSSL built with `no-autoload-config`** on macOS and Windows. Departs
  from the four, which use the OS's TLS there and ship no OpenSSL to
  configure. Reason: a static OpenSSL would otherwise read `openssl.cnf`
  from the `OPENSSLDIR` baked in at build time. On Windows that can be a
  directory any local user may create, the CVE-2019-1552 class: a planted
  `openssl.cnf` could load a malicious provider or engine into the process.
  Linux keeps autoload, because `/etc/ssl` is root-owned and carries the
  distro's crypto-policies.
- **DSA and SHA-1 `ssh-rsa` off.** Both follow OpenSSH, which disabled
  them. DSA off is already libssh2 1.11.1's default: it builds DSA only with
  `LIBSSH2_DSA_ENABLE` (`src/crypto_config.h`; "disable DSA by default" in
  its release notes). SHA-1 `ssh-rsa` off departs from git2-rs (through
  libssh2-sys), pygit2 and Rugged, which inherit libssh2's default that still
  allows it; the libssh2 PR sets `LIBSSH2_NO_RSA_SHA1`. LibGit2Sharp ships
  no SSH.
- **Strict `known_hosts`.** Follows libgit2's default and git2-rs. With no
  certificate-check callback, libgit2 accepts only hosts listed in
  `~/.ssh/known_hosts`; an unknown or mismatched host fails with a
  certificate error. Callers will override it through the host-key check
  callback the api adds after the libssh2 PR.
- **Bind the keyboard-interactive struct layouts.** Follows the
  [bind everything](bind-and-wrap-everything.md) rule.

All of these, and libssh2 on OpenSSL below, go in agent A's libssh2
`libgit2/` PR.

## Owner decisions

- **libssh2 on static OpenSSL on all six platforms.** Departs from git2-rs's
  default (WinCNG on Windows) for ed25519, which WinCNG can't do;
  libssh2-sys, which git2-rs uses, offers it as its `openssl-on-win32`
  feature. The manager made the change, then asked. Dialog, 2026-12-12:
  "OpenSSL everywhere (Recommended)". The option read: "Same key types on
  all platforms: ed25519, ECDSA, RSA-SHA2. Costs a static OpenSSL build on
  the Windows rows (a few minutes and a few MB)."
  See [SSH through libssh2](ssh-libssh2.md).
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
  The pair runs the full test suite in a pinned Alpine container, the
  owner's one exception to vanilla runners for test rows; the native
  build's manylinux container is an earlier exception (see
  [conflicts.md](../conflicts.md)), and the musl builds' musllinux container
  joins it under this item ([vanilla runners](vanilla-runners.md)).
- The daily libgit2 release workflow also opens bump PRs for OpenSSL and
  libssh2. It is a 0.3.0 item.
- Agent A owns both, after the libssh2 PR; see the
  [master plan](../plan/master-plan.md).

Related: [follow the other bindings](follow-other-bindings.md),
[build libgit2 once](build-libgit2-once.md),
[native loading](../concepts/native-loading.md).
