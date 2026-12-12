---
type: concept
title: CI and caching
updated: 2026-12-12
sources:
  - https://github.com/marvinformatics/libgit4j/pull/6
  - https://github.com/marvinformatics/libgit4j/pull/8
  - https://github.com/marvinformatics/libgit4j/pull/11
  - https://github.com/marvinformatics/libgit4j/pull/16
  - https://github.com/marvinformatics/libgit4j/pull/18
  - https://github.com/marvinformatics/libgit4j/pull/27
  - https://github.com/marvinformatics/libgit4j/pull/125
  - https://github.com/marvinformatics/libgit4j/pull/126
  - docs/architecture.md
---

# CI and caching

## Workflows

| Workflow | Runs on | Does |
|:---------|:--------|:-----|
| `build.yml` | every PR; reused by `main` and `release` | the test rows and the `ci` gate |
| `libgit2.yml` | called by `build.yml` | builds libgit2 only for a version not yet released |
| `main.yml` | push to `main` | publishes a new libgit4j-libgit2, opens the api bump PR |
| `release.yml` | a `v*` GitHub release, or by hand with a tag | publishes libgit4j |
| `libgit2-release.yml` | daily | opens a PR to a new libgit2 tag |
| `libgit2-build-bump.yml` | PRs touching `libgit2/` | opens the build-number bump PR |
| `docs.yml` | `docs/` changes | builds, and on `main` deploys, the site |
| `macos-runner-retry.yml` | Build, Main or Release finishing without success | re-runs macOS jobs that never got a runner |

## Runners

Plain GitHub-hosted runners, no containers for api and tests; see
[vanilla runners](../decisions/vanilla-runners.md). The JDK comes from
`actions/setup-java` at the version in `.java-version` (Temurin; Microsoft's
build on Windows arm64).

Apple Silicon rows (tests and the libgit2 native build) run on
`macos-latest`; Intel stays on `macos-15-intel`. The library's minimum macOS
is pinned at 11.0 in the build, not taken from the runner
([macos-latest](../decisions/macos-latest.md), #22).

aarch64 and arm64 are the same architecture. libgit4j's classifiers say
`aarch64` because that is what the JVM's `os.arch` reports; GitHub's runner
labels say `arm64`.

## Caches (`.github/actions/setup-build`)

- Three caches: the JDK, the Maven wrapper, the Maven repository. Keys are
  computed once per job.
- No warm-up jobs (#125, the owner's "Yes, same runner"; see
  [full suite on main](../decisions/full-suite-on-main.md)). Each job's
  first step, `setup-build`, restores the caches and, on a miss, fills them
  by fetching only what is missing; the job then builds offline (`-o`).
  Only that cache-fill step talks to Maven Central and GitHub Packages.
- Only `main` saves caches (#27): the x86_64 row of each OS saves its
  family's cache, and each libgit2 native key is saved once per
  classifier. Elsewhere a job restores `main`'s nearest cache and fills
  the rest itself. This keeps the repository under GitHub's 10 GB cache
  quota and avoids bulk Central downloads.
- libgit2 jobs get the same treatment with `module: libgit2`, one key per
  native classifier because jextract differs by OS and arch.

## Tests in parallel

JUnit runs tests concurrently (#125). Tests that touch process-wide state
live in small `@Isolated` classes, and named locks serialize the
filter-temp and "shout" filter cases. `GitHttpBackend` waits for every
backend process and refuses late requests with 503. Maven runs without
`-T`: the reactor is a chain, so parallel modules measured no gain. The
test fixtures are built with `git fast-import` (#126).

## Gate

The `ci` job needs every row and is the one required check;
see [protect main](../decisions/protect-main.md). macOS jobs that GitHub
never gives a runner are re-run by `macos-runner-retry.yml`
([macOS runner capacity](../decisions/macos-runner-capacity.md)).

Every action, image and download is pinned by SHA, digest or sha256 (root
AGENTS.md, Build and test).
