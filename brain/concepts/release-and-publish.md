---
type: concept
title: Releasing and publishing
updated: 2026-12-21
sources:
  - https://github.com/marvinformatics/libgit4j/pull/2
  - https://github.com/marvinformatics/libgit4j/pull/6
  - https://github.com/marvinformatics/libgit4j/pull/17
  - https://github.com/marvinformatics/libgit4j/pull/19
  - https://github.com/marvinformatics/libgit4j/pull/29
  - https://github.com/marvinformatics/libgit4j/pull/31
  - owner dialog 2026-12-10 on the release signing key
  - docs/releasing.md
  - owner dialog 2026-12-13 "0.4.0-SNAPSHOT (Recommended)"
  - owner dialog 2026-12-13 "Fix the check, then re-run (Recommended)"
  - https://github.com/marvinformatics/libgit4j/pull/188
  - https://github.com/marvinformatics/libgit4j/pull/196
---

# Releasing and publishing

Two independent release cycles.

## libgit4j-libgit2

1. A PR changes `libgit2/` and bumps `<libgit2.version>` or `<libgit2.build>`
   ([libgit2 versioning](../decisions/libgit2-versioning.md)). CI builds
   libgit2 on six runners, assembles the jar once and tests it everywhere.
2. Merging it runs `main.yml`: it signs and publishes exactly the tested jar
   through `publish-to-central.sh` (Central Publisher API), creates the
   `libgit2-v<version>` GitHub release from the jar on Central, and opens a
   PR, as `marvinformatics[bot]`, moving the api to it and to the next
   libgit4j patch ([org bot](../decisions/org-bot.md)).
3. Each step skips when already done, so a failed run is fixed by re-running.

`libgit2-v<version>` means "on Central"; CI checks the release instead of
asking Central, which rate-limits runners.

## libgit4j

1. Publish a GitHub release `v<major>.<minor>.<patch>`.
2. `release.yml` runs the full matrix, builds the api jar, sources, Javadoc
   and consumer POM, and publishes them with `publish-to-central.sh`; only
   then does it attach the jars to the release.
3. A run by hand with a tag publishes an existing release again, after
   checking the tag's release and `ci` check.

## Both registries (#19, #31)

- A state step probes both registries once and picks the files' source:
  Central if it has the version, else GitHub Packages, else this run's build
  (#19). Since #188, `central-state.sh` asks Central's authenticated
  Publisher API rather than the public directory, and a by-hand Release
  run takes its scripts from `main`.
- `publish.yml`, called by `main.yml` and `release.yml`, signs once (#31):
  - `sign` takes the files from that source with any `.asc` they have, signs
    only what lacks a signature, verifies all four against the release key,
    and hands the eight files to both registry jobs;
  - `central` verifies but never signs, writes `.md5`, `.sha1` and `.sha256`
    in GitHub's format, and waits until `repo1.maven.org` serves the version;
  - `github-packages` deploys what the registry lacks, adds missing `.asc`
    files, and fails unless it serves all eight files byte for byte;
  - `compare` (`compare-registries.yml`, also runnable by hand) fails unless
    files and signatures are byte-identical on both registries and every
    checksum matches by value.
- So a version reaches its second registry as the first one's bytes and
  signatures, never as a rebuild or a second signing
  ([Central and GitHub Packages](../decisions/central-and-github-packages.md),
  [identical artifacts and signatures](../decisions/identical-artifacts-and-signatures.md)).
- Reading GitHub Packages needs a `read:packages` token.
- The release key is the owner's ed25519 key (dialog, 2026-12-10); its public
  half is fetched from `keys.openpgp.org` (#31).

## State on 2026-12-21

- Every release goes to both Central and GitHub Packages. Central accepts
  uploads again: the org got extra limits ("We got extra limits on central.
  Release central and ghrc"). Central has also enforced monthly
  publishing limits since 2026-10-01; December up to 2026-12-14 was about 8
  releases and 135 MB against a public guide of about 7 releases and
  78 MB. That figure stops at 2026-12-14: libgit4j-libgit2 `2.0.0-1`,
  released on 2026-12-21, is one more release on top of it, its size
  not counted here. Going over starts a 30-day grace period. The real limits are
  only in the owner's Usage Center, open for the owner in the
  [master plan](../plan/master-plan.md#open-questions).
- libgit4j-libgit2:
  - rc.1-1: on Central only.
  - rc.1-2: on both registries; GitHub Packages lacks its `.asc` files. Its
    checksums match Central by value; only Central's trailing newline
    differs, which the owner accepted.
  - rc.1-3: Main run 48909307494 (on 71196cc) published it under the flow
    before #31, with the `libgit2-v2.0.0-rc.1-3` release: signed on Central,
    and on GitHub Packages without `.asc`. Main run 48912947131 added the
    `.asc` files to GitHub Packages; its compare passed and all eight files
    are identical on both.
  - rc.1-4: released by #178's Main run 49173864970 (attempt 2, after
    a Central 429) to both registries, with the `libgit2-v2.0.0-rc.1-4`
    release and `compare-registries` green.
  - 2.0.0-1, libgit2 2.0.0 final
    ([#196](https://github.com/marvinformatics/libgit4j/pull/196), f6fde46):
    released on 2026-12-21 by Main run 50841150371. One job signed it
    once for every registry, both publish jobs passed, the comparison
    of Central and GitHub Packages passed, and the `libgit2-v2.0.0-1`
    release has 10 assets. The bot then opened
    [#198](https://github.com/marvinformatics/libgit4j/pull/198), moving the api
    to it; merged as 4fcec2f.
- libgit4j:
  - 0.1.0: on GitHub Packages only, with no `.asc`.
  - 0.2.0: cut from `main` at 3b5dd1a against rc.1-2. Published to both by
    release run 48912961281: all eight files byte-identical, compare passed
    with every checksum matching. The first publish run failed
    when the package job's `wget` of `apache-maven-4.0.0-rc-7-bin.zip`
    failed; #31 makes the package job restore the wrapper from the cache.
  - 0.3.0: tagged on 09b4f37, on both registries. The release run
    49184975051 published libgit4j-lfs, but it and a Release run by
    hand, 49187935889, stopped at the probe that asks Central whether
    libgit4j-api exists, after about 4 minutes of HTTP 429, so the api
    was never uploaded. The owner chose "Fix the check, then re-run
    (Recommended)": #188 (76179d4) moved the probes to the Publisher
    API, and the by-hand Release run 49196800610 published libgit4j-api
    0.3.0 with no 429s and `compare-registries` green; the api jars are
    attached to the release. Central served both poms on 2026-12-13.
  - 0.4.0: tagged on 97f3ed2, on both registries, against
    libgit4j-libgit2 `2.0.0-1` (owner's "Merge 202 when ready, then
    release"). Release run 50865680278's first attempt published
    nothing: the macos-aarch64 test job never got a runner and was
    cancelled. `macos-runner-retry.yml` re-ran it, and the second
    attempt built and tested every platform, signed once, published
    libgit4j-api and libgit4j-lfs to Central and GitHub Packages and
    attached 6 files to the release. The comparison passed for
    libgit4j-api; for libgit4j-lfs it failed only on a Central HTTP 429,
    and the manager's by-hand `compare-registries.yml` run 50872901827
    passed. Central serves both poms.
- GitHub releases: `libgit2-v2.0.0-rc.1-1` to `-rc.1-4`,
  `libgit2-v2.0.0-1`, `v0.1.0`,
  `v0.2.0`, `v0.3.0`, `v0.4.0`.
- `main` is on `0.5.0-SNAPSHOT`
  ([#203](https://github.com/marvinformatics/libgit4j/pull/203) (20866b8);
  owner's "0.5.0-SNAPSHOT (Recommended)": "Next minor, as after 0.3.0.
  One small PR changing <revision>, reviewed and merged."). Nothing
  moves it after a `v*` release; after 0.2.0, 0.3.0
  ([#190](https://github.com/marvinformatics/libgit4j/pull/190)) and 0.4.0 a PR
  did, each time to the version the owner named.
  [#204](https://github.com/marvinformatics/libgit4j/pull/204) (a735c1d), found by
  #203's reviewer, pointed the README's dependency at 0.4.0.
- The first consumer is on libgit4j 0.3.0 from Maven Central, with no
  gaps left.
- To do in a later PR, from #189's review: `publish-to-central.sh` sets
  one trap that also removes the `bundle` temp directory.
- GitHub Packages computes its own `.md5`, `.sha1` and `.sha256` (lowercase,
  no trailing newline), ignores uploaded ones, accepts new files on an
  existing version, and refuses overwrites with 409.
- Planned, with no deletions:
  - rc.1-1 gets a GitHub Packages copy: Central's exact files plus `.asc`;
  - rc.1-2 and 0.1.0 get their `.asc` files on GitHub Packages;
  - 0.1.0 is published to Central for the first time, with the same single
    signing.

See the [master plan](../plan/master-plan.md) milestones.
