---
type: decision
title: Snapshots to GitHub Packages only until 0.3.0's examples are done
updated: 2026-12-13
sources:
  - owner 2026-12-12 "Keep working with snapshots"
  - owner dialog 2026-12-12 "Both as snapshots"
  - https://github.com/marvinformatics/libgit4j/pull/66
  - https://github.com/marvinformatics/libgit4j/pull/85
  - https://github.com/marvinformatics/libgit4j/pull/86
  - https://github.com/marvinformatics/libgit4j/pull/96
  - https://github.com/marvinformatics/libgit4j/pull/107
  - owner 2026-12-13 "Why build 8 and 9? Do we have that many releases?"
  - owner dialog 2026-12-13 "Renumber to rc.1-4"
  - owner dialog 2026-12-13 "If no tasks left, merge 178"
  - owner 2026-12-13 "156 before 178"
  - owner 2026-12-13 "Why number of snapshots not going down?"
  - owner dialog 2026-12-13 "Delete after v0.3.0 (Recommended)"
---

# Snapshots to GitHub Packages only until 0.3.0's examples are done

## Orders

- 2026-12-12: "Keep working with snapshots until all examples we are going to
  implement are implemented. Publish snapshots to ghrc only."
- Dialog, 2026-12-12. Asked whether that covers libgit4j-libgit2 too, since
  the root AGENTS.md says "merging a new libgit4j-libgit2 version into main
  publishes it from main.yml" to Central and GitHub Packages, and the libssh2
  rebuild is such a version: "Both as snapshots". The option read:
  "libgit4j-libgit2 also becomes a snapshot (e.g. 2.0.0-rc.1-4-SNAPSHOT) on
  GitHub Packages only, and goes to Central with 0.3.0. Downside: GitHub
  Packages needs a token even for public packages, so every local and CI
  build would need GitHub credentials until then."

## Decision

- **The phase** lasts until every planned 0.3.0 example is implemented
  ([still needed for 0.3.0](../plan/master-plan.md#still-needed-for-030)).
- **During it**, both artifacts publish snapshots to GitHub Packages only,
  with nothing to Central:
  - libgit4j as `0.3.0-SNAPSHOT`, on each merge to `main`;
  - libgit4j-libgit2 as a snapshot of its next build, such as
    `2.0.0-rc.1-4-SNAPSHOT`.
- **Then**, through the
  [identical artifacts and signatures](identical-artifacts-and-signatures.md)
  flow, the phase ends with
  [#178](https://github.com/marvinformatics/libgit4j/pull/178), which
  releases libgit4j-libgit2 `2.0.0-rc.1-4`. The two still go to Central
  together: once no other 0.3.0 task is left, the docs PR
  [#156](https://github.com/marvinformatics/libgit4j/pull/156) (merged
  as d5dcab6), then a fix to #180's cache key (manager's order; #184,
  merged as acdbd8c), then #178, then the owner's `v0.3.0`, back to
  back. Asked on 2026-12-13
  when #178 should merge, given that it publishes libgit4j-libgit2 while
  0.3.0 still waits: "If no tasks left, merge 178". The tasks left then:
  the Windows SSH cleanup, the one-fill-job caching, #177, #172 and #176
  (manager's list). Then, also on 2026-12-13: "156 before 178".
- **Afterwards, the snapshots go** (owner, 2026-12-13). After "Why
  number of snapshots not going down?", asked whether the snapshots
  nothing will use after 0.3.0 should be deleted: "Delete after v0.3.0
  (Recommended)". Once `v0.3.0` is published and `main` no longer
  depends on any snapshot, an agent deletes libgit4j-libgit2
  `2.0.0-rc.1-4-SNAPSHOT`, `2.0.0-rc.1-5-SNAPSHOT`,
  `2.0.0-rc.1-7-SNAPSHOT` and `2.0.0-rc.1-8-SNAPSHOT`, and libgit4j-api
  and libgit4j-lfs `0.3.0-SNAPSHOT`, from GitHub Packages. Releases
  (libgit4j-libgit2 `2.0.0-rc.1-1` to `2.0.0-rc.1-4`, libgit4j 0.1.0,
  0.2.0 and 0.3.0) stay. Deleting is permanent. Done on 2026-12-13 by
  agent C, exactly those six; GitHub Packages keeps libgit4j-libgit2
  `2.0.0-rc.1-1` to `2.0.0-rc.1-4`, libgit4j-api 0.1.0, 0.2.0 and
  0.3.0, and libgit4j-lfs 0.3.0.
- **The release is renumbered to `2.0.0-rc.1-4`** (owner, 2026-12-13).
  Central has rc.1-1 to rc.1-3; builds 4 to 8 were snapshots only, one
  per change to the `libgit2/` packaging. Asked which version the
  snapshot-end PR releases to Central: "Renumber to rc.1-4". The option
  read: "No gap on Central, but rc.1-4 sorts below the rc.1-8-SNAPSHOT
  already on GitHub Packages, and the rule that every libgit2/ change
  bumps the number gets an exception." The snapshots `4-SNAPSHOT` to
  `8-SNAPSHOT` on GitHub Packages were never released. Before that, the
  owner asked: "Why build 8 and 9? Do we have that many releases? Since
  when?"
- **Cost:** GitHub Packages needs a token even for public packages, so every
  local and CI build needs GitHub credentials during the phase. The
  repository is declared in `.mvn/settings.xml`, which keeps Maven's
  origin-bound credentials and gives no warning
  ([#85](https://github.com/marvinformatics/libgit4j/pull/85)). Registry
  calls honour a 429's `Retry-After`, bounded to 5 minutes per request
  ([#86](https://github.com/marvinformatics/libgit4j/pull/86)).
- **Who and when:** agent A owns the CI change, and it lands before the
  libssh2 `libgit2/` PR ([SSH through libssh2](ssh-libssh2.md)).

## Replaced, for the phase

- The release cycles in [libgit2 versioning](libgit2-versioning.md) and the
  root AGENTS.md, Modules: merging a new libgit4j-libgit2 version publishes
  it to Central and GitHub Packages. The owner resolved that clash in the
  dialog above; see [conflicts.md](../conflicts.md).
- Root AGENTS.md, Modules: `compare-registries.yml` checking both registries,
  and the `libgit2-v<version>` GitHub release meaning "on Central".
- Root AGENTS.md, Build and test: the api resolving libgit4j-libgit2 from
  Maven Central, and the warm-up being the only step that talks to Central.

Agent A's CI PR updates the root AGENTS.md and `docs/` for the phase.

## Status

Live on `main` since
[#66](https://github.com/marvinformatics/libgit4j/pull/66) merged as
a2b990e. The first libgit4j-libgit2 snapshot is agent C's bindings PR,
[#82](https://github.com/marvinformatics/libgit4j/pull/82), merged as
eb87b0f, which put `main` on `2.0.0-rc.1-4-SNAPSHOT`. #82's own Main run
(48979055974) was cancelled; the first deploy came from #93's Main run
48979120459 on c609f4f, which put libgit4j-libgit2 `2.0.0-rc.1-4-SNAPSHOT`
and libgit4j-api `0.3.0-SNAPSHOT` on GitHub Packages, verified by a
consumer with an empty `~/.m2`. Agent A's libssh2 PR,
[#96](https://github.com/marvinformatics/libgit4j/pull/96), merged and put
`main` on `2.0.0-rc.1-5-SNAPSHOT`. Main run 48993098998 deployed only
libgit4j-libgit2 `2.0.0-rc.1-5-SNAPSHOT` (build
`2.0.0-rc.1-5-20261212.165923-1`); its libgit4j-api snapshot deploy failed
on a Maven Central 429, because the deploy job resolved
`maven-source-plugin` from Central. Main run 49001117778 on cff189b
([#107](https://github.com/marvinformatics/libgit4j/pull/107)) then
deployed libgit4j-api `0.3.0-SNAPSHOT` build 7 (`20261212.173129`) and
libgit4j-lfs `0.3.0-SNAPSHOT` build 1 (`20261212.173142`), lfs's first. It
still resolved the release plugins from Central;
[#114](https://github.com/marvinformatics/libgit4j/pull/114) fixes that.
The musl PR follows at
`2.0.0-rc.1-6-SNAPSHOT`, then the generator PR at `2.0.0-rc.1-7-SNAPSHOT`.
The combined images PR,
[#175](https://github.com/marvinformatics/libgit4j/pull/175), merged at
`2.0.0-rc.1-8-SNAPSHOT` as 84d74b9. The phase ended with
[#178](https://github.com/marvinformatics/libgit4j/pull/178), merged as
dbffaf7, whose `main` run released `2.0.0-rc.1-4` to Central and
GitHub Packages on 2026-12-13. `v0.3.0` followed the same day, and
the six snapshot versions were then deleted from GitHub Packages.

## Proof run

[#66](https://github.com/marvinformatics/libgit4j/pull/66)'s proof was a
throwaway PR building a `4-SNAPSHOT`,
[#74](https://github.com/marvinformatics/libgit4j/pull/74), closed after it
passed all 27 checks, the native builds and the offline test rows included.
