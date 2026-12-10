---
title: Building
nav_order: 6
---

# Building
{: .no_toc }

1. TOC
{:toc}

---

## Modules

A multi-module Maven build: `native`, `bindings`, `api` and `tests`. `jgit`
(`libgit4j-jgit`) is built on its own branch and is not yet one of the parent
pom's modules. See
[Design and architecture]({{ site.baseurl }}{% link architecture.md %}#modules).

## Requirements

- JDK 25
- Nothing else: the Maven wrapper (`./mvnw`, `mvnw.cmd` on Windows) fetches
  Maven 4, and the build downloads prebuilt libgit2

## libgit2 version

libgit4j targets libgit2 2.x: 2.0.0-rc.1 now, 2.0.0 when it is released.
libgit2 2.0 moves SHA-256 from experimental to supported, with API and ABI
changes.

Two properties in the parent pom identify the binaries: `<libgit2.version>`,
with `native/libgit2` checked out at its tag, and `<libgit2.build>`, a counter
for rebuilding the same libgit2, for example after an OpenSSL CVE. Together
they name the GitHub release, `libgit2-<version>-<build>`, such as
`libgit2-2.0.0-rc.1-1`.

## Prebuilt libgit2

libgit2 is built once per release, not on every build:

1. On `main`, `.github/workflows/libgit2-publish.yml` checks whether the
   release for the current tag exists. If it does, nothing is built.
2. Otherwise it builds libgit2 on all six platforms and publishes the release:
   one `libgit2-<os>-<arch>.tar.gz` per platform and a `SHA256SUMS` file.
3. It then opens a PR that pins each archive's sha256 in the parent pom.

Every other build downloads the pinned archives into the native jars and
verifies their sha256; Maven caches them in the local repository.

A pull request that changes `native/Dockerfile`, `native/build.sh` or the
submodule must increment `<libgit2.build>`, or reset it to 1 with a new
`<libgit2.version>`; CI fails otherwise. Until the new release exists, CI
builds libgit2 from source for that pull request.

## Building libgit2 from source

```bash
git clone --recurse-submodules https://github.com/marvinformatics/libgit4j.git
./mvnw clean install -Plibgit2-build
```

The profile runs `native/build.sh` for the host. Linux builds run in Docker,
in the manylinux_2_28 image of the Python packaging project (glibc 2.28),
pinned by digest so Dependabot updates it. OpenSSL is built statically from a
release pinned by version and sha256 in `native/Dockerfile`. macOS uses
SecureTransport and Windows uses WinHTTP, with the host toolchain.

## Tests

- Unit tests: `./mvnw test`
- Integration tests are named `*IT` and run only with
  `./mvnw clean install -Pdev`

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
   the property and resets `<libgit2.build>` to 1.
3. Opens a PR titled `Bump libgit2 from X to Y` with the release notes.

Renovate with a regex manager is the alternative if the workflow proves
harder to maintain. Maven dependencies and GitHub Actions are updated by
Dependabot.
