# AGENTS.md

Java 25 FFM bindings for libgit2 (2.x) with an API modelled on git2-rs.
groupId and package root: `com.marvinformatics.libgit4j`; generated bindings live in `com.marvinformatics.libgit4j.internal.ffi.<linux|macos|windows>`.

Convention over configuration: defaults that just work everywhere (API, build, CI); options and configuration exist only to deviate from them.

## Brain

- `brain/` is libgit4j's OKF brain: the owner's decisions, the master plan of features, and conflicting orders. [brain/AGENTS.md](brain/AGENTS.md) says how it works.
- Every new session and every agent reads `brain/index.md` and `brain/plan/master-plan.md` before working. Code reviewers are the exception: they get only the PR number and open the brain only to check a change against recorded decisions, never as context about the PR.
- Every session launches a dedicated brain agent at its start and keeps it running for the whole session. The session forwards it every owner message and dialog answer verbatim, after removing any mention of other projects; the agent records decisions and keeps the master plan current.
- The brain agent is libgit4j-only: it is never told about, and never records, any other project.
- A new owner order that conflicts with the brain or this file goes to the owner, quoting both sides, before anyone acts on it.
- Brain changes go straight to `main`, with no PR and no build: signed commits touching only `brain/`, pushed by the brain agent with the hook set for that push only, `git -c core.hooksPath=<clone>/.githooks push origin HEAD:main`, so any global `core.hooksPath` stays in force for everything else. `.githooks/pre-push` refuses deleting `main` and a push to it that is not a fast-forward, touches anything outside `brain/`, holds a merge commit or a commit without a signature or Signed-off-by, or fails `.github/scripts/CheckBrain.java`. `CheckBrain` also runs in CI's `brain` job on every PR and in `BrainTest`; `main.yml` ignores pushes that change only `brain/`.

## Modules

- `libgit2/` (`libgit4j-libgit2`, JPMS `com.marvinformatics.libgit4j.libgit2`): one jar with libgit2 for all eight platforms (glibc and musl Linux, macOS and Windows, each on x86_64 and aarch64) and the jextract bindings of each OS family, behind the generated OS-neutral `Git2` interface that `Git2Loader.git2()` returns. Built only with `-Plibgit2`; otherwise the api uses the published jar.
  - Version `<libgit2.version>-<libgit2.build>` from the parent pom, e.g. `2.0.0-rc.1-1`, independent of the libgit4j version; the api depends on `<libgit4j-libgit2.version>`. Any change under `libgit2/` must increment `<libgit2.build>` (a libgit2 bump resets it to 1); CI enforces it and `libgit2-build-bump.yml` opens the PR that does it.
  - Changes under `libgit2/` go in their own PR, never mixed with api changes: such a PR rebuilds libgit2 on every platform, and merging it publishes a new libgit4j-libgit2 to Central.
  - libgit4j-libgit2 exposes everything libgit2 offers and binds every libgit2 symbol, starting with `2.0.0-rc.1-3` (#22); no release adds a symbol an earlier one could have bound. `src/jextract/includes.txt` lists every bound symbol, `src/jextract/not-bound.txt` every symbol left out with a reason. `BindingsCoverageTest` fails until each symbol declared by `src/jextract/libgit2.h` (`git2.h` and every `git2/sys/*.h`) and each `git_` symbol in the built library's export table is in one of them, so on every libgit2 version bump an agent reviews the new and changed headers and binds everything missing before the bump merges.
  - `not-bound.txt` holds only three kinds of symbol:
    - symbols libgit2 declares but does not export;
    - opaque structs, which are handled through pointers;
    - types of dependencies libgit4j does not build.
  - `src/build/Git2Generator.java` generates `Git2`, `Git2Callbacks` and each OS family's `Git2Impl` from the jextract output.
- `api/` (`libgit4j-api`, JPMS `com.marvinformatics.libgit4j`): the public API; exports only `com.marvinformatics.libgit4j`.
- `lfs/` (`libgit4j-lfs`, JPMS `com.marvinformatics.libgit4j.lfs`): opt-in Git LFS, an api `Extension` found by `ServiceLoader`, with a Feign client on the JDK `HttpClient` and Gson; public API of the api only. It joins the api's snapshot deploy and releases with libgit4j-api under the same version (`release-artifact.yml` per artifact). The api never depends on it.
- `tests/` (`libgit4j-tests`): integration tests against real SHA-1 and SHA-256 repositories served by `git http-backend`; never published; public API only.
- Snapshot phase: ended with libgit4j-libgit2 `2.0.0-rc.1-4`; outside it, nothing deploys on merge. During it, `<libgit2.build>` ended in `-SNAPSHOT`, the api depended on that same snapshot, and merges deployed unsigned snapshots to GitHub Packages only. The PR that ended it renumbered the build once, from `8-SNAPSHOT` down to `4`, so Central has no gap; otherwise `<libgit2.build>` only goes up, on every `libgit2/` change.
- Release cycles: merging a new libgit4j-libgit2 version into `main` publishes it from `main.yml` (GitHub release `libgit2-v<version>`) and opens a PR moving the api to it and to the next libgit4j patch; libgit4j releases on its own `v*` GitHub releases. Both are published to Maven Central and GitHub Packages from independent jobs, which take the files from whichever registry already has the version, never a rebuild. Both registries serve byte-identical files: each file is signed exactly once and its `.asc` travels to both, Central gets `.md5`/`.sha1`/`.sha256` in the format GitHub Packages computes (hex, no trailing newline), and `compare-registries.yml` fails unless they match; the `libgit2-v<version>` GitHub release is created only once Central has that version, so CI reads it as "on Central". Bump PRs are opened by the `marvinformatics` GitHub App as `marvinformatics[bot]` (`BOT_APP_ID`, `BOT_PRIVATE_KEY`) so their checks run.

## Build and test

- Maven 4 through the wrapper, JDK 25: `JAVA_HOME=~/.sdkman/candidates/java/25.0.4-tem /home/velo/libgit4j/mvnw -f /home/velo/libgit4j/pom.xml test`
- Normal builds need neither cmake, docker nor jextract: the api uses the libgit4j-libgit2 in `<libgit4j-libgit2.version>` from Maven Central. In the snapshot phase it is a `-SNAPSHOT` on GitHub Packages, which needs a GitHub token with `read:packages` in `~/.m2/settings.xml` under the server id `github`, or `-Plibgit2` to build it natively; see `docs/building.md`. Only to change or test the `libgit2/` module, add `-Plibgit2`; it builds the host's libgit2 with `libgit2/build.sh` (Linux in a pinned manylinux container, macOS and Windows with the host toolchain), or reuses `libgit2/build/` with `-Dlibgit2.native.skip`.
- Unit tests: `mvnw test`. Run it before every commit.
- Integration tests are named `*IT` and run only with `mvnw clean install -Pdev`, never with `mvnw test`.
- On a PR, CI runs the full suite on linux-x86_64 only; a PR that changes `libgit2/`, `main` and releases run it on every platform.
- Tests run in parallel: JUnit runs classes and methods concurrently in every module (`junit-platform.properties`). A test that changes process-wide state (timeouts, config search paths or the files under them, `git_libgit2_opts`, environment) runs alone, in a small `@Isolated` class of its own (a method-level global lock isolates the method's whole class); one that injects server failures or counts requests uses `Fixture.startOwnServer()`. Never `SAME_THREAD` for a whole module, never a `Repository` shared across threads.
- Every image, download and action is pinned by version and sha256, digest or commit SHA; no `latest`, no `curl | sh`. The one exception, by the owner's decision: the Apple Silicon macOS rows run on `macos-latest`, while `libgit2/build.sh` pins the dylib's minimum macOS with `CMAKE_OSX_DEPLOYMENT_TARGET`.
- Every CI job that runs Maven sets up with `.github/actions/setup-build` as its first step. One Maven cache, the repository and the wrapper's Maven distribution, keyed by the POMs and wrapper files, serves every OS (`enableCrossOsArchive`, kept in the workspace's `.m2-repository` and `.m2-wrapper`). Each run looks the key up first: on a hit no job waits for another; on a miss the one `fill the Maven cache` job, on Linux, alone talks to Maven Central and GitHub Packages, `-Prelease` plugins included, with the job's `GITHUB_TOKEN` and only for what the nearest saved cache lacks, and saves it, while every other Maven job waits for it. Builds run offline (`-o`) and never download Maven; a `deploy:deploy-file` step is online only to upload. jextract has a small per-runner cache. The JDK is saved only on `main`.
- CI jobs run on vanilla GitHub runners, never in containers. The one exception, by the owner's decision ("Allow Alpine for musl only (Recommended)": "One narrow exception: the two musl test rows run the full test suite in a pinned Alpine container. Every other row stays vanilla. musl gets real test coverage."): the `linux-musl-*` rows of `build.yml` and `libgit2.yml` run their tests in `.github/alpine/Dockerfile` through `.github/scripts/on-alpine.sh`. Building libgit2 for Linux in its pinned manylinux and musllinux images is not a test row and stays as it is.

## API rules

- The API's current bar is JGit feature parity: every JGit example that libgit2 can do works through a git2-rs-shaped method. Wrapping the rest of libgit2 is the longer-term direction. `ApiCoverageTest` stays the tracking list: it fails unless every bound libgit2 function is called by the api or listed in `api/src/test/resources/not-wrapped.txt` with a reason; remove functions from that list as they are wrapped.
- Design decisions: check how git2-rs, LibGit2Sharp, pygit2 and Rugged solve the same problem, and follow their consensus unless there is a reason not to. This covers API shape, behaviour, and libgit2 build options per OS (HTTPS backend, SSH, auth). Give the reason for any deviation in the PR body.
- The `Git` facade (`Git.local()` and `Git.builder()` return a `GitBuilder` whose `open`, `init` and `clone` build a `Git`, whose commands return typed `GitResult`s) is the documented front door. It is built on the unchanged git2-rs-shaped core, which `Git.repo()` exposes for everything else.
- The core is git2-rs-shaped. LibGit2Sharp-style conveniences (typed collections, `head().peelToCommit()`) are a thin layer on top, added only when a real caller needs them, never replacing the git2-rs layer.
- Zero-config: native library picked by OS/arch (`LIBGIT4J_LIBRARY_PATH` only overrides), lazy init, object format detected rather than declared.
- Every native handle is owned by exactly one Java object that frees it in `close()`. A Cleaner is only a leak safety net that logs.
- Check every `int` return; a negative value becomes a `GitException` built from `git_error_last()` read on the same thread.
- No libgit2 type or `MemorySegment` in the public API.
- The api calls libgit2 only through `Git2Loader.git2()`, never a generated class of one OS family.
- Consumers and tests outside `libgit2/` use only the public API, never `internal.*`.
- One `Repository` per thread.
- Upcall stubs (callbacks) keep their Arena alive for the whole native operation.

## Code style

- Convention over configuration in the API (zero-config defaults, options only to deviate), the build (Maven defaults, standard layouts, no plugin config that restates a default) and CI.
- Minimal comments; explain in code. Use imports, never fully qualified class names.
- Javadoc on the public API and one class-level Javadoc per class are required; they don't count toward the comment-ratio rule, which covers implementation comments.
- Never use `containsAnyOf` or `satisfiesAnyOf` in assertions.
- Never use `java.io.File` (nor `File.separator`, `File.pathSeparator`, `.toFile()` or `deleteOnExit`); use `Path` and `java.nio.file`. The only exception is a JDK API that accepts nothing but a `File`, such as `ProcessBuilder.directory` or `Redirect.appendTo`, converted with `.toFile()` at the call site.
- Two try-with-resources in a row become one `try (A a = ...; B b = ...)`, whether one is nested as the other's whole body or one follows right after the other, as long as statement order and close order stay the same. Keep them apart only when the inner one has its own `catch` or `finally`, or when statements must run between opening the two resources.
- No retries, `@Disabled` or timeout bumps for flaky tests; fix the mechanism. Two exceptions, by the owner's decision: runner capacity, where a macOS job that GitHub never gives a runner may wait longer and `macos-runner-retry.yml` re-runs it, never a job that ran; and the fixed 1 s Windows-only grace in the SSH test server's `close()` (#182).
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
  - the rules in this file: convention over configuration, pinned downloads and actions, no FQCNs, no rise in the ratio of implementation comments (public API Javadoc and one class Javadoc per class are required and not counted), files end with a newline;
  - any `java.io.File` use outside a JDK API that accepts only a `File` is a must-fix;
  - names that say what the code does;
  - two try-with-resources in a row, nested or back to back, merged into one unless the rule above keeps them apart;
  - security basics: no secrets, untrusted input (URLs, refspecs, paths) handled, third-party code pinned;
  - `docs/` updated when the API or build changes;
  - simpler alternatives: dead code, needless abstraction, config that restates a default.
- Output: verdict `APPROVE` or `CHANGES REQUESTED`, then findings ranked must-fix and should-fix, each with `file:line`, the problem and the fix.
- Merge when the review is `APPROVE` and every CI check is green. A PR with no checks is not green.
  - For now, one exception: if every failed row is a macOS job cancelled without ever getting a runner (zero steps run) and every other row passed, merge with admin bypass of the `ci` requirement. A macOS job that ran and failed still blocks.
  - While `main`'s tests are red (a test row failed or was skipped in its latest finished Main run, passing over cancelled runs where no test row ran; a failed deploy or publish, or a macOS row cancelled without a runner, does not count), `ci` fails on every PR. The manager merges only the PR that fixes `main`, with admin bypass, once its review is `APPROVE` and its own rows are green.
  - Before merging, the merger confirms that the tests of `main`'s latest finished Main run are green: `ci` checks them only when the PR's CI ran, it reads the latest finished run while a newer one is still in progress, and the ruleset does not require the PR to be up to date with `main`.

## Git

- Commit with `git commit -s -S` and a single-line message, no co-author or attribution lines.
- Never push to `main`, except brain-only commits as above; work on a branch and open a PR.
- PRs merge by squash, with the PR title as the one-line message.
- The "Protect main" ruleset enforces this: `main` only changes through squash-merged PRs with green CI, keeps a linear history, and cannot be deleted or force-pushed. Its one bypass actor is the organization admin role, which only the owner holds, in `always` mode since rulesets cannot scope a bypass by path or by user: an admin can merge a PR past a failing check, used only for the two exceptions under Code review (the PR that fixes a red `main`, and a PR whose only failures are macOS jobs that never got a runner), and push brain-only commits to `main`. For an admin's push, `.githooks/pre-push`, not the ruleset, keeps `main` undeleted, linear and limited to `brain/`. The required check is the `ci` job in `build.yml`, which fails unless the brain check and every test row passed, so a new row needs no ruleset change. A PR that changes only `.md` files, except `docs/introduction.md`, `docs/examples.md`, `docs/advanced.md` and anything under `libgit2/`, skips the build and test rows and runs only the brain check. Any other PR runs only the linux-x86_64 row, or every row when it changes `libgit2/`, and its `ci` fails while the latest finished `Main` run on `main`, cancelled runs aside, did not pass.
