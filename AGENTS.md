# AGENTS.md

Java 25 FFM bindings for libgit2 (2.x) with an API modelled on git2-rs.
groupId and package root: `com.marvinformatics.libgit4j`; generated bindings live in `com.marvinformatics.libgit4j.internal.ffi`.

Convention over configuration: defaults that just work everywhere (API, build, CI); options and configuration exist only to deviate from them.

## Modules

- `native/` (`libgit4j-native`): downloads the six libgit2 archives of the `libgit2-<libgit2.version>-<libgit2.build>` GitHub release (sha256 pinned in the parent pom). The main jar holds every platform; each classifier jar (`linux-x86_64`, `macos-aarch64`, ...) holds one. `-Plibgit2-build` builds the host's libgit2 from the submodule with `native/build.sh` instead.
- libgit2 releases: `libgit2-publish.yml` builds and releases them on `main` only when the release for the current tag is missing, then opens a PR pinning the sha256s. Any change to `native/Dockerfile`, `native/build.sh` or the submodule must increment `<libgit2.build>` (a libgit2 bump resets it to 1); CI enforces it.
- `bindings/` (`libgit4j-bindings`): only the pom. It downloads jextract (pinned sha256) and generates the allow-listed bindings into `target/`. No handwritten code.
- `api/` (`libgit4j-api`): the public API and the native loader.
- `tests/` (`libgit4j-tests`): integration tests against real SHA-1 and SHA-256 repositories served by `git http-backend`; never published.

## Build and test

- Maven 4 through the wrapper, JDK 25: `JAVA_HOME=~/.sdkman/candidates/java/25.0.4-tem /home/velo/libgit4j/mvnw -f /home/velo/libgit4j/pom.xml test`
- Normal builds need neither cmake nor docker. Until the current release is pinned, add `-Plibgit2-build`: Linux builds run in a pinned manylinux container, macOS and Windows with the host toolchain.
- Unit tests: `mvnw test`. Run it before every commit.
- Integration tests are named `*IT` and run only with `mvnw clean install -Pdev`, never with `mvnw test`.
- Every image, download and action is pinned by version and sha256, digest or commit SHA; no `latest`, no `curl | sh`.

## API rules

- The core is git2-rs-shaped. LibGit2Sharp-style conveniences (typed collections, `head().peelToCommit()`) are a thin layer on top, added only when a real caller needs them, never replacing the git2-rs layer.
- Zero-config: native library picked by OS/arch (`LIBGIT4J_LIBRARY_PATH` only overrides), lazy init, object format detected rather than declared.
- Every native handle is owned by exactly one Java object that frees it in `close()`. A Cleaner is only a leak safety net that logs.
- Check every `int` return; a negative value becomes a `GitException` built from `git_error_last()` read on the same thread.
- No libgit2 type or `MemorySegment` in the public API.
- One `Repository` per thread.
- Upcall stubs (callbacks) keep their Arena alive for the whole native operation.

## Code style

- Convention over configuration in the API (zero-config defaults, options only to deviate), the build (Maven defaults, standard layouts, no plugin config that restates a default) and CI.
- Minimal comments; explain in code. Use imports, never fully qualified class names.
- Never use `containsAnyOf` or `satisfiesAnyOf` in assertions.
- No retries, `@Disabled` or timeout bumps for flaky tests; fix the mechanism.
- Files end with a newline; no trailing spaces.
- Refer to downstream users as "the first consumer"; never name them.

## Docs

- Every API or build change updates `docs/` (the GitHub Pages site) in the same PR.

## Code review

- Every PR is reviewed by a fresh agent given only the PR number, never a summary or the author's framing; it reaches its conclusions from the diff.
- Reviewers are read-only: they report, never edit, commit or push.
- Check:
  - mergeable state and CI checks, naming any that fail;
  - correctness and failure modes, including handle lifetime: every libgit2 handle freed exactly once, errors read on the same thread, upcall arenas kept alive;
  - tests prove the motivating case and would fail without the change;
  - the rules in this file: convention over configuration, pinned downloads and actions, no FQCNs, no rise in comment ratio, files end with a newline;
  - names that say what the code does;
  - security basics: no secrets, untrusted input (URLs, refspecs, paths) handled, third-party code pinned;
  - `docs/` updated when the API or build changes;
  - simpler alternatives: dead code, needless abstraction, config that restates a default.
- Output: verdict `APPROVE` or `CHANGES REQUESTED`, then findings ranked must-fix and should-fix, each with `file:line`, the problem and the fix.
- Merge when the review is `APPROVE` and every CI check is green. A PR with no checks is not green.

## Git

- Commit with `git commit -s -S` and a single-line message, no co-author or attribution lines.
- Never push to `main`; work on a branch and open a PR.
