---
title: Building
nav_order: 6
---

# Building
{: .no_toc }

1. TOC
{:toc}

---

{: .planned }
> The build does not exist yet. This page describes how it will work.

## Modules

A multi-module Maven build: `native`, `bindings`, `api` and `tests`. `jgit`
(`libgit4j-jgit`) is built on its own branch and is not yet one of the parent
pom's modules. See
[Design and architecture]({{ site.baseurl }}{% link architecture.md %}#modules).

## Requirements

- JDK 25
- Maven
- Docker, for Linux: libgit2 is built in pinned containers, with no local CMake

macOS and Windows libgit2 builds run on their own pinned CI runner images and
toolchains, since they cannot run in Linux containers.

## libgit2 version

libgit4j targets libgit2 2.x: 2.0.0-rc.1 now, 2.0.0 when it is released.
libgit2 2.0 moves SHA-256 from experimental to supported, with API and ABI
changes.

The version has a single source of truth, the `<libgit2.version>` property in
the parent pom. `native/libgit2` is a git submodule checked out at that tag.

```bash
git clone --recurse-submodules https://github.com/marvinformatics/libgit4j.git
```

## Tests

- Unit tests: `mvn test`
- Integration tests are named `*IT` and run only with `mvn clean install -Pdev`

## Pinned downloads

Every image and download in the build is pinned:

- by version and sha256, or by image digest
- no `latest` tags
- no `curl | sh`

jextract, for example, is downloaded by the build from jdk.java.net at a fixed
version, and its sha256 in the pom is verified before it is unpacked.

## libgit2 updates

A scheduled workflow, `.github/workflows/libgit2-release.yml`, runs daily at
02:00 São Paulo time:

1. Reads the latest release and latest pre-release of `libgit2/libgit2`.
2. If either is newer than `<libgit2.version>`, moves the submodule, updates
   the property and re-runs jextract.
3. Opens a PR titled `Bump libgit2 from X to Y` with the release notes.

Renovate with a regex manager is the alternative if the workflow proves
harder to maintain. Maven dependencies and GitHub Actions are updated by
Dependabot.
