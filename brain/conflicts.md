---
type: conflicts
title: Conflicting and reversed owner orders
updated: 2026-12-11
sources:
  - every libgit4j owner message and dialog answer, 2026-12-10 to 2026-12-11
---

# Conflicting and reversed owner orders

Only owner orders are listed. Dialog answers carry the date of the session
they came from; typed messages carry their time (UTC).

## Open, needs the owner

### Give macOS CI two hours, or no timeout bumps

- AGENTS.md (Code style): "No retries, `@Disabled` or timeout bumps for flaky
  tests; fix the mechanism."
- Dialog, 2026-12-10, on macOS arm64 runners short of capacity
  (actions/runner-images#15291) cancelling about half the macOS test jobs:
  "rerun now, can we give mac 2 hours to run?"

The cause there was runner capacity, not a flaky test, so the rule may not
apply. No workflow sets a two-hour macOS limit today. **Open, needs the
owner:** is a longer macOS queue or job limit allowed, and does the
no-timeout-bumps rule cover CI runner capacity?

## Resolved

### JGit drop-in module, then no JGit support

- 2026-12-10T09:28: "also, if feseable, let's have a module that provides a
  drop in replacement jgit api."
- Dialog, 2026-12-10: the form "org.eclipse.jgit.*", and "have a dedicated
  agent working on it as we go, just make sure is an isolated module."
- 2026-12-10T18:48: "the jgit I couldn't care less, but packages seem all
  wrong"
- 2026-12-10T18:51: "fuck jgit support. just document using several
  examples.... does jgit have official documentation or examples?! Use that
  as a sample of examples we need documented"
- Dialog, 2026-12-10: "Park it (Recommended)"

**Resolution (owner, 2026-12-10):** no JGit-compatible module. PR #4 closed;
JGit's examples became the sample for tested examples and the "Coming from
JGit" page. See [JGit compatibility dropped](decisions/jgit-compat-dropped.md).
The docs site still mentions the module; the
[master plan](plan/master-plan.md) lists the clean-up.

### Download libgit2, then build it ourselves

- 2026-12-10T10:05: "are we building our own libgit2, I would very much prefer
  to download it"
- Dialog, 2026-12-10, told that no one publishes libgit2 2.0 binaries with
  SHA-256: "damn, that is rought", then "Build once, release, download
  (Recommended)".

**Resolution (owner, 2026-12-10):** libgit2 is built once per libgit4j-libgit2
version and every other build downloads the published jar. See
[build libgit2 once](decisions/build-libgit2-once.md).

### Docker for the build, then vanilla runners

- Dialog, 2026-12-10, on where to build the Linux libgit2: "ok, keep using
  docker, if possible an official image that includes most of what you need,
  so dependabot keeps us up-to-date."
- 2026-12-11T00:30: "I want gha running on the most vanilla runner github
  offers. no eclipse-temurin, no AlmaLinux, and no similar creativity on mac
  nor windows."
- 2026-12-11T00:35: "ok, libgit2 is whole different beast, and I hope to build
  it once in never"

**Resolution (owner, 2026-12-11):** api and test jobs run on plain runners with
no container (PR #16). The libgit2 native build keeps its pinned manylinux
container, the "whole different beast" built only for a new libgit4j-libgit2
version. See [vanilla runners](decisions/vanilla-runners.md).

### Rewrite main into squashes, then leave it

- Dialog, 2026-12-10, on turning the merged PRs #1 to #3 into squashes:
  "Rewrite main anyway"
- 2026-12-10T14:26: "way, no main rewrite, leave as is"

**Resolution (owner, 2026-12-10):** main keeps its history; squash applies
from then on. This also matches AGENTS.md: `main` is never force-pushed. See
[squash-only merges](decisions/squash-only.md).

### Never raise the comment ratio, then let it run wild

- The owner's standing rule: "hard limit on comments: never raise a project's
  comment-to-code ratio, in any project, any session; always strive to lower
  it."
- Dialog, 2026-12-10, on adding the Javadoc exemption to AGENTS.md: "keep the
  rule, but for this session let comment ratio run wild"

**Resolution (owner, 2026-12-10):** the Javadoc exemption is permanent; the
"run wild" was for that session only and has ended. Implementation comments
must not rise. See [Javadoc and the comment ratio](decisions/javadoc-and-comment-ratio.md).

## Changed, but not conflicts

These extend or adjust an earlier order without contradicting it.

- **Central, then GitHub Packages too.** 2026-12-10T09:24: "github release to
  generate jar releases targeting central"; 2026-12-11T15:09: "please
  manually release to ghrc for me"; 2026-12-11T17:04: "GitHub Packages and
  Central could happen in 2 steps that run in parallel". Central stays; GitHub
  Packages is added. See [Central and GitHub Packages](decisions/central-and-github-packages.md).
- **Org ruleset, then per repo.** Dialog: "Try the ruleset (Recommended)";
  the free plan refused it, then 2026-12-10T14:51: "per repo it is".
- **Document what exists, then feature complete.** Dialog, 2026-12-10:
  "Document what exists"; 2026-12-11T15:32: "libgit4j must be feature
  complete, covering what libgit2 offers." Examples document the API as it
  grows; the scope grew.
