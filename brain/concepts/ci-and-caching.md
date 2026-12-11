---
type: concept
title: CI and caching
updated: 2026-12-11
sources:
  - https://github.com/marvinformatics/libgit4j/pull/6
  - https://github.com/marvinformatics/libgit4j/pull/8
  - https://github.com/marvinformatics/libgit4j/pull/11
  - https://github.com/marvinformatics/libgit4j/pull/16
  - https://github.com/marvinformatics/libgit4j/pull/18
  - https://github.com/marvinformatics/libgit4j/pull/27
  - docs/architecture.md
---

# CI and caching

## Workflows

| Workflow | Runs on | Does |
|:---------|:--------|:-----|
| `build.yml` | every PR; reused by `main` and `release` | warm-up, six test rows, the `ci` gate |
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

Apple Silicon rows, tests and the libgit2 native build, run on
`macos-latest`; Intel stays on `macos-15-intel`. The library's minimum macOS
is pinned in the build, not taken from the runner
([macos-latest](../decisions/macos-latest.md); going into #22).

aarch64 and arm64 are the same architecture. libgit4j's classifiers say
`aarch64` because that is what the JVM's `os.arch` reports; GitHub's runner
labels say `arm64`.

## Caches (`.github/actions/setup-build`)

- Three caches: the JDK, the Maven wrapper, the Maven repository. Keys are
  computed once per job.
- A `warm-up` job per cache family (Linux, macOS, Windows x86_64, Windows
  aarch64) fills them. When all three exist it only looks them up, with a
  sparse git fetch instead of `actions/checkout`, and finishes in seconds.
- Test rows restore with `cache: require` and build offline (`-o`); only the
  warm-up talks to Maven Central, so Central's 429s hit at most once per
  change.
- Only `main` saves caches (#27). On a key miss elsewhere, the warm-up
  restores `main`'s nearest cache of the same module and family, fetches
  only what changed, and hands it to the test rows as a one-day artifact
  pack. This keeps the repository under GitHub's 10 GB cache quota and
  avoids bulk Central downloads.
- libgit2 jobs get the same treatment with `module: libgit2`, one warm-up per
  native runner because jextract differs by OS and arch.

## Gate

The `ci` job needs the warm-up and every row and is the one required check;
see [protect main](../decisions/protect-main.md). macOS jobs that GitHub
never gives a runner are re-run by `macos-runner-retry.yml`
([macOS runner capacity](../decisions/macos-runner-capacity.md)).

Every action, image and download is pinned by SHA, digest or sha256 (root
AGENTS.md, Build and test).
