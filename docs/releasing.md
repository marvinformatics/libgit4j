---
title: Releasing
nav_order: 7
---

# Releasing
{: .no_toc }

1. TOC
{:toc}

---

{: .planned }
> No release workflow exists yet. This page describes the planned flow.

## Release flow

A GitHub release drives every publication:

1. A maintainer publishes a GitHub release.
2. The CI [platform matrix]({{ site.baseurl }}{% link architecture.md %}#platforms) runs
   the integration tests on each platform's runner against the pinned libgit2
   release (see [Building]({{ site.baseurl }}{% link building.md %}#prebuilt-libgit2)).
3. The release job packages every native classifier jar from that libgit2
   release with the API and bindings, signs all of them, and publishes them to
   Maven Central.
4. The documentation site and the release's Javadoc are published.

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
