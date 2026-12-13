---
type: decision
title: 0.1.0, 0.2.0 from main as it stood, then JGit parity as one big 0.3.0
updated: 2026-12-13
sources:
  - owner dialog 2026-12-10 "v0.1.0 after #15"
  - owner dialog 2026-12-11 "One big release"
  - owner dialog 2026-12-11 "Release 0.2.0 now (Recommended)"
  - owner dialog 2026-12-12 "After the next PR (Recommended)"
  - owner dialog 2026-12-12 "Full JGit parity first (Recommended)"
  - https://github.com/marvinformatics/libgit4j/pull/20
  - https://github.com/marvinformatics/libgit4j/pull/29
  - owner dialog 2026-12-13 "Both security fixes, not -i (Recommended)"
  - owner 2026-12-13 "For now, let's no implement interactive support"
  - owner dialog 2026-12-13 "Keep #105, nothing more (Recommended)"
---

# 0.1.0, 0.2.0 from main as it stood, then JGit parity as one big 0.3.0

## Orders

- Dialog, 2026-12-10, on the first libgit4j release: "v0.1.0 after #15
  (Recommended)".
- Dialog, 2026-12-11, "How should the API phases be released?": "One big
  release".
- Dialog, 2026-12-11, asked whether to cut a release now, since the write API
  was only on `main` and JGit parity was not reached: "Release 0.2.0 now
  (Recommended)". The chosen option read: "Cut 0.2.0 from main today (write
  and read sides, NIO, publishing) and publish it to GitHub Packages. JGit
  parity moves to 0.3.0."
- Dialog, 2026-12-12, told that every item on the JGit-parity list for 0.3.0
  is merged (branches, tags, checkout and reset, merge, cherry-pick, revert,
  rebase, stash, reflog, ls-remote and push options), SSH comes through
  rc.1-3, interactive rebase is not included, and one small Windows
  error-mapping PR is still coming: "After the next PR (Recommended)". The
  chosen option read: "Wait for the last error-mapping PR, about an hour,
  then cut v0.3.0 to Central and GitHub Packages with signatures checked on
  both." The question's "JGit-parity list" was the manager's wording and
  narrower than the owner's order.
- Dialog, 2026-12-12, asked which wins, since `docs/coming-from-jgit.md`
  still listed JGit tasks libgit2 can do as "Not supported yet": "Full JGit
  parity first (Recommended)". The option read: "0.3.0 waits until every
  JGit example libgit2 can do works. The coding agent works through that
  list, one PR at a time, before the release. That's more PRs and some
  hours."

## How it is applied

- v0.1.0 (the clone-and-checkout API) was released on GitHub on 2026-12-11.
- 0.2.0 was cut from `main` at 3b5dd1a, against libgit4j-libgit2 rc.1-2:
  the write and read sides, the NIO-only code, and publishing to GitHub
  Packages. It goes to Central too, since "Release central and ghrc" (see
  [Central and GitHub Packages](central-and-github-packages.md)). `main`
  then moved to `0.3.0-SNAPSHOT` (#29).
- 0.3.0 is now the one big release, with no intermediate API releases
  before it: JGit parity ([feature complete](feature-complete.md)),
  interactive rebase included. `v0.3.0` is cut once every JGit task libgit2
  can do works, against the libssh2 build of libgit4j-libgit2
  ([SSH through libssh2](ssh-libssh2.md)), and goes to Central and GitHub
  Packages with signatures checked on both, together with that
  libgit4j-libgit2, `2.0.0-rc.1-4`: once no other 0.3.0 task is left,
  the docs PR #156 (merged as d5dcab6), then a fix to #180's cache key
  (manager's order; #184, merged as acdbd8c), then #178, which ends
  the snapshot phase, then the
  owner's `v0.3.0`, back to back ("If no tasks left, merge 178" and
  "156 before 178"; [snapshot phase](snapshot-phase.md)). #40 to #49
  are merged; the remaining tasks from `docs/coming-from-jgit.md`
  follow one PR at a time. The master plan's
  [0.3.0 work list](../plan/master-plan.md#still-needed-for-030) tracks them.
- **Interactive rebase is in 0.3.0** (manager's decision, 2026-12-12, based
  on "Full JGit parity first"). "Deferred" came from the "After the next PR"
  order, which that answer superseded. Full parity means every JGit task
  libgit2 can do, and JGit has interactive rebase. So squash, fixup, reword
  and edit are in if they can be built on libgit2's rebase API; only exec is
  out. libgit2's rebase plan only creates pick steps and runs no commands, so
  exec would mean libgit4j running arbitrary shell commands, out of scope
  like external diff and merge tools. Squash and fixup on the core API are
  done (#105). The owner narrowed this on 2026-12-13 (below).
- **Interactive rebase narrowed to #105** (owner, 2026-12-13): "For now,
  let's no implement interactive support". Asked what happens to what
  #105 already merged: "Keep #105, nothing more (Recommended)". Squash and
  fixup on the core Rebase API stay and ship in 0.3.0; no further
  interactive work (no facade `rebase -i`, no todo editing, no reword or
  edit) until the owner says so. This narrows the decision above; it
  does not reverse it.
- **Both security follow-ups, not the facade's `rebase -i`** (owner,
  2026-12-13). Question: "For the 0.3.0 release (the one the first
  consumer waits for), three items are still open. Interactive rebase
  (rebase -i) in the Git facade. Security follow-up 1: RemoteCallbacks
  collects the server's progress text in an unbounded buffer, so a
  hostile server could fill memory. Security follow-up 2: libgit2 can
  remove its working directory. Which of these must land before 0.3.0?
  Musl builds and the generator PR are already planned for 0.3.0."
  Answer: "Both security fixes, not -i (Recommended)": both fixes land
  before 0.3.0, in one PR (manager's decision), and `rebase -i` in the
  [Git facade](git-facade.md) is not in 0.3.0.
- libgit4j-libgit2 keeps its own cycle; see
  [libgit2 versioning](libgit2-versioning.md).

## Replaced

- "One big release" as 0.2.0; it now applies to 0.3.0 (see
  [conflicts.md](../conflicts.md)).
- "After the next PR": cutting 0.3.0 once #50 merges. "Full JGit parity
  first" supersedes it (see [conflicts.md](../conflicts.md)).
