---
type: decision
title: Config search paths are public API, and tests use them for isolation
updated: 2026-12-11
sources:
  - owner dialog 2026-12-10 "Public API option"
  - https://github.com/marvinformatics/libgit4j/pull/12
---

# Config search paths are public API, and tests use them for isolation

## Order

Dialog, 2026-12-10. On Windows libgit2 reads Git for Windows' system config
(`core.autocrlf=true`), which leaks into tests. Isolating it needs
`GIT_OPT_SET_SEARCH_PATH`. Answer: "Public API option".

## How it is applied

- `Libgit4j.setConfigSearchPath`, `resetConfigSearchPath`,
  `configSearchPath` and `ignoreSystemConfig`, shaped like git2-rs
  `opts::set_search_path`, with git's levels `SYSTEM`, `XDG`, `GLOBAL` (#12).
- The tests module's `IsolatedGitConfig` uses them so no test reads system or
  user config.

See [testing](../concepts/testing.md).
