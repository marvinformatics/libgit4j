---
type: decision
title: Full suite on main, one Ubuntu row on PRs, red main fails every PR
updated: 2026-12-12
sources:
  - owner dialog 2026-12-12 "Full suite on main only"
  - owner 2026-12-12 "Enable parallel tests and threads on maven modules"
  - owner 2026-12-12 "Make faster build top priority."
  - owner 2026-12-12 "Ok, 2 minutes it's your goal on PRs."
  - owner 2026-12-12 "Can we run warm up and build in the same runner?"
  - owner 2026-12-12 "On PRs that don't change the libgit2 library, build one Ubuntu only"
  - owner dialog 2026-12-12 "Fail, admin bypass"
  - owner dialog 2026-12-12 "Full suite (Recommended)"
  - owner dialog 2026-12-12 "Except docs and brain only prs"
  - owner 2026-12-12 "Do PR speed up first"
  - owner dialog 2026-12-12 "Keep -T off (Recommended)"
  - https://github.com/marvinformatics/libgit4j/pull/145
---

# Full suite on main, one Ubuntu row on PRs, red main fails every PR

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

2026-12-12, owner dialog confirming it. Question: "You asked "Can we run
warm up and build in the same runner?" and I took it as a go-ahead (agent
A's #125 already does it). It changes two recorded rules: AGENTS.md says
"only the warm-up resolves from Maven Central and GitHub Packages", and
your earlier order says "warm up should take less then 10 seconds on a
follow up". Confirm the change?"

The option read: "No separate warm-up jobs. Each test/deploy job restores
the cache and fetches only what is missing as its first step, then builds
offline. AGENTS.md becomes: only a job's cache-fill step talks to Maven
Central and GitHub Packages. The <10s rule applies to that step on a warm
cache."

Answer: "Yes, same runner (Recommended)".

2026-12-12: "On PRs that don't change the libgit2 library, build one Ubuntu
only".

2026-12-12, owner dialog. Q1: "PRs that don't touch libgit2 will run only
linux-x86_64. When main is red (e.g. a Windows-only bug that slipped
through), what should a PR do?"

- "Run every row (Recommended)": "While main's latest run is red, PRs run
  all platforms with the full suite. The fix PR proves itself on
  Windows/macOS and merges normally; other PRs are slow but not blocked."
- "Fail, admin bypass": "While main is red, the required ci check fails on
  every PR. Only the fix PR gets merged, with admin bypass, without having
  proven itself on the broken platform first."

Answer: "Fail, admin bypass".

Q2: "PRs that touch libgit2/ run every platform. Which tests should those
rows run?"

- "Full suite (Recommended)": "A new native library is exactly what
  platform bugs come from, and these PRs are rare."
- "Binding tests only": "Load the library and run the binding tests on
  each platform; the full suite only on linux-x86_64. Faster, but misses
  behaviour differences."

Answer: "Full suite (Recommended)".

2026-12-12, owner dialog. Question: "You chose: while main is red, the
required ci check fails on every PR. Should docs-only PRs (only .md files,
not docs/examples.md, nothing under libgit2/) be exempt? They run no
tests, so they can't break or fix main."

- "Exempt docs-only (Recommended)": "Docs and brain PRs keep merging
  normally while main is red, without admin bypass."
- "Block every PR": "Literally every PR fails while main is red; docs and
  brain PRs wait for the fix or need admin bypass too."

Answer (free text): "Except docs and brain only prs".

2026-12-12: "Do PR speed up first"

2026-12-12, owner dialog. Question: "You asked to "Enable parallel tests
and threads on maven modules". #125 enabled parallel tests but left Maven
-T off: the modules form a chain (api → lfs → tests), so -T measured no
gain. Keep it off?"

- "Keep -T off (Recommended)": "No measured benefit while every module
  depends on the previous one; it can be turned on if independent modules
  appear."
- "Turn -T on anyway": "Add -T 1C to .mvn/maven.config; harmless today,
  and ready if modules ever stop being a chain."

Answer: "Keep -T off (Recommended)".

2026-12-12, following up: "Wait, on maven 4 don't build parelalize pet
phase?"

## Decision

The target, the owner's: "2 minutes it's your goal on PRs". Reading it as
about 2 minutes per PR row, excluding runner queueing, is the manager's
reading.

The rows, the owner's order ("On PRs that don't change the libgit2
library, build one Ubuntu only"):

- A PR that changes nothing under `libgit2/` runs only the linux-x86_64
  row (`ubuntu-24.04`), with the full suite.
- A PR touching `libgit2/` runs every row with the full suite ("Full suite
  (Recommended)").
- `main` runs the full suite on every row.

The red-main gate, the owner's ("Fail, admin bypass"): while `main` is
red, the required `ci` check fails on every PR; only the fix PR is
merged, with admin bypass; see [conflicts.md](../conflicts.md). A PR that
takes the light path (only `.md` files, not `docs/examples.md`,
`docs/introduction.md` or `docs/advanced.md`, nothing under `libgit2/`;
[light build for markdown-only PRs](light-ci-for-docs-only.md))
skips the gate and merges normally, the owner's decision ("Except docs and
brain only prs").

The detection, the manager's readings within "Fail, admin bypass", open
to the owner's override, refined in
[#135](https://github.com/marvinformatics/libgit4j/pull/135) and
[#145](https://github.com/marvinformatics/libgit4j/pull/145), merged as
c26ffa1:

- "Red" means the latest finished Main run's tests failed: its
  `build / ci` check isn't success and a test row failed or was skipped.
  A cancelled Main run is passed over only when none of its test rows ran
  a step. A failed deploy or publish job isn't red, nor is a macOS row
  cancelled before any step ran; that zero-steps exception covers macOS
  rows only.
- A Main run still in progress for the PR's base only adds a notice; the
  gate still reads the latest finished run.
- If the GitHub API fails, or a run has no recognisable test jobs, the
  gate fails (fails closed).
- The gate runs only at PR CI time, so the merger checks `main`'s latest
  finished tests before every merge.

Rows and gate are applied in
[#127](https://github.com/marvinformatics/libgit4j/pull/127), merged as
31ce2a1, with the root AGENTS.md's merge exception. Measured with a warm
cache, the linux row takes 1:09 and the PR 1:38 wall clock, under the
owner's 2 minutes.

Warm-up and build in the same runner, the owner's decision ("Yes, same
runner (Recommended)"): the separate warm-up jobs are dropped. Each test
row, and each deploy and release job, restores the cache and fetches only
what is missing as its first step, then builds offline. On `main`, one job
per cache key saves the cache. The root AGENTS.md's rule becomes "only a
job's cache-fill step talks to Maven Central and GitHub Packages", and the
"less then 10 seconds on a follow up" order now applies to that step on a
warm cache. The reason: a macOS row today waits for a runner twice. Agent
A did it in [#125](https://github.com/marvinformatics/libgit4j/pull/125),
merged as 6759b43: on `main` one row per cache family saves (linux and
macos, each by its x86_64 row, windows-x86_64 and windows-aarch64), and
each libgit2 native key is saved per classifier.

Maven `-T` stays off, the owner's decision ("Keep -T off (Recommended)"):
the modules form a chain (api, then lfs, then tests), so #125 measured no
gain. It can be turned on if independent modules appear. The owner then
asked whether Maven 4 parallelizes per phase, and agent A measured on
Maven 4.0.0-rc-7. The decision stands:

- the default builder and `-T 1C` are equal: about 29 s locally, and
  about 59 s against 61 s on 4 CPUs. The ITs module takes 75 to 80% of
  the wall time and depends on api;
- the concurrent builder (`-b concurrent`) is defective: on
  `clean install` it skips testCompile, surefire and failsafe while
  reporting BUILD SUCCESS, and with `verify` it installs without jars.

The rest of the design, the manager's, open to the owner's override:

- JUnit runs tests concurrently in every module (#125). Tests that touch
  process-wide state live in small `@Isolated` classes, and named locks
  serialize the filter-temp and "shout" filter cases, never retries or
  disabled tests.
- [#126](https://github.com/marvinformatics/libgit4j/pull/126), merged as
  71b7bb6, builds the test fixtures with `git fast-import`.
- Who and when: agent A, as the top priority ("Make faster build top
  priority.", then "Do PR speed up first"). #125, #126 and #127 merged in
  that order, then #116; #110 and #111 are next. The gate follow-up,
  [#135](https://github.com/marvinformatics/libgit4j/pull/135), merged as
  dbdb708.

## Replaced

The one-Ubuntu order replaces the manager's earlier design: Linux PR rows
ran the full suite, and Windows and macOS PR rows ran only the tests tagged
platform-sensitive. Agent A reworks
[#127](https://github.com/marvinformatics/libgit4j/pull/127) to the new
rule.

The owner's strict gate replaces the manager's reading that, while `main`
is red, a PR runs every row with the full suite, so in practice only a
fix can merge.

The same-runner change replaces these:

- The root AGENTS.md, Build and test, line 41: "CI test rows, the snapshot
  deploys and the release build run Maven offline (`-o`) from the Maven
  wrapper and repository caches that the `warm-up` job fills through
  `.github/actions/setup-build`, `-Prelease` plugins included; only the
  warm-up resolves from Maven Central and GitHub Packages (with the job's
  `GITHUB_TOKEN`), and only for what the saved caches lack. A
  `deploy:deploy-file` step is online only to upload. Only `main` saves
  caches; elsewhere the warm-up packs what it fetched into a run artifact
  for the other jobs."
- The warm-up setup in [vanilla runners](vanilla-runners.md), "How it is
  applied": a warm warm-up runs no Maven and takes 7 to 11 s.
- The `warm-up` job per cache family in
  [CI and caching](../concepts/ci-and-caching.md); that page changes when
  #125 lands.
- [Snapshot phase](snapshot-phase.md), line 61: "the warm-up being the
  only step that talks to Central".

See [CI and caching](../concepts/ci-and-caching.md),
[protect main](protect-main.md) and
[light build for markdown-only PRs](light-ci-for-docs-only.md).
