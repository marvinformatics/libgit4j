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
> `libgit2/`, `api/` and `lfs/` exist; `jgit/` is planned.

## Modules

```
libgit4j/
  pom.xml        parent: Java 25, versions as properties
  libgit2/       libgit4j-libgit2: libgit2 for every platform and its bindings
    libgit2/     git submodule pinned at a libgit2 release tag
    src/jextract the bound and deliberately unbound libgit2 symbols
  api/           libgit4j-api: the public git2-rs-shaped API
  lfs/           libgit4j-lfs: opt-in Git LFS, an api Extension with a Feign client
  jgit/          libgit4j-jgit, a JGit-compatible porcelain subset
  tests/         integration tests against real SHA-1 and SHA-256 repositories
```

| Module | Package | Exported |
|:-------|:--------|:---------|
| `api` | `com.marvinformatics.libgit4j` (git2-rs's `build::RepoBuilder` is `CloneBuilder`, `build::CheckoutBuilder` is `CheckoutOptions`) | Yes |
| `lfs` | `com.marvinformatics.libgit4j.lfs` (`Lfs`) | Yes |
| `libgit2` | `com.marvinformatics.libgit4j.internal.ffi` (`Git2`, `Git2Loader`) | Only to `api` |
| `libgit2` | `com.marvinformatics.libgit4j.internal.ffi.<linux\|macos\|windows>` (jextract output) | No |
| `jgit` | `org.eclipse.jgit.*` | Yes |

Consumers and tests use only the exported packages. Both jars are JPMS
modules, `com.marvinformatics.libgit4j` and
`com.marvinformatics.libgit4j.libgit2`; on the module path, grant both native
access with
`--enable-native-access=com.marvinformatics.libgit4j.libgit2,com.marvinformatics.libgit4j`,
on the class path with `--enable-native-access=ALL-UNNAMED`.

`libgit4j-jgit` is planned and being built on its own branch. It ships classes
in the `org.eclipse.jgit` packages backed by libgit4j, so it replaces JGit: it
must not be on the classpath together with JGit.

## Native library

libgit2 is built from the submodule with CMake, once per
[libgit4j-libgit2 release]({{ site.baseurl }}{% link building.md %}#two-release-cycles):

- zlib and PCRE linked statically
- HTTPS through OpenSSL, linked statically, on Linux
- SSH through libssh2 (`USE_SSH=libssh2`), with OpenSSL as its crypto backend,
  both linked statically on every platform; see
  [Building]({{ site.baseurl }}{% link building.md %}#libgit4j-libgit2)
- Negotiate through GSS.framework on macOS and SSPI on Windows
- `BUILD_TESTS=OFF`, `BUILD_CLI=OFF`
- SHA-256 enabled

The result is one shared library per platform with no runtime dependency beyond
the system C library. Linux builds run in the manylinux_2_28 image, so the
library is built against glibc 2.28; CI does not test loading it on a host
with a glibc that old.

The statically linked OpenSSL looks for trusted certificate authorities only
in `/etc/ssl`. Where `/etc/ssl/cert.pem` is missing and `SSL_CERT_FILE` is not
set, as on RHEL 8 and its rebuilds, libgit4j adds the first distribution
bundle it finds, such as `/etc/pki/tls/certs/ca-bundle.crt`, through
`GIT_OPT_SET_SSL_CERT_LOCATIONS` when libgit2 starts.

## Platforms

The CI matrix builds libgit2 and runs the integration tests on each target
platform's own runner before anything is released. Every job runs directly on
a standard GitHub-hosted runner, with no container, and uses the git it ships.
Every row sets up the same JDK through `actions/setup-java`, at the version in
`.java-version`, the one place a JDK bump changes: Temurin, or Microsoft's
OpenJDK on Windows aarch64, where Temurin 25 has no build. The file holds
`<major>.<minor>.<patch>` without a build number, because the two vendors
number the builds of one release differently.

| Platform | Classifier | Runner |
|:---------|:-----------|:-------|
| Linux x86_64 | `linux-x86_64` | `ubuntu-24.04` |
| Linux aarch64 | `linux-aarch64` | `ubuntu-24.04-arm` |
| macOS aarch64 | `macos-aarch64` | `macos-latest` |
| macOS x86_64 | `macos-x86_64` | `macos-15-intel` |
| Windows x86_64 | `windows-x86_64` | `windows-2025` |
| Windows aarch64 | `windows-aarch64` | `windows-11-arm` |

The macOS aarch64 rows follow `macos-latest`; the libgit2 they build still
runs on macOS 11 and later, because `libgit2/build.sh` pins
`CMAKE_OSX_DEPLOYMENT_TARGET=11.0`.

No CI row runs on a RHEL-family host. `CertificateAuthoritiesTest` covers how
libgit4j picks the distribution bundle there.

`HttpsCloneIT` clones over HTTPS from a local server whose certificate a
throwaway ECDSA P-256 test CA signed. How the test trusts that CA depends on
the platform:

- Linux: through `SSL_CERT_FILE`.
- macOS and Windows: CI only. `.github/scripts/trust-test-ca.sh` creates the
  CA and adds it to the System keychain or the LocalMachine Root store, then
  removes it again at the end of the job. Locally the trusted-CA test runs
  only when `LIBGIT4J_IT_TRUSTED_CA_DIR` names a CA that machine trusts.

Every platform also checks that a certificate from an untrusted CA fails with
`CERTIFICATE`.

A pull request that changes only markdown no Java code reads skips the
libgit2 job, the warm-ups and the test rows. `.github/scripts/markdown-only.sh`
decides from the files the pull request's merge commit changes against its
base: every one ends in `.md` and none is `docs/examples.md`, which
`DocsExamplesTest` compiles, or under `libgit2/`, whose changes bump
libgit4j-libgit2. Pushes to `main` and releases always run everything. The
`brain` job runs on every build: one Linux job that checks `brain/` with
`.github/scripts/CheckBrain.java` and the runner's own JDK 25, building
nothing. The `ci` job passes when the brain check passed and, unless only
markdown changed, the warm-ups and every test row passed too.

Test rows never download from Maven Central. A `warm-up` job runs once per
cache family before them: Linux (shared by both Linux rows), macOS, Windows
x86_64 and Windows aarch64. Each family is its own call of the reusable
`tests.yml`, its warm-up then its test rows, so a family's rows wait only for
their own warm-up: a queue for macOS runners delays only the macOS rows. The
warm-up fills three caches through
`.github/actions/setup-build`: the JDK setup-java installs, keyed by
distribution, `.java-version`, OS and architecture; the Maven wrapper
distribution, keyed by `maven-wrapper.properties`; and the Maven repository,
keyed by every `pom.xml`, `.mvn/maven.config`, `.mvn/settings.xml`, the
wrapper properties and the action itself. The warm-up first only looks them
up; when all exist it sets up nothing and runs no Maven, so it finishes in
seconds.

Only pushes to `main` save caches. Pull requests and releases only restore
`main`'s, so per-branch copies, such as a 750 MB macOS JDK per pull request,
no longer push the repository past its cache quota and evict the entries
`main` needs. When a change misses the repository cache, for example any
`pom.xml` edit, the warm-up first restores the newest saved repository of its
family (`restore-keys`), so only what changed since comes from Maven Central:
usually nothing, where it used to download every dependency into an empty
repository and draw 429s. It then packs the files it fetched, plus the wrapper
distribution if that was missing, into a one-day `maven-pack-<module>-<family>`
artifact naming the cache it builds on. Test rows restore exactly that cache
and unpack the artifact over it. Fetched files are those whose change time is
later than the restore. Their modification time cannot be used, because Maven
sets it to the server's `Last-Modified`. On `main` the warm-up saves the new
cache instead.

The repository cache is filled by the go-offline plugin, with the `dev` and
`release` profiles, plus an `install` that runs one unit test and one
integration test, so the test plugins resolve too, and the project's own
SNAPSHOTs, except a published libgit4j-libgit2
snapshot, are dropped before saving or packing. A `main` run that assembles
the libgit4j-libgit2 the api depends on, snapshot or release, packs instead of
saving, as that version is published only after the build and the cache must
hold only published files. A
failed warm-up saves and packs nothing. Test rows restore the JDK, and the
wrapper and repository with `cache: require`, so a miss that the pack does not
cover fails rather than downloading, and build with `-o`. The jobs that build
the api and lfs snapshots on `main` and the release jars do the same, as the
`release` profile's source and Javadoc plugins are in the cache. Only the
warm-up can meet a 429 from Maven Central, and only for what changed. The `ci` job needs
every family's warm-up and test rows, and is the one required check.

A macOS job that GitHub cancels because no hosted runner ever picked it up is
re-run, with its dependent jobs, by `macos-runner-retry.yml`, at most three
times per run. That workflow runs when Build, Main or Release completes. It
acts only on a job that matches all of the following:
- it is cancelled;
- it has no runner and no steps;
- it has a macOS label;
- its check run carries the annotation "The job was not acquired by Runner".

A test failure always ran on a runner, so it never matches.

Builds of libgit4j-libgit2 get the same treatment with the action's
`module: libgit2`. `libgit2.yml` warms one cache per native runner, since the
pinned jextract download differs by OS and architecture. The warm-up runs the
go-offline plugin and `-Plibgit2,release install -Dlibgit2.native.skip` with
`NativeLibraryTest` only, which needs no native library, then drops the
project's own artifacts. The native jobs and the assemble job restore those
caches and run Maven with `-o`. The api warm-up also downloads the jextract of
every test row its cache serves (`-Plibgit2 -pl libgit2 initialize`). It picks
each OS profile explicitly, because the linux cache also serves linux-aarch64
and the macos cache also serves macos-aarch64. That lets the test rows of a new
libgit4j-libgit2 version run the binding tests against the assembled jar
offline.

## Packaging and loading

`{{ site.group_id }}:libgit4j-libgit2` is one jar with every platform's
library and every OS family's bindings, like sqlite-jdbc: no classifier to pick
and no runtime mismatch between jars. It is about 20 MB.

At first use `Git2Loader.git2()`:

1. Picks the platform from `os.name` and `os.arch`.
2. Extracts the library once into the user's cache directory, under
   `libgit4j/<os>-<arch>-<sha256 of the library>/`: `$XDG_CACHE_HOME` or
   `~/.cache` on Linux, `~/Library/Caches` on macOS, `%LOCALAPPDATA%` on
   Windows. A relative or malformed `XDG_CACHE_HOME` or `LOCALAPPDATA` is
   ignored, as the XDG spec says, and so is a relative `user.home`. Later runs
   reuse it after checking its content, so nothing is left behind per run,
   even on Windows, where a loaded DLL cannot be deleted. Without a home
   directory, or with a cache that cannot be written (logged once per JVM at
   `WARNING` on `com.marvinformatics.libgit4j`), it falls back to the
   temporary directory:
   - On Linux and macOS, a fresh owner-only directory from
     `Files.createTempDirectory`, never a predictable path in a shared
     `/tmp`. It is deleted at exit, loaded library included.
   - On Windows, the same content-keyed `libgit4j/<os>-<arch>-<sha256>/` under
     `%TEMP%`, reused across runs like the cache, because a loaded DLL cannot
     be deleted and fresh directories would pile up. It is reused only when the
     process's user owns that directory, its `libgit4j` parent and any
     `git2.dll` in it. A temporary directory shared between users, such as
     `C:\Windows\Temp` for a service without `TEMP`, gets a fresh directory
     instead.

   The `LIBGIT4J_LIBRARY_PATH` environment variable, the only override, points
   to a library to use instead.
3. Opens it with `System.load`; a library that fails to load is reported with
   its path and a pointer to `LIBGIT4J_LIBRARY_PATH`. It then instantiates
   `internal.ffi.<linux|macos|windows>.Git2Impl`, the bindings generated on
   that OS family, and returns it as `Git2`. If loading fails, every later call
   reports the original failure as its cause.

## Bindings

Bindings are generated during the libgit2 build by
[jextract](https://jdk.java.net/jextract/), downloaded from jdk.java.net at a
pinned version and verified against its sha256:

- jextract reads `libgit2/src/jextract/libgit2.h`, which includes `git2.h`
  and every `git2/sys/*.h`, the backend and transport API included.
- `libgit2/src/jextract/includes.txt` lists the bound functions, structs,
  typedefs, unions and constants; `not-bound.txt` lists the rest of libgit2's
  symbols with a reason.
- jextract runs on each OS family because its output differs: on Windows C
  `long` is 32 bits, so `size_t` maps to `long long`.
- `Git2Generator` checks the families agree and generates `Git2`, an interface
  with one method per bound function, constant, struct accessor and callback
  allocator, and one `Git2Impl` per family that delegates to that family's
  jextract classes. Callbacks are functional interfaces in `Git2Callbacks`:
  one per callback typedef, such as `git_filter_stream_fn`, and one per
  function pointer field declared in a struct, named `<struct>$<field>`, such
  as `git_writestream$write`, with `Git2` methods `git_writestream$write$allocate`,
  `$invoke` and `$descriptor`. A parameter whose C type differs in width
  between OS families, such as `mode_t` in `git_refdb_backend`'s `init` (an
  `int` on Linux, a `short` on macOS and Windows), takes the widest Java type
  in `Git2`, and each `Git2Impl` narrows it to its own.
- Generated sources stay in `target/` and are never edited or committed.

The api calls `Git2Loader.git2().git_repository_open(...)`. The `Git2`
reference is a constant with one implementation per JVM, so the
`invokeinterface` is monomorphic and C2 inlines it into the jextract downcall:
after warm-up a call costs the same as calling jextract's static method.
Only the host family's classes are loaded.
