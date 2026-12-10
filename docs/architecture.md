---
title: Design and architecture
nav_order: 3
---

# Design and architecture
{: .no_toc }

1. TOC
{:toc}

---

{: .planned }
> This is the planned layout. Module names may change while the spike runs.

## Modules

```
libgit4j/
  pom.xml        parent: Java 25, versions as properties
  native/        packages the prebuilt libgit2 release into classifier jars
    libgit2/     git submodule pinned at a libgit2 release tag
  bindings/      jextract output, generated at build time
  api/           the public git2-rs-shaped API
  jgit/          libgit4j-jgit, a JGit-compatible porcelain subset
  tests/         integration tests against real SHA-1 and SHA-256 repositories
```

| Module | Package | Exported |
|:-------|:--------|:---------|
| `api` | `com.marvinformatics.libgit4j` | Yes |
| `api` | `com.marvinformatics.libgit4j.build` (`RepoBuilder`, `CheckoutBuilder`, like git2-rs's `build` module) | Yes |
| `bindings` | `com.marvinformatics.libgit4j.internal.ffi` | No |
| `jgit` | `org.eclipse.jgit.*` | Yes |

`libgit4j-jgit` is planned and being built on its own branch. It ships classes
in the `org.eclipse.jgit` packages backed by libgit4j, so it replaces JGit: it
must not be on the classpath together with JGit.

## Native library

libgit2 is built from the submodule with CMake, once per
[libgit2 release]({{ site.baseurl }}{% link building.md %}#prebuilt-libgit2):

- zlib and PCRE linked statically
- HTTPS through OpenSSL, linked statically, on Linux
- no libssh2, so SSH transport is not supported
- `BUILD_TESTS=OFF`, `BUILD_CLI=OFF`
- SHA-256 enabled

The result is one shared library per platform with no runtime dependency beyond
the system C library. Linux builds run in an old-glibc (manylinux-style) image so
the library loads on `eclipse-temurin:25`.

## Platforms

The CI matrix builds libgit2 and runs the integration tests on each target
platform's own runner before anything is released.

| Platform | Classifier |
|:---------|:-----------|
| Linux x86_64 | `linux-x86_64` |
| Linux aarch64 | `linux-aarch64` |
| macOS aarch64 | `macos-aarch64` |
| macOS x86_64 | `macos-x86_64` |
| Windows x86_64 | `windows-x86_64` |
| Windows aarch64 | `windows-aarch64` |

The spike covers the two Linux targets first.

## Packaging and loading

Each platform's library ships in a classifier jar,
`{{ site.group_id }}:libgit4j-native:<version>:<classifier>`, the same scheme as
netty-tcnative and zstd-jni.

At first use the API:

1. Picks the classifier from `os.name` and `os.arch`.
2. Extracts the library to a private temporary directory, unless the
   `LIBGIT4J_LIBRARY_PATH` environment variable points to a library to use
   instead.
3. Opens it with `SymbolLookup.libraryLookup(path, Arena.global())`.

## Bindings with jextract from Maven

Bindings are generated during the build by
[jextract](https://jdk.java.net/jextract/) through
`io.github.coffeelibs:jextract-maven-plugin`:

- The jextract binary is downloaded by the build from jdk.java.net at a pinned
  version, its sha256 recorded in the pom and verified before unpacking.
- The header is `native/libgit2/include/git2.h`; the target package is
  `com.marvinformatics.libgit4j.internal.ffi`.
- An allow-list of functions and structs limits the bindings to what the API
  uses.
- Generated sources stay in `target/` and are never edited or committed.

jextract output is platform-neutral. Whether a linux-aarch64 jextract build
exists is not yet verified; if it does not, bindings are generated on x86_64
only.
