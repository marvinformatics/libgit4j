---
type: decision
title: One cross-OS Maven repository cache keyed on the pom.xml hash, no Central mirror
updated: 2026-12-13
sources:
  - owner dialog 2026-12-12 "Try it now"
  - owner 2026-12-12 "Make sure GHA in the project heavily cache central"
  - owner dialog 2026-12-12 "One single cache shared by all builds based on pom.xm hash."
  - owner dialog 2026-12-12 "Yes, 4 rows (Recommended)"
  - owner dialog 2026-12-12 "No"
  - owner dialog 2026-12-13 "One cross-OS cache (Recommended)"
  - owner dialog 2026-12-13 "Own per-OS cache (Recommended)"
  - https://github.com/marvinformatics/libgit4j/pull/110
  - https://github.com/marvinformatics/libgit4j/pull/140
  - https://github.com/marvinformatics/libgit4j/pull/148
  - owner dialog 2026-12-13 "One fill job, only on a miss (Recommended)"
  - owner 2026-12-13 "Make sure to cache mvnw download too"
  - https://github.com/marvinformatics/libgit4j/pull/180
  - https://github.com/marvinformatics/libgit4j/pull/184
---

# One cross-OS Maven repository cache keyed on the pom.xml hash, no Central mirror

## Orders

2026-12-12, owner dialog. Question: "Maven Central rate-limited (HTTP 429)
the SSH keys PR #110's CI fill step for more than 4.6 minutes, even after
#140 raised Maven to 10 retries. It only failed because it needed two new
test dependencies not yet in the cache. How should CI handle Central
throttling a runner for that long?" Options: "Google mirror fallback
(Recommended)", "Longer waits (15 s interval, about 14 min)", "Accept it".
Answer: "Try it now".

2026-12-12: "Make sure GHA in the project heavily cache central"

2026-12-12, owner dialog.

Q1: "Agent A measured CI's Maven Central traffic. With a warm cache, a
fill makes 0 Central requests. The one exposure: a PR that adds
dependencies (SSH keys PR #110 added 15 files, about 12 MB) fetches them
from Central on every run until merge, because AGENTS.md says only main
saves caches. That's where the 429 hit. Should PRs save their own
caches?" Options: "Delta cache (Recommended)", "Full PR cache", "Keep
main-only". Answer: "One single cache shared by all builds based on
pom.xm hash."

Q2: "After a merge that adds dependencies, all 6 main rows fetch the new
files from Central, from 6 different runner IPs. Should only the 4 rows
that save caches fetch, with the 2 aarch64 rows reusing what their family
saved?" Answer: "Yes, 4 rows (Recommended)".

Q3: "The first fetch of a new dependency can still get a 429 on a
throttled runner. Should CI fall back to Google's official copy of Maven
Central (maven-central.storage-download.googleapis.com) after a 429?"
Answer: "No".

2026-12-13, owner dialog, after the manager had resolved Q1 against Q2
without asking and a brain review flagged it.

Q4: "Two of your caching answers pull apart, and I resolved them myself
without asking, which I shouldn't have. You said "One single cache shared
by all builds based on pom.xm hash" and also "Yes, 4 rows": only the 4
rows that save per-OS-family caches fetch from Central after a merge, and
the 2 ARM rows reuse their family's cache. One shared cache has no
families, and making other rows wait for one saving job brings back the
warm-up job you removed ("Yes, same runner"). Also, GitHub doesn't share
caches across Linux, macOS and Windows by default; it needs a cross-OS
archive option. Which do you want?" Options: "One cross-OS cache
(Recommended)": "a single cache keyed on the pom.xml hash, restored by
every row on every OS. On a miss each row fills itself, and the first to
finish saves; no job waits for another. Falls back to per-family if the
cross-OS archive doesn't work."; "One cache per OS family". Answer: "One
cross-OS cache (Recommended)".

Q5: "For the one cross-OS Maven cache: everything in it is the same on
every OS except jextract, the binding generator, which is downloaded per
platform (5 archives, about 234 MB in all). It's only needed by the jobs
that rebuild libgit2; normal api builds never use it. Where should
jextract live?" Options: "Own per-OS cache (Recommended)": "the shared
cache holds only the Maven repository, and jextract goes in a small
per-platform cache restored only by the libgit2 jobs."; "Inside the one
cache". Answer: "Own per-OS cache (Recommended)".

2026-12-13, owner dialog. Q6: "Maven Central rate-limited (HTTP 429) our
CI three times today: on #166, on #176 and on main. That happens when a
pom change misses the shared Maven cache: each of the ~17 jobs then
downloads the missing files from Central at once, which is the design
you chose (no warm-up job, no job waits for another, no Central mirror).
How should CI handle a cache miss?" Answer: "One fill job, only on a
miss (Recommended)": "A quick check first sees whether the cache key
exists. On a hit (most runs) nothing changes and no job waits. On a
miss, one Linux job downloads and saves, and the other rows wait for
it, then build offline."

2026-12-13: "Make sure to cache mvnw download too"

## Decision

- **"Try it now"**, the manager's reading: a one-off re-run of #110's
  failed job, an exception to the no-retries rule; see
  [conflicts.md](../conflicts.md).
- **One cross-OS cache** (Q1 and Q4, the owner's): one Maven repository
  cache keyed on the hash of every `**/pom.xml` (which pom files is agent
  A's call), restored by every row on every OS, PRs and `main` alike. If
  the cross-OS archive doesn't work, it falls back to one cache per OS
  family.
- **On a hit, no job waits** (Q4): every row restores the cache and
  builds.
- **On a miss, one fill job** (Q6, the owner's, replacing Q4's miss
  case): a quick check first sees whether the cache key exists; on a
  miss, one Linux job downloads and saves, and the other rows wait for
  it, then build offline. Done in
  [#180](https://github.com/marvinformatics/libgit4j/pull/180), merged
  as 7ecaee5, agent C.
- **The wrapper too** (owner, "Make sure to cache mvnw download too"):
  in that design the Maven wrapper's distribution download is cached
  and filled the same way as the Maven repository, so no row downloads
  it on a hit (manager's reading). #180 keeps it in the same cross-OS
  cache entry as the Maven repository.
- **Pruning waits a day:** a superseded key is deleted on `main` a day
  after the newer key was created, so a run that looked up the old key
  before a pom change merged can still restore it (#180).
- **An assembled libgit4j-libgit2 gets its own key** (manager's
  order, after #178's review found #180's key ignored it): the key
  ends in `-assembled` when the run assembles the libgit4j-libgit2 the
  api depends on, set by every Maven job in a run that can assemble,
  so after #178's merge run the `v0.3.0` release and later offline
  builds still find `2.0.0-rc.1-4`. Prune treats the suffix like any
  key. Done in
  [#184](https://github.com/marvinformatics/libgit4j/pull/184), merged
  as acdbd8c, agent C, proven on a throwaway draft, #185, now closed.
- **A manual Release run** fills the cache for itself and saves
  nothing, so an old tag's key never lands on `main` (#180).
- **The fill job saves it on a miss**, on pull requests and `main`
  alike (Q6 for the fill job; Q1 for pull requests and `main` alike).
  This replaces AGENTS.md's "Only `main` saves caches"; Q1
  named that rule, so it is the owner's informed change. GitHub scopes a
  cache saved from a PR to that PR, so other PRs see only `main`'s.
- **Cross-OS constraints:** the cache is saved and restored with
  `enableCrossOsArchive`, and the Maven repository sits at a
  workspace-relative path, because Windows' `~/.m2` is on another drive
  than the workspace.
- **jextract in its own per-OS cache** (Q5, the owner's): the shared
  cache holds only the Maven repository; jextract, downloaded per
  platform (5 archives, about 234 MB), goes in a small per-platform cache
  restored only by the jobs that rebuild libgit2.
- **The api rows restore jextract too while libgit4j-libgit2 is
  unpublished** (manager's decision, deviating from the owner's Q5
  answer): in that phase the api rows build libgit2 themselves, so they
  need jextract too. The owner was told on 2026-12-13.
- **No mirror** (Q3, the owner's): CI does not fall back to Google's copy
  of Maven Central after a 429. This closes the throttling question.
- **Who and when:** agent A, who updates the root AGENTS.md in the
  implementing PR. Done in
  [#148](https://github.com/marvinformatics/libgit4j/pull/148), merged as
  dc454c0, keyed on every `pom.xml`, the `.mvn` config and the
  `setup-build` action; the wider key inputs were left to agent A. See
  [CI and caching](../concepts/ci-and-caching.md).

## Replaced

- Q4's miss case, "On a miss each row fills itself, and the first to
  finish saves; no job waits for another", replaced by Q6's one fill job
  on a miss; see [conflicts.md](../conflicts.md).
- Q2's "Yes, 4 rows (Recommended)": only the four rows that save
  per-family caches fetch after a merge, the two aarch64 rows reusing
  their family's. Superseded by the owner's Q4 answer; see
  [conflicts.md](../conflicts.md).
- The root AGENTS.md, Build and test: "Only `main` saves caches, from one
  job per cache key."
- The per-family Maven repository caches that only `main` saved
  ([CI and caching](../concepts/ci-and-caching.md)).

See [CI and caching](../concepts/ci-and-caching.md) and
[full suite on main](full-suite-on-main.md).
