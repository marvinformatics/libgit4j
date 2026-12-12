---
type: decision
title: Follow the consensus of git2-rs, LibGit2Sharp, pygit2 and Rugged
updated: 2026-12-12
sources:
  - owner 2026-12-12 "Are there any other choices when building libgit2"
  - owner 2026-12-11T16:30
  - owner dialog 2026-12-11 on libgit2 build options
  - https://github.com/marvinformatics/libgit4j/pull/21
  - https://github.com/marvinformatics/libgit4j/pull/22
---

# Follow the consensus of git2-rs, LibGit2Sharp, pygit2 and Rugged

## Orders

Dialog, 2026-12-11, on three libgit2 build options:

- macOS SecureTransport (Apple-deprecated, no TLS 1.3): "how does other people
  that use libgit2 solved this? I don't know."
- Windows WinHTTP for all of HTTP: "how does other people that use libgit2
  solved this? I don't know. Handle it the same way."
- Negotiate (Kerberos/SPNEGO) auth: "how does other people that use libgit2
  solved this? I don't know."

2026-12-11T16:30: "a please not that on AGENTS.md to research git2-rs,
LibGit2Sharp, pygit2 and Rugged to help orient design decisions"

## How it is applied

- Root AGENTS.md, API rules: check how those four solve the same problem and
  follow their consensus unless there is a reason not to, for API shape,
  behaviour and libgit2 build options per OS. Deviations are explained in the
  PR body (#21).
- The research (#22) kept OpenSSL on Linux, SecureTransport on macOS, WinHTTP
  on Windows, NTLM on and Negotiate off, and changed only SSH; see
  [SSH exec](ssh-exec.md). Its SSH choice, `exec`, went against the
  consensus and is replaced by [libssh2](ssh-libssh2.md).
- 2026-12-12: "Are there any other choices when building libgit2 that we must
  revisit/draw inspiration/follow consensus from other projects that use
  libgit2". Every libgit2 build option is to be reviewed against the
  consensus of the four, extending the decision behind libssh2. A research
  agent is comparing them; no option is decided yet, and the master plan
  tracks it.

Related: [git2-rs core](git2-rs-core.md).
