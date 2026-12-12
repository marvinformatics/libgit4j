---
type: decision
title: One Maven repository cache keyed on the pom.xml hash, no Central mirror
updated: 2026-12-12
sources:
  - owner dialog 2026-12-12 "Try it now"
  - owner 2026-12-12 "Make sure GHA in the project heavily cache central"
  - owner dialog 2026-12-12 "One single cache shared by all builds based on pom.xm hash."
  - owner dialog 2026-12-12 "Yes, 4 rows (Recommended)"
  - owner dialog 2026-12-12 "No"
  - https://github.com/marvinformatics/libgit4j/pull/110
  - https://github.com/marvinformatics/libgit4j/pull/140
---

# One Maven repository cache keyed on the pom.xml hash, no Central mirror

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

## Decision

- **"Try it now"**, the manager's reading: a one-off re-run of #110's
  failed job, an exception to the no-retries rule; see
  [conflicts.md](../conflicts.md).
- **One cache** (Q1, the manager's reading of the owner's answer): one
  Maven repository cache keyed on the `pom.xml` hash, shared by every
  build, every OS family, PRs and `main` alike.
- **Any build that misses saves it.** This replaces AGENTS.md's "Only
  `main` saves caches"; the question named that rule, so it is the
  owner's informed change. GitHub scopes a cache saved from a PR to that
  PR, so other PRs see only `main`'s.
- **Fewer Central fetches after a merge** (Q2, the owner's "Yes, 4 rows
  (Recommended)"). Q2 assumed per-family caches, which Q1's single cache
  removes. The manager's reading: Q2's intent was fewer Central fetches
  after a merge, so with one shared cache, on `main` only the job that
  saves the cache fills it, and the other rows wait for it or restore it.
  That serves Q2's intent more strongly than four rows. If agent A finds
  something OS-specific that forces per-family caches, Q2's four-row form
  applies as answered (only the four saving rows fetch, the two aarch64
  rows reusing what their family saved), and the manager takes it to the
  owner first.
- **No mirror** (Q3, the owner's): CI does not fall back to Google's copy
  of Maven Central after a 429. This closes the throttling question.
- **Who and when:** agent A, who updates the root AGENTS.md in the
  implementing PR.

## Replaced

- The root AGENTS.md, Build and test: "Only `main` saves caches, from one
  job per cache key."
- The per-family Maven repository caches that only `main` saved
  ([CI and caching](../concepts/ci-and-caching.md)); that page changes
  when agent A's PR lands.

See [CI and caching](../concepts/ci-and-caching.md) and
[full suite on main](full-suite-on-main.md).
