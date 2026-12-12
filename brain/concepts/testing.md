---
type: concept
title: How libgit4j is tested
updated: 2026-12-12
sources:
  - https://github.com/marvinformatics/libgit4j/pull/52
  - https://github.com/marvinformatics/libgit4j/pull/10
  - https://github.com/marvinformatics/libgit4j/pull/12
  - https://github.com/marvinformatics/libgit4j/pull/15
  - https://github.com/marvinformatics/libgit4j/pull/23
  - docs/building.md
---

# How libgit4j is tested

## Layers

- **libgit2 module** (`-Plibgit2`): binding coverage, parity and load tests
  on all six runners; see [the libgit2 module](libgit2-module.md).
- **api** unit tests, including `ApiCoverageTest`
  ([bind and wrap everything](../decisions/bind-and-wrap-everything.md)).
- **tests module** (`libgit4j-tests`, never published, public API only):
  local repositories as `*Test`, server-backed ones as `*IT` against
  `git http-backend`.
- **Docs**: `DocsExamplesIT` runs every example; `DocsExamplesTest` checks the
  page matches ([docs by tested examples](../decisions/docs-by-tested-examples.md)).
- **Brain**: `.github/scripts/CheckBrain.java` validates `brain/`, run
  locally through `BrainTest` and in CI by the `brain` job. Markdown-only PRs
  run only that job, except changes to `docs/examples.md`,
  `docs/introduction.md`, `docs/advanced.md` or under `libgit2/`
  ([the schema](../AGENTS.md),
  [light CI for docs-only PRs](../decisions/light-ci-for-docs-only.md)).

## Real git, both formats

- `@BothFormats` runs each test once on SHA-1 and once on SHA-256
  ([both object formats](../decisions/both-object-formats.md)).
- The git CLI (2.29 or newer, the runner's own on CI) builds fixtures and
  checks what libgit4j wrote.
- `IsolatedGitConfig` keeps system and user git config out
  ([config search path](../decisions/config-search-path.md)).
- `HttpsCloneIT` serves HTTPS with a throwaway ECDSA CA
  ([HTTPS test CA](../decisions/https-test-ca-on-ci.md)).

## Commands

`mvnw test` for unit tests; integration tests run only with
`mvnw clean install -Pdev` (root AGENTS.md, Build and test). Flaky tests get
their mechanism fixed, never retries or longer timeouts.
