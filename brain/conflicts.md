---
type: conflicts
title: Conflicting and reversed owner orders
updated: 2026-12-21
sources:
  - every libgit4j owner message and dialog answer, 2026-12-10 to 2026-12-14
  - libgit4j owner messages and dialog answers of 2026-12-21
---

# Conflicting and reversed owner orders

Only owner orders are listed. Dialog answers carry the date of the session
they came from; typed messages carry their time (UTC).

## Open, needs the owner

None.

## Resolved

### One shared Maven cache, or four rows fetching after a merge

- Dialog, 2026-12-12, Q1 ("Should PRs save their own caches?"): "One
  single cache shared by all builds based on pom.xm hash."
- Dialog, 2026-12-12, Q2 ("Should only the 4 rows that save caches fetch,
  with the 2 aarch64 rows reusing what their family saved?"): "Yes, 4 rows
  (Recommended)". One shared cache has no families. The manager first
  resolved this alone, reading Q2 as other rows waiting for one saving
  job, which would bring back the warm-up job the owner removed ("Yes,
  same runner"); a brain review flagged it and the manager asked.
- Dialog, 2026-12-13, the manager's question quoting both answers; the
  owner answered "One cross-OS cache
  (Recommended)" ("a single cache keyed on the pom.xml hash, restored by
  every row on every OS. On a miss each row fills itself, and the first
  to finish saves; no job waits for another. Falls back to per-family if
  the cross-OS archive doesn't work.").

**Resolution (owner, 2026-12-13):** Q1 wins as one cross-OS cache; Q2's
four-row answer is superseded, and no job waits for another. jextract
gets its own per-OS cache ("Own per-OS cache (Recommended)"). See
[Maven Central cache](decisions/maven-central-cache.md).

### Only `main` saves caches, or one cache any build saves

- AGENTS.md (Build and test): "Only `main` saves caches, from one job per
  cache key."
- Dialog, 2026-12-12, Q1, asked "Should PRs save their own caches?",
  naming that rule: "One single cache shared by all builds based on pom.xm
  hash."
- Dialog, 2026-12-13, Q4: "One cross-OS cache (Recommended)" ("On a miss
  each row fills itself, and the first to finish saves; no job waits for
  another.").

**Resolution (owner, 2026-12-13):** the owner replaced the rule knowingly,
since Q1 named it: one cross-OS Maven repository cache keyed on the
`pom.xml` hash, which the first row to finish after a miss saves, on PRs
and `main` alike. Agent A updates AGENTS.md. See
[Maven Central cache](decisions/maven-central-cache.md).

### Fold `Index` into `Repository`, or keep the git2-rs-shaped core

- Root AGENTS.md, API rules: "The core is git2-rs-shaped. LibGit2Sharp-style
  conveniences (typed collections, `head().peelToCommit()`) are a thin layer
  on top, added only when a real caller needs them, never replacing the
  git2-rs layer."
- 2026-12-12: "I would like to fold Index into  Reposity

  And simplify the api to allow commands to be given straight repo.

  Can you make me a proposal for that?!"

- Dialog, 2026-12-12: "Separate Git facade", then "Overload constructor.
  User might just use whatever is on environment or set details."

**Resolution (owner, 2026-12-12):** git-style commands go in a separate
`Git` facade layered over the git2-rs core; `Index` stays a class and
`Repository` keeps its core, so the AGENTS.md rule stands unchanged. See
[Git facade](decisions/git-facade.md).

### Snapshots to GitHub Packages only, or every libgit4j-libgit2 to Central

- Root AGENTS.md, Modules: "merging a new libgit4j-libgit2 version into
  `main` publishes it from `main.yml`", to Maven Central and GitHub Packages.
- 2026-12-12: "Keep working with snapshots until all examples we are going to
  implement are implemented. Publish snapshots to ghrc only." The libssh2
  rebuild is a new libgit4j-libgit2 version.
- Dialog, 2026-12-12, asked whether the snapshot order covers
  libgit4j-libgit2 too, with the AGENTS.md line quoted: "Both as snapshots".

**Resolution (owner, 2026-12-12):** for the snapshot phase, both artifacts
publish snapshots to GitHub Packages only; libgit4j-libgit2 goes to Central
together with libgit4j 0.3.0. See [snapshot phase](decisions/snapshot-phase.md).

Kept on 2026-12-13: asked, with this resolution quoted, when the
snapshot-end PR #178 should merge, since it publishes libgit4j-libgit2
while 0.3.0 still waits, the owner answered "If no tasks left, merge
178", then "156 before 178". Once no other 0.3.0 task is left, the docs
PR #156, #178 and `v0.3.0` go back to back.

### 0.3.0 after #50, or once every JGit task libgit2 can do works

- Dialog, 2026-12-11: "for libgit4j if it is feature compatible with jgit
  examples that is fine", recorded as: every JGit example libgit2 can do
  works ([feature complete](decisions/feature-complete.md)).
- Dialog, 2026-12-12: "After the next PR (Recommended)", to a question from
  the manager that called the merged areas (branches, tags, checkout and
  reset, merge, cherry-pick, revert, rebase, stash, reflog, ls-remote, push
  options) "the JGit-parity list". That wording, the manager's, narrowed the
  owner's order: `docs/coming-from-jgit.md` on `main` still listed JGit tasks
  libgit2 can do as "Not supported yet".
- Dialog, 2026-12-12, asked which wins: "Full JGit parity first
  (Recommended)". The option read: "0.3.0 waits until every JGit example
  libgit2 can do works. The coding agent works through that list, one PR at
  a time, before the release. That's more PRs and some hours."

**Resolution (owner, 2026-12-12):** the 2026-12-11 order wins. 0.3.0 is cut
once every JGit task libgit2 can do works, not after #50; the "after the
next PR" release order is superseded. See
[one big release](decisions/one-big-release.md) and the
[master plan](plan/master-plan.md).

### Brain changes straight to main, then through PRs, then straight to main

- 2026-12-11: "the brain builder agent is allowed to do whatever changes it
  want to brain straight to main"
- AGENTS.md (Git): "Never push to `main`; work on a branch and open a PR." AGENTS.md
  (Brain): "Brain changes go through a PR like everything else." The
  "Protect main" ruleset lets `main` change only through squash-merged PRs
  with green CI. A direct push would need a ruleset bypass for the account
  every agent pushes as, which would switch off protection for all code.
- Dialog, 2026-12-11, asked how the brain agent should land its changes:
  "Keep it as it is"

**Resolution (owner, 2026-12-11):** no change. Brain changes go through PRs,
each with a fresh review and merged by the manager. Reversed on
2026-12-21, below.

- 2026-12-21: "Brain work can go straight to main without PR or build"
- Dialog, 2026-12-21, with the same AGENTS.md rules and the ruleset
  quoted, asked how brain changes should land: "Direct push, bypass rule
  (Recommended)". The option read: "Add a bypass to the Protect main
  ruleset for brain/ commits only is impossible (rulesets can't scope by
  path), so the bypass is for your account; the brain agent pushes
  brain/-only signed commits straight to main, and a pre-push check
  rejects any commit touching files outside brain/. AGENTS.md and
  brain/AGENTS.md change to say so. CheckBrain still runs locally before
  each push."
- Dialog, 2026-12-21, told that with an "always" bypass only the opt-in
  local hook keeps admin pushes to `brain/`, and asked whether to add a
  small server-side guard job ("Add a guard job (Recommended)" or "Hook
  only"): "Only allow me to bypass it".

**Resolution (owner, 2026-12-21):** the owner chose again, and this
reverses "Keep it as it is". Brain changes go straight to `main` with
no PR and no build, guarded by a pre-push hook; no server-side guard is
added. Rulesets cannot name a user as a bypass actor, so the bypass is
the organization admin role, which only the owner holds, in `always`
mode (the manager's reading of "Only allow me to bypass it"; agents push
as the owner's account). Applied by
[#201](https://github.com/marvinformatics/libgit4j/pull/201). See
[the OKF brain](decisions/okf-brain.md) and
[protect main](decisions/protect-main.md).

### Wrap every libgit2 capability, or stop at JGit parity

- 2026-12-11T15:32: "libgit4j must be feature complete, covering what libgit2
  offers." The root AGENTS.md (API rules) then said "The public API wraps
  every libgit2 capability".
- Dialog, 2026-12-11: "for libgit4j if it is feature compatible with jgit
  examples that is fine."
- Dialog, 2026-12-11, asked which one wins: "`libgit4j-libgit2
  2.0.0-rc.1-3` must expose everything libgit2 offers. libgit4j for now, is
  good enough with jgit feature parity"

**Resolution (owner, 2026-12-11):** the API's current bar is JGit feature
parity, and wrapping the rest of libgit2 is the longer-term direction.
`ApiCoverageTest` and `not-wrapped.txt` stay as the tracking list.
libgit4j-libgit2 exposes everything, starting with rc.1-3 (#22). See
[feature complete](decisions/feature-complete.md).

### Merge only on green CI, or admin bypass while main is red

- Root AGENTS.md (Code review): "Merge when the review is `APPROVE` and
  every CI check is green."
- 2026-12-10T15:12, the owner's "protect main now", applied in #6. The
  ruleset's description in [protect main](decisions/protect-main.md), not
  the owner's words: "`main` changes only through squash-merged PRs with
  green CI".
- Dialog, 2026-12-12, on what a PR does while `main` is red: "Fail, admin
  bypass" ("While main is red, the required ci check fails on every PR.
  Only the fix PR gets merged, with admin bypass, without having proven
  itself on the broken platform first.").
- Dialog, 2026-12-12, on docs-only PRs: "Except docs and brain only prs".

**Resolution (owner, 2026-12-12):** a narrow exception while `main` is
red: the required `ci` check fails on every PR; only the fix PR is merged,
with admin bypass. Docs-only and brain-only PRs (the light path: only
`.md` files, not `docs/examples.md`, `docs/introduction.md` or
`docs/advanced.md`, nothing under `libgit2/`) are exempt and merge
normally. Green CI stays the rule otherwise. Agent A updates the root
AGENTS.md's merge exception in #127. See
[full suite on main](decisions/full-suite-on-main.md).

### Give macOS CI more time, or no timeout bumps

- AGENTS.md (Code style): "No retries, `@Disabled` or timeout bumps for flaky
  tests; fix the mechanism."
- Dialog, 2026-12-10, on macOS arm64 runners short of capacity
  (actions/runner-images#15291) cancelling about half the macOS test jobs:
  "rerun now, can we give mac 2 hours to run?"
- Dialog, 2026-12-11, asked about the conflict: "Allow longer mac waits".

**Resolution (owner, 2026-12-11):** a narrow exception for runner capacity.
A macOS job that GitHub never gives a runner may wait longer and be re-run
automatically. The flaky-test rule stands. See
[macOS runner capacity](decisions/macos-runner-capacity.md).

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
version. The planned linux-musl builds (0.3.0) use a pinned musllinux
container on the same terms. See
[vanilla runners](decisions/vanilla-runners.md).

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

### No timeout bumps, then a 1 s sleep in the Windows SSH test cleanup

- AGENTS.md (Code style): "No retries, `@Disabled` or timeout bumps for
  flaky tests; fix the mechanism."
- Dialog, 2026-12-13, asked whether a bounded wait in
  `SshGitServer.close()` fits that rule: "Investigate further first".
- Dialog, 2026-12-13, after file tracing proved the Windows kernel
  closes a dead git process's handle on `repo.git` 47 to 77 ms after
  it exits: "Screw windows. Raise an issue, but leave as is". Asked
  what happens when that known failure is the only red row, with the
  rule quoted: "Can we just thread sleep 1 s?"

**Resolution (owner, 2026-12-13):** a narrow exception, in test code
only. `SshGitServer.close()` sleeps a fixed 1 s, only on Windows and
only when the server started a git process
([#173](https://github.com/marvinformatics/libgit4j/pull/173)), and
[#182](https://github.com/marvinformatics/libgit4j/issues/182) records
the cause. It replaces "Investigate further first". The rule stands
otherwise; #173 names this as its second exception in AGENTS.md (Code
style), after runner capacity.

### Only the fix PR bypasses a red `main`, then three PRs bypass it

- 2026-12-12 resolution above: while `main` is red, "only the fix PR
  is merged, with admin bypass".
- Dialog, 2026-12-14, after `main` went red on Windows x86 with the
  #182 late-handle problem on a folder the 1 s grace does not cover,
  blocking #189, #190 and the brain PR #191 through the red-main gate:
  "Admin-bypass the three PRs".

**Resolution (owner, 2026-12-14):** a one-time exception for those
three PRs, none of them a fix for the red row. #189 and #190 merged
with admin bypass; #191 merges the same way once its review approves.
Windows stays as is, and the case belongs under
[#182](https://github.com/marvinformatics/libgit4j/issues/182). The
2026-12-12 resolution stands otherwise.

### Agent review before merging, or auto-merge on #196

- Dialog, 2026-12-21, asked whether to push the binding-list fix to
  #196's branch: "Commit and push (Recommended)". The option read: "One
  signed single-line commit on libgit2/v2.0.0, then watch CI and get a
  fresh-agent review. No merge without your word, since merging publishes
  2.0.0-1 to Central."
- 2026-12-21: "Enable auto merge+squash on 196"
- AGENTS.md (Code review): "Merge when the review is `APPROVE` and every
  CI check is green." The ruleset requires only the `ci` check, so
  auto-merge could merge, and publish to Central, before the fresh-agent
  review returned.
- Dialog, 2026-12-21, asked which wins for #196, with both quoted: "I
  already approved the pr".

**Resolution (owner, 2026-12-21):** for
[#196](https://github.com/marvinformatics/libgit4j/pull/196) only, the owner's own
approval stood in for the fresh-agent review (the manager's reading),
and the auto-merge order replaced "No merge without your word". #196
merged on green CI as f6fde46; the agent review returned `APPROVE`
afterwards, with no must-fix. The AGENTS.md rule stands for every other
PR. See [libgit2 versioning](decisions/libgit2-versioning.md).

## Changed, but not conflicts

These extend or adjust an earlier order without contradicting it.

- **No job waits on a cache miss, then one fill job on a miss.** Dialog,
  2026-12-13, Q4: "One cross-OS cache (Recommended)" ("On a miss each row
  fills itself, and the first to finish saves; no job waits for
  another."), after the owner's "Yes, same runner" had removed the
  warm-up jobs. Dialog, 2026-12-13, Q6, after three Central 429s, with
  that design named in the question: "One fill job, only on a miss
  (Recommended)". The owner changed the miss case knowingly: one Linux
  job fills and saves while the other rows wait; on a hit nothing waits,
  as before. See [Maven Central cache](decisions/maven-central-cache.md).

- **Every `libgit2/` change bumps the build, then rc.1-4 once.** Root
  AGENTS.md (Modules): "Any change under `libgit2/` must increment
  `<libgit2.build>`". Dialog, 2026-12-13, asked which version the
  snapshot-end PR releases to Central, with the exception named in the
  option ("the rule that every libgit2/ change bumps the number gets an
  exception"): "Renumber to rc.1-4". A one-time exception the owner set
  knowingly; the rule stands. See
  [snapshot phase](decisions/snapshot-phase.md).

- **Full JGit parity, then interactive rebase stops at #105.** Dialog,
  2026-12-12: "Full JGit parity first (Recommended)", from which the
  manager put interactive rebase (squash, fixup, reword, edit) in 0.3.0.
  2026-12-13: "For now, let's no implement interactive support"; asked
  what happens to #105's merged squash and fixup, the owner answered
  "Keep #105, nothing more (Recommended)". The owner narrowed the earlier
  decision, not reversed it: #105 ships in 0.3.0, with no further
  interactive work until the owner says so. See
  [one big release](decisions/one-big-release.md).
- **No retries, then one re-run of #110's fill step.** AGENTS.md (Code
  style): "No retries, `@Disabled` or timeout bumps for flaky tests; fix
  the mechanism." Dialog, 2026-12-12, after Maven Central rate-limited
  #110's CI fill step for more than 4.6 minutes even with #140's 10
  retries, asked how CI should handle that (options: "Google mirror
  fallback (Recommended)", "Longer waits", "Accept it"): the owner's order
  was "Try it now". The manager's reading: a one-off re-run of #110's
  failed job, an exception to the no-retries rule, which stands. The
  lasting answer is the owner's cache decision; see
  [Maven Central cache](decisions/maven-central-cache.md).
- **No retries, then one re-run on the first shared-cache run.** The
  same AGENTS.md rule. Dialog, 2026-12-13, after the first Main run
  with #148's shared cache found no saved cache, five OS rows each
  downloaded all 724 Maven files from Central at once, and Central
  rate-limited the Linux row (HTTP 429): "Re-run that job once
  (Recommended)", a one-off re-run of the failed linux-x86_64 job, an
  exception to the no-retries rule for this first cache switch only. It
  went unused: the next Main run, on ba86d2c, passed first.
- **Central, then GitHub Packages too.** 2026-12-10T09:24: "github release to
  generate jar releases targeting central"; 2026-12-11T15:09: "please
  manually release to ghrc for me"; 2026-12-11T17:04: "GitHub Packages and
  Central could happen in 2 steps that run in parallel". Central stays; GitHub
  Packages is added. See [Central and GitHub Packages](decisions/central-and-github-packages.md).
- **A fresh review of every PR, then the owner's approval carries over on
  #198.** AGENTS.md: "Merge when the review is `APPROVE` and every CI
  check is green." 2026-12-21: "198 is approved". Dialog, 2026-12-21,
  told that #198 had the owner's approval and green CI while a coding
  agent was still applying the review's should-fixes, and asked when to
  merge: "After the fixes (Recommended)". The option read: "Push the
  fixes when the agent reports, wait for green CI on them, then
  squash-merge; your approval carries over." For
  [#198](https://github.com/marvinformatics/libgit4j/pull/198) only: the
  fresh-agent review had already returned `APPROVE`, and the should-fix
  commits merged on green CI without a second review. Merged as 4fcec2f.
- **Green CI to merge, then a temporary macOS exception.** AGENTS.md: "Merge
  when the review is `APPROVE` and every CI check is green." 2026-12-11: "For
  now, feel free to merge if Mac failed due to lack of runners". This is a
  narrow, temporary exception the owner set on their own rule; see
  [macOS runner capacity](decisions/macos-runner-capacity.md).
- **One big 0.2.0, then 0.2.0 now and one big 0.3.0.** Dialog, 2026-12-11:
  "One big release", then "Release 0.2.0 now (Recommended)" ("Cut 0.2.0 from
  main today ... JGit parity moves to 0.3.0"). The one big release still
  holds; it moves to 0.3.0. See [one big release](decisions/one-big-release.md).
- **Same checksum files, then same checksum values.** 2026-12-12: "Must have
  same checksum and signatures", and "Fix rc.1-2 too" (re-upload it to match
  Central byte for byte). Then, after a probe showed that GitHub Packages
  computes its own checksums without a trailing newline: "Line ending on
  checksum been different, I can live with that. The important bit is the
  jars been exact copies". Artifacts and signatures stay byte-identical;
  checksums must match by value. See
  [identical artifacts and signatures](decisions/identical-artifacts-and-signatures.md).
- **Org ruleset, then per repo.** Dialog: "Try the ruleset (Recommended)";
  the free plan refused it, then 2026-12-10T14:51: "per repo it is".
- **Document what exists, then feature complete.** Dialog, 2026-12-10:
  "Document what exists"; 2026-12-11T15:32: "libgit4j must be feature
  complete, covering what libgit2 offers." Examples document the API as it
  grows; the scope grew.
