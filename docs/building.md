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

A multi-module Maven build: `api` always, and `libgit2` with `-Plibgit2`.
`jgit` (`libgit4j-jgit`) is built on its own branch and is not yet one of the
parent pom's modules. See
[Design and architecture]({{ site.baseurl }}{% link architecture.md %}#modules).

## Requirements

- JDK 25
- Nothing else: the Maven wrapper (`./mvnw`, `mvnw.cmd` on Windows) fetches
  Maven 4, and the api uses libgit4j-libgit2 from Maven Central

## Two release cycles

libgit4j publishes two artifacts with independent versions:

| Artifact | Version | Released |
|----------|---------|----------|
| `libgit4j-libgit2` | `<libgit2 tag>-<build>`, e.g. `2.0.0-rc.1-1` | on a libgit2 release, or with a new build for an upstream incident such as an OpenSSL CVE |
| `libgit4j-api` | semver, tags `v1.2.3` | whenever libgit4j has features or fixes, and after every libgit4j-libgit2 release |

`<libgit2.version>` in the parent pom is the libgit4j-libgit2 version the api
depends on; `libgit2/libgit2` is the submodule checked out at its libgit2 tag.

When a pull request that changes `<libgit2.version>` merges into `main`,
`.github/workflows/libgit2-publish.yml`:

1. builds libgit2 and its bindings on all six platforms and tests them;
2. deploys libgit4j-libgit2 to Maven Central and creates the GitHub release
   `libgit2-v<version>` with one archive per platform and `SHA256SUMS`;
3. releases the next libgit4j patch version, `v<major>.<minor>.<patch + 1>` of
   the latest `v*` tag, built on the new libgit4j-libgit2.

## libgit4j-libgit2

One jar, no classifiers, holds:

- libgit2 for `linux-x86_64`, `linux-aarch64`, `macos-x86_64`,
  `macos-aarch64`, `windows-x86_64` and `windows-aarch64`;
- the jextract bindings generated on each OS family, in
  `com.marvinformatics.libgit4j.internal.ffi.linux`, `.macos` and `.windows`;
- `Git2`, the OS-neutral interface the api calls, and `Git2Loader`, which
  loads the host's libgit2 and returns that OS family's `Git2Impl`.

jextract output depends on the OS it runs on: on Windows `long` is 32 bits, so
`size_t` maps to `long long`. Each OS family's bindings are therefore generated
on that OS. `src/build/Git2Generator.java` reads them, checks every family
binds the same functions, structs and callbacks with the same Java signatures,
and generates `Git2`, `Git2Callbacks` and one `Git2Impl` per family.

The module's JPMS packages are exported only to `com.marvinformatics.libgit4j`.

## Building libgit4j-libgit2

```bash
git clone --recurse-submodules https://github.com/marvinformatics/libgit4j.git
./mvnw clean install -Plibgit2
```

The profile runs `libgit2/build.sh` for the host, generates the host OS
family's bindings and runs the binding tests. Add `-Dlibgit2.native.skip` to
reuse the libraries already in `libgit2/build/<os>-<arch>`. Linux builds run
in Docker, in the manylinux_2_28 image of the Python packaging project (glibc
2.28), pinned by digest so Dependabot updates it. OpenSSL is built statically
from a release pinned by version and sha256 in `libgit2/Dockerfile`. macOS
uses SecureTransport and Windows uses WinHTTP, with the host toolchain.

A local build holds only the host's platform and OS family; CI assembles the
jar with all six platforms and all three OS families.

A pull request that changes anything under `libgit2/` must increment the build
suffix of `<libgit2.version>`; CI fails otherwise. Until that version is on
Maven Central, CI builds libgit4j-libgit2 from source for the pull request.

## Binding tests

`mvnw test` with `-Plibgit2` runs, on each of the six CI runners:

- `BindingsCoverageTest`: every function, struct, typedef, union and constant
  that libgit2's public headers declare, as jextract's `--dump-includes`
  lists them, is in `libgit2/src/jextract/includes.txt` (bound) or in
  `libgit2/src/jextract/not-bound.txt` (left out, with a reason), never both,
  and neither list names a symbol libgit2 no longer declares.
- `BindingsParityTest`: every bound function and struct exists in the bindings
  of each OS family in the build and in `Git2`.
- `BindingsLoadTest`: the host's bindings load against the bundled libgit2
  and every bound function resolves to a symbol and a downcall handle.

### When the coverage test fails after a libgit2 bump

The failure lists each new symbol as a ready-to-paste line with its header:

```
--include-function git_foo_new   # git2/foo.h
```

1. Paste the line into `libgit2/src/jextract/includes.txt` to bind the symbol,
   or into `libgit2/src/jextract/not-bound.txt` followed by `# <reason>`.
   Opaque structs (declared, never defined), declarations libgit2 does not
   export, and SSH types are not bound.
2. Remove any symbol the stale-symbol test lists from both files.
3. Run `./mvnw clean install -Plibgit2` again; the parity and load tests then
   check the new bindings on every OS family in CI.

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
2. If either is newer than the libgit2 tag in `<libgit2.version>`, moves the
   submodule and sets `<libgit2.version>` to `<new tag>-1`.
3. Opens a PR titled `Bump libgit2 from X to Y` with the release notes.

Renovate with a regex manager is the alternative if the workflow proves
harder to maintain. Maven dependencies, GitHub Actions and the manylinux
images are updated by Dependabot; a Dependabot PR to `libgit2/Dockerfile`
needs the build suffix incremented before it can merge.
