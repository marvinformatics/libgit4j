# libgit4j brain

What the owner decided for libgit4j, why, and where it is going. Read this
page and the master plan before any work; open the rest only as the task needs.
How the brain works: [AGENTS.md](AGENTS.md).

## Start here

- [Master plan](plan/master-plan.md): goals, feature areas with status, milestones, what libgit2 cannot do
- [Conflicts](conflicts.md): owner orders that conflict or were reversed, and the open ones
- [Log](log.md): history of ingests

## Decisions

### Scope and API

- [The API's bar is JGit feature parity for now; the bindings expose everything](decisions/feature-complete.md)
- [Bind every libgit2 symbol at all times](decisions/bind-and-wrap-everything.md)
- [git2-rs-shaped core with LibGit2Sharp sugar on top](decisions/git2-rs-core.md)
- [The Git facade is the main public API, over the git2-rs core](decisions/git-facade.md)
- [Follow the consensus of git2-rs, LibGit2Sharp, pygit2 and Rugged](decisions/follow-other-bindings.md)
- [No JGit-compatible module](decisions/jgit-compat-dropped.md)
- [LFS is an opt-in module with a Feign client](decisions/lfs-module.md)
- [Server timeouts are process-wide only](decisions/global-timeouts.md)
- [Config search paths are public API](decisions/config-search-path.md)
- [Handles are strong references, scoped with try-with-resources](decisions/strong-handles.md)
- [Redirects behave as libgit2 does](decisions/redirects-follow-libgit2.md)
- [Safety defaults the owner accepted](decisions/accepted-safety-defaults.md)

### libgit2 build

- [Build libgit2 once per version, in its own PR](decisions/build-libgit2-once.md)
- [libgit4j-libgit2 copies libgit2's version plus a build number](decisions/libgit2-versioning.md)
- [One jar with libgit2 for six platforms and per-OS bindings](decisions/per-os-bindings.md)
- [SSH through libssh2, following git2-rs, pygit2 and Rugged](decisions/ssh-libssh2.md)
- [libgit2 build options reviewed against the four bindings](decisions/libgit2-build-options.md)
- [SSH through the system ssh binary, superseded by libssh2](decisions/ssh-exec.md)
- [libgit2 bugs are fixed upstream, never patched locally](decisions/upstream-libgit2-fixes.md)

### Code and tests

- [Test real git on SHA-1 and SHA-256](decisions/both-object-formats.md)
- [libgit4j's GitHub repository stays SHA-1 for now](decisions/github-repository-stays-sha1.md)
- [No java.io.File](decisions/nio-path-only.md)
- [Combine two try-with-resources in a row](decisions/combine-try-with-resources.md)
- [Public Javadoc and the comment ratio](decisions/javadoc-and-comment-ratio.md)
- [HTTPS tests trust a throwaway CA on CI only](decisions/https-test-ca-on-ci.md)

### CI, release and repository

- [A public multi-module project with heavy CI from day zero](decisions/project-setup.md)
- [CI on the most vanilla GitHub-hosted runners](decisions/vanilla-runners.md)
- [macOS jobs may wait longer, re-run, or be merged past when GitHub has no runner](decisions/macos-runner-capacity.md)
- [Apple Silicon CI rows run on macos-latest](decisions/macos-latest.md)
- [Brain-only and markdown-only PRs run a light build](decisions/light-ci-for-docs-only.md)
- [Full suite on main, one Ubuntu row on PRs, red main fails every PR](decisions/full-suite-on-main.md)
- [One cross-OS Maven repository cache keyed on the pom.xml hash, no Central mirror](decisions/maven-central-cache.md)
- [Publish to Maven Central and GitHub Packages in parallel](decisions/central-and-github-packages.md)
- [Every registry holds the same files, checksums and signatures](decisions/identical-artifacts-and-signatures.md)
- [Snapshots to GitHub Packages only until 0.3.0's examples are done](decisions/snapshot-phase.md)
- [0.1.0, 0.2.0 from main, then JGit parity as one big 0.3.0](decisions/one-big-release.md)
- [Bump PRs come from the marvinformatics GitHub App](decisions/org-bot.md)
- [Squash-only merges, and no rewrite of main](decisions/squash-only.md)
- [Protect main](decisions/protect-main.md)

### Docs and process

- [A published docs site](decisions/docs-site.md)
- [Document by examples, each backed by a test](decisions/docs-by-tested-examples.md)
- [How sessions work with the owner](decisions/working-with-the-owner.md)
- [libgit4j keeps an OKF brain](decisions/okf-brain.md)

## Concepts

- [The libgit2 module](concepts/libgit2-module.md)
- [Loading the native library](concepts/native-loading.md)
- [Handles, errors and threads](concepts/handle-ownership.md)
- [Network operations](concepts/network-operations.md)
- [How libgit4j is tested](concepts/testing.md)
- [CI and caching](concepts/ci-and-caching.md)
- [Releasing and publishing](concepts/release-and-publish.md)
