---
type: decision
title: Every registry holds the same files, checksums and signatures
updated: 2026-12-12
sources:
  - owner 2026-12-12 "Release on central been identical is not enough. Must have same checksum and signatures"
  - owner dialog 2026-12-12 "Probe, then delete it (Recommended)"
  - owner dialog 2026-12-12 "Fix rc.1-2 too"
  - owner 2026-12-12 "Line ending on checksum been different, I can live with that. The important bit is the jars been exact copies"
  - https://github.com/marvinformatics/libgit4j/pull/19
  - https://github.com/marvinformatics/libgit4j/pull/31
---

# Every registry holds the same files, checksums and signatures

## Order

2026-12-12: "Release on central been identical is not enough. Must have same
checksum and signatures"

## Decision

- For each version, every registry (Central and GitHub Packages) holds
  byte-identical artifacts and `.asc` signatures, and checksums with the same
  values.
- Each version is signed exactly once. The signatures travel with the
  artifacts to every registry; no registry gets a second signing.
- A verification step compares artifacts and signatures byte for byte, and
  checksums by value, across registries.
- New versions write their Central checksum files in GitHub's format
  (lowercase, no trailing newline), so those match byte for byte too.

## The probe

Dialog, 2026-12-12, asked whether to find out from CI if GitHub Packages
keeps uploaded checksum files or computes its own, and whether it accepts new
files on an existing version: "Probe, then delete it (Recommended)".

Result (CI run 48909321037; the probe package was deleted afterwards):

- GitHub Packages ignores uploaded checksum files. It serves its own `.md5`,
  `.sha1` and `.sha256` for every file, lowercase with no trailing newline.
- It accepts new files on an existing version and refuses overwrites with
  409.

## Versions already out

Dialog, 2026-12-12: "Fix rc.1-2 too", choosing to delete rc.1-2 from GitHub
Packages and re-upload it to match Central byte for byte, newline-terminated
checksums included.

After the probe, asked about rc.1-2's Central checksum files, which end in a
newline forever: "Line ending on checksum been different, I can live with
that. The important bit is the jars been exact copies". That replaces the
delete-and-re-upload plan:

- **No deletions.**
- **rc.1-2:** add its `.asc` files on GitHub Packages. Its checksums match
  Central by value; only Central's trailing newline differs.
- **0.1.0:** add its `.asc` files on GitHub Packages, and publish it to
  Central for the first time, with the same single signing.
- **rc.1-1:** on Central only. It gets a GitHub Packages copy: Central's
  exact files plus `.asc`.
- **rc.1-3:** Main run 48909307494 published it under the flow before #31:
  signed on Central, and on GitHub Packages without `.asc`. Main run
  48912947131 added the `.asc` files to GitHub Packages; its compare passed
  and all eight files are identical on both (sha256 prefixes: jar
  5097117e5547, jar.asc 5d6a137211b2, pom e5e917ebbb20, pom.asc
  bca6d3404b43).
- **0.2.0:** published to both registries by release run 48912961281, the
  first release through the sign-once flow. All eight files (four artifacts,
  four `.asc`) are byte-identical, and compare passed with every checksum
  matching.

## Replaced

[Central and GitHub Packages](central-and-github-packages.md) promised only
"same bytes" for the artifacts, through #19's single source of files. This
decision extends the promise to the signatures and checksums and adds a check
that proves it.

## Status

Implemented in #31 (merged as f93d950):

- `publish.yml` signs each version once, and the `.asc` files travel with the
  artifacts;
- Central gets checksums in GitHub's format;
- `compare-registries.yml` checks files and signatures byte for byte and
  checksums by value, after every publish and by hand.

Planned: adding the missing GitHub Packages files for rc.1-1, rc.1-2 and
0.1.0, and 0.1.0 on Central for the first time. See the
[master plan](../plan/master-plan.md) and
[release and publish](../concepts/release-and-publish.md).
