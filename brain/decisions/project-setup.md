---
type: decision
title: A public multi-module project with heavy CI from day zero
updated: 2026-12-11
sources:
  - owner 2026-12-10T09:24
  - owner dialog 2026-12-10 "Public (Recommended)"
  - owner 2026-12-10T11:36
  - owner 2026-12-10T12:01
  - https://github.com/marvinformatics/libgit4j/pull/2
---

# A public multi-module project with heavy CI from day zero

## Orders

- 2026-12-10T09:24: "make sure the project starts as a multi module project on
  d0, with heavy github action testing, preferable across as many platforms as
  libgit2 supports, dependabot, automated docs generation and publish, github
  release to generate jar releases targeting central"
- Dialog, 2026-12-10: the repo is "Public (Recommended)", which also gives free
  native arm64 runners.
- 2026-12-10T11:36, on the Central namespace: "is this the right namespace I
  need on central ... set secrets for me". The namespace is
  `com.marvinformatics`; the signing and upload secrets sit in the `central`
  environment.
- 2026-12-10T12:01: "can you publish to keys.openpgp.org too?" The project's
  signing key is EdDSA and published there.

## How it is applied

- Maven 4 multi-module build: `libgit2/`, `api/`, `tests/` (root AGENTS.md,
  Modules).
- Six platforms in CI, Dependabot for Maven, Actions and the libgit2
  Dockerfile, docs published by `docs.yml`, releases from GitHub releases.

Related: [vanilla runners](vanilla-runners.md),
[docs site](docs-site.md), [Central and GitHub Packages](central-and-github-packages.md).
