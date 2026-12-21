---
type: concept
title: CI and caching
updated: 2026-12-21
sources:
  - https://github.com/marvinformatics/libgit4j/pull/6
  - https://github.com/marvinformatics/libgit4j/pull/8
  - https://github.com/marvinformatics/libgit4j/pull/11
  - https://github.com/marvinformatics/libgit4j/pull/16
  - https://github.com/marvinformatics/libgit4j/pull/18
  - https://github.com/marvinformatics/libgit4j/pull/27
  - https://github.com/marvinformatics/libgit4j/pull/125
  - https://github.com/marvinformatics/libgit4j/pull/126
  - https://github.com/marvinformatics/libgit4j/pull/127
  - https://github.com/marvinformatics/libgit4j/pull/135
  - https://github.com/marvinformatics/libgit4j/pull/140
  - https://github.com/marvinformatics/libgit4j/pull/148
  - docs/architecture.md
  - https://github.com/marvinformatics/libgit4j/pull/180
  - https://github.com/marvinformatics/libgit4j/pull/184
  - https://github.com/marvinformatics/libgit4j/pull/199
---

# CI and caching

## Workflows

| Workflow | Runs on | Does |
|:---------|:--------|:-----|
| `build.yml` | every PR; reused by `main` and `release` | picks the rows (linux-x86_64 only when the api's libgit4j-libgit2 version is already published, in practice a PR that leaves `libgit2/` alone; every row otherwise), runs them, and the `ci` gate |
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

- Three caches: the JDK, the Maven repository with the wrapper's
  Maven distribution, and jextract.
- No warm-up job on a hit (#125, the owner's "Yes, same runner
  (Recommended)"; see
  [full suite on main](../decisions/full-suite-on-main.md)). The
  `libgit4j-libgit2 version` job, which every Maven job already waits
  for, looks the Maven cache key up (#180). On a hit nothing waits:
  every job's `setup-build` restores the exact key and builds offline
  (`-o`). On a miss one Linux `fill the Maven cache` job downloads, with
  `maven-dependency-plugin`'s `dependency:go-offline` (version managed in
  the parent pom, [#199](https://github.com/marvinformatics/libgit4j/pull/199)), and
  saves, and every other Maven job waits for it. Only the fill (and
  `module: deploy`'s `deploy:help`) talks to Maven Central and GitHub
  Packages; any other job fails if the key is missing or if `mvnw`
  would download Maven. Maven retries an HTTP request 10 times, about
  4.6 minutes (#140), because resolver 2.0.23's default of 3 retries,
  about 30 s, was shorter than Central's 429 window. Central has still
  throttled a fill step past that (#110); the owner chose the shared
  cache below and no mirror
  ([Maven Central cache](../decisions/maven-central-cache.md)).
- One cross-OS Maven repository cache (#148), keyed on every `pom.xml`,
  the `.mvn` config (`maven.config`, `settings.xml`, the wrapper
  properties), `mvnw`, `mvnw.cmd` and the `setup-build` action, kept in
  the workspace's `.m2-repository` and saved with
  `enableCrossOsArchive`. The same entry holds the wrapper's Maven
  distribution in `.m2-wrapper`, unpacked under both the `mvnw` and the
  `mvnw.cmd` directory names (#180). `maven-repository-key.sh` appends
  `-assembled` when the run assembles the libgit4j-libgit2 the api
  depends on, and every Maven job in a run that can assemble passes
  that flag, so a run that assembles it and one that resolves it from
  a registry never share a key (#184). Only the fill job saves it, on
  pull requests and `main` alike, without the project's own unpublished
  artifacts or jextract
  ([Maven Central cache](../decisions/maven-central-cache.md)).
- A Release run by hand fills the cache for itself and saves nothing,
  so an old tag's key never lands on `main` (#180).
- jextract has its own per-OS cache, restored by the libgit2 jobs and,
  while libgit4j-libgit2 is unpublished, by the api rows too (manager's
  decision); a job that misses it saves it, on pull requests and `main`
  pushes only. The JDK is saved only on `main`.
- One `prune-caches` job in `main.yml` deletes a superseded Maven
  repository key on `main` a day after the newer key was created, so a
  run that looked up the old key can still restore it (#180); it is the
  only job in `main.yml` with `actions: write`. This keeps the
  repository under GitHub's 10 GB cache quota.

## Tests in parallel

JUnit runs tests concurrently (#125). Tests that touch process-wide state
live in small `@Isolated` classes, and named locks serialize the
filter-temp and "shout" filter cases. `GitHttpBackend` waits for every
backend process and refuses late requests with 503. Maven runs without
`-T`: the reactor is a chain, so parallel modules measured no gain, and
Maven 4's concurrent builder skips tests on `clean install`; see
[full suite on main](../decisions/full-suite-on-main.md). The
test fixtures are built with `git fast-import` (#126).

## Gate

The `ci` job is the one required check; see
[protect main](../decisions/protect-main.md). It needs `changes` (which
detects the light path), `brain`, `rows` (which picks the rows) and
`test`. The rows are picked by whether the api's libgit4j-libgit2 version
is already published: if it is, which in practice means the PR leaves
`libgit2/` alone, the PR runs only the linux-x86_64 row; otherwise, and
on `main`, every row runs (#127). While `main` is red, a step in `ci`
fails it on every PR (#135, #145): "red" means the latest finished Main
run's tests failed, passing over a cancelled run only when none of its
test rows ran a step, and not counting a failed deploy or publish job or
a macOS row cancelled before any step ran; a Main run in progress for
the PR's base only adds a notice; an API failure or a run with no
recognisable test jobs fails the gate. A PR on the light path (only `.md`
files, not `docs/examples.md`, `docs/introduction.md` or
`docs/advanced.md`, nothing under `libgit2/`) is exempt; see
[full suite on main](../decisions/full-suite-on-main.md). macOS jobs that
GitHub never gives a runner are re-run by `macos-runner-retry.yml`
([macOS runner capacity](../decisions/macos-runner-capacity.md)).

Every action, image and download is pinned by SHA, digest or sha256 (root
AGENTS.md, Build and test).
