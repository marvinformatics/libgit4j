---
layout: default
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
2. The CI [platform matrix]({{ site.baseurl }}{% link architecture.md %}#platforms) builds
   libgit2 on each platform's runner and runs the integration tests there.
3. The release job collects every native classifier jar with the API and
   bindings, signs all of them, and publishes them to Maven Central.
4. The documentation site is rebuilt from the release.

A release is not published unless every platform in the matrix passed.

## Documentation

`.github/workflows/docs.yml` builds this site from `docs/` and deploys it to
GitHub Pages on three triggers: a push to `main` that changes `docs/`, a
published GitHub release, and a manual run. The aggregated Javadoc will be
published at [`/libgit4j/api/`]({{ site.baseurl }}{% link api/index.md %}) once the Maven build
exists.

## Dependency updates

- Dependabot opens PRs for Maven dependencies and GitHub Actions.
- libgit2 is not a Maven dependency, so a scheduled workflow bumps it instead;
  see [libgit2 updates]({{ site.baseurl }}{% link building.md %}#libgit2-updates).
- Consumers depend on libgit4j through a version property, so their own
  Dependabot picks up new releases.
