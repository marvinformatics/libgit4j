---
type: decision
title: Full suite on main, platform-sensitive subset on PRs, red main gates PRs through the full suite
updated: 2026-12-12
sources:
  - owner dialog 2026-12-12 "Full suite on main only"
  - owner 2026-12-12 "Enable parallel tests and threads on maven modules"
  - owner 2026-12-12 "Make faster build top priority."
  - owner 2026-12-12 "Ok, 2 minutes it's your goal on PRs."
  - owner 2026-12-12 "Can we run warm up and build in the same runner?"
---

# Full suite on main, platform-sensitive subset on PRs, red main gates PRs through the full suite

## Order

2026-12-12, owner dialog. Question: "A full PR build takes ~34 min. Test
rows: windows-aarch64 24m, windows-x86_64 13m, macos-x86_64 13m,
macos-aarch64 4m, linux 2m each; the rest is waiting for runners. Which
speed-up should an agent do first?"

The option read: "PRs run the full suite on Linux and a platform-sensitive
subset on Windows/macOS; main runs everything. Fastest, but PRs lose some
Windows/macOS coverage."

Answer: "Full suite on main only. But broken main should reject merges."

2026-12-12: "Enable parallel tests and threads on maven modules"

2026-12-12: "Make faster build top priority."

2026-12-12: "Ok, 2 minutes it's your goal on PRs."

2026-12-12: "Can we run warm up and build in the same runner?"

## Decision

The target, the owner's: "2 minutes it's your goal on PRs". Reading it as
about 2 minutes per PR row, excluding runner queueing, is the manager's
reading.

The manager's design, open to the owner's override:

- Linux PR rows run the full suite. Windows and macOS PR rows run only the
  tests tagged platform-sensitive.
- `main` runs the full suite on every row.
- A required PR job checks the latest completed Main run, ignoring
  cancelled ones. While `main` is red, PRs run the full suite on every
  row, so only a PR that passes everything can merge, a fix included.
  This departs from a literal reading of "broken main should reject
  merges", which would also block the PR that fixes `main`; with the full
  suite on every row, a deterministic break fails every PR, so in practice
  only a fix can merge. That is the manager's reading, open to the owner's
  override. The manager explained it to the owner on 2026-12-12: a literal
  block would also stop the fix PR, and the owner could ask for a strict
  block with admin bypass instead. The owner did not override it, and
  their next message set the 2-minute goal.
- Maven builds modules in parallel, with `-T` in `.mvn/maven.config`.
- JUnit runs tests concurrently in every module. Shared state is fixed
  with per-test resources or `@ResourceLock`/`@Isolated`, never with
  retries or disabled tests.
- Warm-up and build in the same runner, the manager's reading of the
  owner's question as a go-ahead: the separate warm-up jobs are dropped,
  and each test row fills its own cache first, then builds offline. On
  `main`, one row per cache key saves the cache. The root AGENTS.md's
  "only the warm-up talks to Maven Central" becomes "only a row's
  cache-fill step does". The reason: a macOS row today waits for a runner
  twice. It goes in agent A's first speed-up PR.
- Who and when: agent A, all parts together, as the top priority before
  anything else ("Make faster build top priority."); #110 and #111 wait.

See [CI and caching](../concepts/ci-and-caching.md),
[protect main](protect-main.md) and
[light build for markdown-only PRs](light-ci-for-docs-only.md).
