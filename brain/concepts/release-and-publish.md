---
type: concept
title: Releasing and publishing
updated: 2026-12-12
sources:
  - https://github.com/marvinformatics/libgit4j/pull/2
  - https://github.com/marvinformatics/libgit4j/pull/6
  - https://github.com/marvinformatics/libgit4j/pull/17
  - https://github.com/marvinformatics/libgit4j/pull/19
  - docs/releasing.md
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

## GitHub Packages (#19)

- A state step probes both registries once and picks the files' source:
  Central if it has the version, else GitHub Packages, else this run's build.
- `central` and `github-packages` are sibling jobs. Each runs only when its
  registry lacks the version, takes the files from that source, and can be
  re-run alone. The GitHub release and `attach` use the same source.
- So a version reaches its second registry as the first one's bytes, never as
  a rebuild ([Central and GitHub Packages](../decisions/central-and-github-packages.md)).
- Reading GitHub Packages needs a `read:packages` token.
- Planned: every registry also gets the same `.asc` signatures from one
  signing, and checksums equal by value, checked across registries
  ([identical artifacts and signatures](../decisions/identical-artifacts-and-signatures.md)).

## State on 2026-12-12

- Every release goes to both Central and GitHub Packages. Central accepts
  uploads again: the org got extra limits ("We got extra limits on central.
  Release central and ghrc").
- Central: libgit4j-libgit2 rc.1-1 and rc.1-2.
- GitHub releases: `libgit2-v2.0.0-rc.1-1`, `libgit2-v2.0.0-rc.1-2`, `v0.1.0`,
  `v0.2.0`. The v0.2.0 publish run failed, so its artifacts are in no
  registry yet.
- GitHub Packages: libgit4j-api 0.1.0, with no `.asc`; rc.1-1 and rc.1-2
  copied from Central after #19. rc.1-2 there has no `.asc`. Its checksums
  match Central by value; only Central's trailing newline differs, which the
  owner accepted.
- GitHub Packages computes its own `.md5`, `.sha1` and `.sha256` (lowercase,
  no trailing newline), ignores uploaded ones, accepts new files on an
  existing version, and refuses overwrites with 409.
- Not published yet: rc.1-3 (its run was cancelled) and 0.2.0 (the v0.2.0
  run failed before building). Both wait for the sign-once flow of
  [identical artifacts and signatures](../decisions/identical-artifacts-and-signatures.md).
  That flow also adds the missing `.asc` files to 0.1.0 and rc.1-2, with no
  deletions, and puts 0.1.0 on Central.

See the [master plan](../plan/master-plan.md) milestones.
