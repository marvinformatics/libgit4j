---
title: Releasing
nav_order: 7
---

# Releasing
{: .no_toc }

1. TOC
{:toc}

---

## Release flow

libgit4j-libgit2 and libgit4j are released separately, with independent
versions; see
[Two release cycles]({{ site.baseurl }}{% link building.md %}#two-release-cycles).

libgit4j-libgit2 is released by merging a new `<libgit2.version>` or
`<libgit2.build>` into `main`: `.github/workflows/build.yml` builds and tests
it on every platform, signs the jar it tested and publishes it to Maven
Central, creates the `libgit2-v<version>` GitHub release, and opens a pull
request that moves libgit4j to it and to its next patch version.

libgit4j is released by publishing a GitHub release tagged `v<major>.<minor>.<patch>`:

1. `.github/workflows/release.yml` rejects any other tag.
2. The CI [platform matrix]({{ site.baseurl }}{% link architecture.md %}#platforms) runs
   every test on each platform's runner against the libgit4j-libgit2 in
   `<libgit4j-libgit2.version>`.
3. The deploy job signs the API with `-Drevision=<version>`, publishes it to
   Maven Central and attaches the jars to the release.

A release is not published unless every platform in the matrix passed.

## Documentation

`.github/workflows/docs.yml` builds this site from `docs/` and deploys it to
GitHub Pages on a push to `main` that changes `docs/` or the workflow, and on a
manual run; pull requests only build it, as a check. Publishing on releases
comes with the aggregated Javadoc, at
[`/libgit4j/api/`]({{ site.baseurl }}{% link api/index.md %}), once the Maven
build exists.

## Dependency updates

- Dependabot opens PRs for Maven dependencies and GitHub Actions.
- libgit2 is not a Maven dependency, so a scheduled workflow bumps it instead;
  see [libgit2 updates]({{ site.baseurl }}{% link building.md %}#libgit2-updates).
- Consumers depend on libgit4j through a version property, so their own
  Dependabot picks up new releases.
