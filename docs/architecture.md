---
title: Design and architecture
nav_order: 3
---

# Design and architecture
{: .no_toc }

1. TOC
{:toc}

---

## Modules

```
libgit4j/
  pom.xml        parent: Java 25, versions as properties
  libgit2/       libgit4j-libgit2: libgit2 for every platform and its bindings
    libgit2/     git submodule pinned at a libgit2 release tag
    src/jextract the bound and deliberately unbound libgit2 symbols
  api/           libgit4j-api: the public git2-rs-shaped API
  lfs/           libgit4j-lfs: opt-in Git LFS, an api Extension with a Feign client
  tests/         integration tests against real SHA-1 and SHA-256 repositories
```

| Module | Package | Exported |
|:-------|:--------|:---------|
| `api` | `com.marvinformatics.libgit4j` (git2-rs's `build::RepoBuilder` is `CloneBuilder`, `build::CheckoutBuilder` is `CheckoutOptions`) | Yes |
| `lfs` | `com.marvinformatics.libgit4j.lfs` (`Lfs`) | Yes |
| `libgit2` | `com.marvinformatics.libgit4j.internal.ffi` (`Git2`, `Git2Loader`) | Only to `api` |
| `libgit2` | `com.marvinformatics.libgit4j.internal.ffi.<linux\|macos\|windows>` (jextract output) | No |

Consumers and tests use only the exported packages. Both jars are JPMS
modules, `com.marvinformatics.libgit4j` and
`com.marvinformatics.libgit4j.libgit2`; on the module path, grant both native
access with
`--enable-native-access=com.marvinformatics.libgit4j.libgit2,com.marvinformatics.libgit4j`,
on the class path with `--enable-native-access=ALL-UNNAMED`.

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
| Linux x86_64, musl (Alpine) | `linux-musl-x86_64` | `ubuntu-24.04`, tests in an Alpine container |
| Linux aarch64, musl (Alpine) | `linux-musl-aarch64` | `ubuntu-24.04-arm`, tests in an Alpine container |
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
libgit2 job and the test rows. `.github/scripts/markdown-only.sh`
decides from the files the pull request's merge commit changes against its
base: every one ends in `.md` and none is `docs/introduction.md`,
`docs/examples.md` or `docs/advanced.md`, whose examples `DocsExamplesTest`
checks, or under `libgit2/`, whose changes bump
libgit4j-libgit2. Pushes to `main` and releases always run everything. The
`brain` job runs on every build: one Linux job that checks `brain/` with
`.github/scripts/CheckBrain.java` and the runner's own JDK 25, building
nothing. The `ci` job passes when the brain check passed and, unless only
markdown changed, every test row picked passed too.

The `rows` job picks the test rows. A pull request that leaves `libgit2/`
alone, so it uses the libgit4j-libgit2 already published, runs one row:
linux-x86_64 on `ubuntu-24.04`, with every test, plus the two musl rows if it
changes the Alpine image or `on-alpine.sh`. A pull request that changes
`libgit2/` builds a new libgit4j-libgit2 and runs every row, as do pushes to
`main` and releases, all with every test. Broken `main` rejects merges:
while the latest finished `Main` run on `main`, ignoring cancelled ones, did
not pass, `ci` fails on every pull request that changes more than markdown,
naming and linking that run. Only the pull request that fixes `main` merges
then, with admin bypass, once its review approves it and its own rows pass.

Every job that runs Maven sets up through `.github/actions/setup-build` as
its first step, then builds with `-o`. The action restores up to three
caches:
- the JDK setup-java installs, keyed by distribution, `.java-version`, OS and
  architecture;
- the Maven cache: the Maven repository and the wrapper's Maven distribution,
  one cache that every job on every OS shares;
- jextract, for the jobs that build the libgit2 module.

The Maven cache is keyed by:
- every `pom.xml`;
- `.mvn/maven.config` and `.mvn/settings.xml`, whose resolver settings and
  repositories change what is downloaded;
- the wrapper properties and the `mvnw` and `mvnw.cmd` scripts, which pick
  the Maven distribution and the directory it is unpacked to;
- the action itself, whose fill decides what the cache holds;
- whether the run assembles the libgit4j-libgit2 the api depends on, which
  the cache then lacks.

One job per run talks to Maven Central. The `libgit4j-libgit2 version` job
looks the Maven cache key up (actions/cache with `lookup-only`), which takes
a second. On a hit, as on most runs, every job restores the cache and no job
waits for another. On a miss, for example any `pom.xml` edit, the `fill the
Maven cache` job, on Linux, downloads what is missing and saves the cache,
and every other Maven job of the run waits for it: the native libgit2 jobs,
the assemble job, the test rows, and on `main` the snapshot jobs. They then
restore the exact key and download nothing; a job that finds no cache fails
rather than download, and each checks that the wrapper ran the cached Maven
distribution. When every job filled itself on a miss, about 17 jobs asking
Central for the same files at once got HTTP 429.

The repository lives in `.m2-repository` and the wrapper's distributions in
`.m2-wrapper`, both in the workspace (git ignores them), and
`~/.m2/repository` and `~/.m2/wrapper` link to them (junctions on Windows).
actions/cache stores paths relative to the workspace and saves none outside
it, so the cache holds the same directories on Linux, macOS and Windows. On a
Windows runner the workspace and the home directory sit on different drives,
so `~/.m2` itself could not be shared. The key hashes the files' git blob ids
rather than their checked-out bytes, because Windows checks text out with
CRLF and `hashFiles` would give Windows a key of its own. The cache is saved
and restored with `enableCrossOsArchive`, and its contents are plain jars,
POMs and the Maven distribution, the same on every OS. `mvnw` unpacks the
distribution into a directory named by a Java `hashCode` of its URL, and
`mvnw.cmd` into one named by the URL's SHA-256, so the fill unpacks it once
and copies it to the second name, and one key serves both scripts. jextract,
which differs by OS and architecture, has its own small cache, keyed by its
pinned version and the runner's OS and architecture. Only the fill job, the
libgit2 module's jobs and the rows that test a new libgit4j-libgit2 restore
it, and it stays out of the Maven cache.

On a miss the fill restores the newest saved cache (`restore-keys`), so only
what changed since comes from Maven Central: usually little. It then
downloads the wrapper's Maven distribution, fills the repository with the
`dependency:go-offline` for the libgit2 module with the `libgit2` and `release`
profiles and for the rest with `dev` and `release`, builds the libgit2
module with `NativeLibraryTest` only, which needs no native library, and
runs an `install` with one unit test so the test plugins resolve too, plus
`-N deploy:help` for the deploy jobs. When the api depends on a
libgit4j-libgit2 that is not published yet, the fill installs the one it
builds, without native libraries, for the api to resolve, and leaves it out
of the cache. Such a cache gets a key of its own, the same hash with an
`-assembled` suffix, which the version job computes and passes to every Maven
job of the run. Once that libgit4j-libgit2 is published, runs on the same
POMs look up the key without the suffix, miss, and fill again with the
published jar; with one key, they would hit a cache that lacks it and fail
offline. The fill talks to Maven Central through the resolver's own 429
and `Retry-After` handling, with the ten retries `.mvn/maven.config` sets. It
is also the one step that logs each download, so its log shows what it
fetched from Central. Maven 4 hides transfers when it detects CI, so the
fill runs with `--force-interactive`, the only switch that brings them back.

The fill job saves the cache on any event, as the run's other jobs need it,
except a run by hand (workflow_dispatch), which saves nothing: a Release
run by hand would otherwise make its old tag's repository the nearest one
other fills restore.
GitHub scopes a pull request's caches to that pull request, so its later
runs reuse what it saved, while other pull requests see only `main`'s. The
JDK stays per runner and is saved only on `main`, by any job whose key
missed, so per-branch copies, such as a 750 MB macOS JDK per pull request,
never fill the quota. jextract is saved by whichever job missed it, on a
pull request or a push to `main`. Once `main`'s Maven key is saved, the main
workflow's `prune-caches` job, which runs after the build
and is the only job with `actions: write`, deletes the other
`maven-repository-` keys on `main` a day after a newer key superseded them,
so stale copies never fill the quota, while a pull request run that looked up
the old key before a `pom.xml` change merged can still restore it in its
later rows. Main runs one at a time, so two prunes never race. The project's own SNAPSHOTs, except a published libgit4j-libgit2
snapshot, are dropped before saving, as the cache must hold only published
files. The jobs that only upload files with
`deploy:deploy-file`, the libgit4j-libgit2 snapshot deploy and the GitHub
Packages publication, use the action's `module: deploy`, which never saves:
when no fill ran before it, as in a copy run, its fill is just
`-N deploy:help`, which fetches the deploy plugin, so the fill stays the only
step that talks to Maven Central and `deploy:deploy-file` is online only to
upload. The jobs that build the api and lfs snapshots on `main` and the
release jars run after the build's fill, so they build offline from the
cache it saved. So does the docs build that `main.yml` runs last, once the
libgit4j-libgit2 the api compiles against is published; run on its own, for
a pull request or by hand, the docs build is its own fill. The `ci` job needs
every test row, and is the one required check.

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
`module: libgit2`. Those jobs restore the Maven cache and their runner's
jextract, and download nothing from Maven Central: the fill already
resolved what the libgit2 module needs. The native jobs and the assemble job
run Maven with `-o`. The test rows of a new libgit4j-libgit2 version restore
their jextract too, so the binding tests against the assembled jar run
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
  in `Git2`, and each `Git2Impl` narrows it to its own. `mode_t` is widened
  from its C type even when only one family is built, so a local `-Plibgit2`
  build on macOS or Windows has the same `Git2` as the published jar.
- Generated sources stay in `target/` and are never edited or committed.

The api calls `Git2Loader.git2().git_repository_open(...)`. The `Git2`
reference is a constant with one implementation per JVM, so the
`invokeinterface` is monomorphic and C2 inlines it into the jextract downcall:
after warm-up a call costs the same as calling jextract's static method.
Only the host family's classes are loaded.
