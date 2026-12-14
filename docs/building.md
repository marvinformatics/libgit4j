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

A multi-module Maven build: `api` and `tests` always, and `libgit2` only with
`-Plibgit2`, to change or test libgit4j-libgit2 itself.
`jgit` (`libgit4j-jgit`) is built on its own branch and is not yet one of the
parent pom's modules. See
[Design and architecture]({{ site.baseurl }}{% link architecture.md %}#modules).

## Requirements

- JDK 25
- Nothing else: the Maven wrapper (`./mvnw`, `mvnw.cmd` on Windows) fetches
  Maven 4, and the api uses libgit4j-libgit2 from Maven Central
- In the [snapshot phase](#snapshot-phase), when `<libgit4j-libgit2.version>`
  ends in `-SNAPSHOT`, either a GitHub token in `~/.m2/settings.xml` or a
  native build with `-Plibgit2`

## Snapshot phase

The snapshot phase ended with libgit4j-libgit2 `2.0.0-rc.1-4`, before 0.3.0;
`main` is outside it, so a merge deploys no snapshot. The rest of this
section describes the phase, should a later one start.

Until every example planned for 0.3.0 worked, libgit4j published snapshots
only, and only to GitHub Packages: `<libgit2.build>` ended in `-SNAPSHOT`,
such as `4-SNAPSHOT`, and the api depended on that same snapshot. Every merge
into `main` deployed `libgit4j-api` and `libgit4j-lfs` at `<revision>`, and a
merge that built a new libgit4j-libgit2 deployed it first. Nothing went to
Maven Central, and no `libgit2-v<version>` GitHub release or bump pull request
was made. Releases already on Central, such as `2.0.0-rc.1-3`, stayed as they
were.

GitHub Packages asks for a token even for public packages. The project's
settings, `.mvn/settings.xml`, which Maven 4 reads besides `~/.m2/settings.xml`,
declare it as the repository `github`, for snapshots only, so a build reads
the token from a `server` of that id in `~/.m2/settings.xml`. A classic token
with only the `read:packages` scope is enough:

```xml
<settings>
  <servers>
    <server>
      <id>github</id>
      <username>your GitHub login</username>
      <password>your token</password>
    </server>
  </servers>
</settings>
```

Without a token, build libgit4j-libgit2 on your machine instead, with
`-Plibgit2`; see [Building libgit4j-libgit2](#building-libgit4j-libgit2). A consumer of the
snapshots declares the same repository and server in its own build.

Maven 4 sends a server's credentials only to the origins that settings
declare under that server's id (`maven.repository.credentialScope=origin`,
its default). Declaring the repository in settings rather than in the pom
binds the token to `https://maven.pkg.github.com`, so Maven neither warns
that it sends the credentials for a repository that `settings.xml` does not
declare, nor would send them to a `github` repository some dependency's pom
declares elsewhere. It also keeps the repository out of the published POMs.

In CI, `setup-java` writes that `github` server with the job's
`GITHUB_TOKEN`, and each job's cache-fill step resolves the snapshot with
`packages: read`, while the build after it stays offline. Pull requests from forks get a read-only
`GITHUB_TOKEN`, which should still read this repository's packages. If
GitHub Packages refuses it (401 or 403), the fork's pull request treats the
snapshot as unpublished, with a warning, and builds libgit4j-libgit2 itself;
any other run fails on such a refusal. No real fork has tried this yet.

The phase ends with one pull request that drops `-SNAPSHOT` from
`<libgit2.build>` and `<libgit4j-libgit2.version>`. Merging it releases
libgit4j-libgit2 to both registries as below, and `release.yml` refuses to
release libgit4j while the api depends on a snapshot.

## Two release cycles

libgit4j publishes three artifacts in two release cycles; libgit4j-lfs shares
libgit4j-api's version:

| Artifact | Version | Released |
|----------|---------|----------|
| `libgit4j-libgit2` | `<libgit2 tag>-<build>`, e.g. `2.0.0-rc.1-1` | on a libgit2 release, or with a new build for an upstream incident such as an OpenSSL CVE |
| `libgit4j-api` | semver, tags `v1.2.3` | whenever libgit4j has features or fixes, and after every libgit4j-libgit2 release |
| `libgit4j-lfs` | the same version as `libgit4j-api` | with every `libgit4j-api` release |

Three properties in the parent pom hold the versions:

| Property | Meaning |
|----------|---------|
| `<libgit2.version>` | the libgit2 tag that `libgit2/libgit2`, the submodule, is checked out at |
| `<libgit2.build>` | the build of that tag; with the tag it forms the libgit4j-libgit2 version the `libgit2` module builds |
| `<libgit4j-libgit2.version>` | the libgit4j-libgit2 version the api depends on |

Every step after a change is a pull request that a workflow opens as
`marvinformatics[bot]`, the `marvinformatics` GitHub App, so that its checks
run; see [Secrets](#secrets):

1. A pull request that changes `libgit2/` must move `<libgit2.version>` or
   `<libgit2.build>`; CI fails otherwise. When it does not, for example a
   Dependabot update of `libgit2/Dockerfile`,
   `.github/workflows/libgit2-build-bump.yml` opens a pull request into its
   branch that increments `<libgit2.build>`. It runs on `pull_request`, not
   `pull_request_target`, which GitHub blocks on public repositories by
   default. It acts only on branches of this repository, which get the bot
   secrets; fork pull requests get no secrets and are skipped. Only one
   change of the libgit4j-libgit2 version is open at a time: when another
   open pull request already moves `<libgit2.version>` or `<libgit2.build>`,
   such as the bump pull request of another branch, the workflow opens none
   and leaves a notice naming it, so no two pull requests claim the same
   build. Fold the change into that one, or update the branch once it
   merges, which runs the workflow again. Its runs queue one at a time, so
   two pull requests opened together cannot both claim the next build.
2. When it merges into `main`, `.github/workflows/main.yml` runs the build,
   which builds libgit2 and its bindings on all eight platforms once, tests
   them and assembles one jar. Two independent jobs publish exactly that jar,
   one to Maven Central and one to GitHub Packages, each only where the
   version is missing. Once either registry has the version, the other one and
   the GitHub release get that registry's files instead, never a rebuild, so
   all of them hold the same bytes; files from Central are each checked
   against their `.asc` signature by the release key. Once Central has the jar, it
   creates the GitHub release `libgit2-v<version>`: one archive per platform,
   the jar and `SHA256SUMS`. That release is what CI and `release.yml` take as
   "on Central", so they never ask Central, which rate-limits CI runners.
3. Once that release exists, it opens a pull request that sets
   `<libgit4j-libgit2.version>` to the new version and `<revision>` to the
   next libgit4j patch version.
4. After that merges, publishing the GitHub release `v<version>` releases
   libgit4j; see [Releasing]({{ site.baseurl }}{% link releasing.md %}).
   The release fails at once if `<libgit4j-libgit2.version>` is not on Maven
   Central yet.

Steps 2 and 3 are skipped when already done: each upload when its registry
has the version, the release when it exists, the pull request when one is open or
the api already depends on the version. A failed run is therefore fixed by
re-running it.

`<libgit2.build>` only goes up, with one exception. The snapshot phase used
build numbers 4 to 8 of `2.0.0-rc.1` for snapshots, some of which were deployed
to GitHub Packages. The pull request that ended it set the build to `4`, so the
releases on Maven Central run `2.0.0-rc.1-1` to `2.0.0-rc.1-4` with no gap. The
deployed snapshots stay on GitHub Packages, and a snapshot version never names
a release. The next change to `libgit2/` makes `2.0.0-rc.1-5`, a release whose
contents differ from the `2.0.0-rc.1-5-SNAPSHOT` before it.

## libgit4j-libgit2

One jar, no classifiers, holds:

- libgit2 for `linux-x86_64`, `linux-aarch64`, `linux-musl-x86_64`,
  `linux-musl-aarch64`, `macos-x86_64`, `macos-aarch64`, `windows-x86_64` and
  `windows-aarch64`;
- the jextract bindings generated on each OS family, in
  `com.marvinformatics.libgit4j.internal.ffi.linux`, `.macos` and `.windows`;
- `Git2`, the OS-neutral interface the api calls, and `Git2Loader`, which
  loads the host's libgit2 and returns that OS family's `Git2Impl`.

The bindings come from `git2.h` and `git2/sys/errors.h`, whose
`git_error_set_str` lets tests set libgit2's error without the deprecated
`giterr_*` functions.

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
2.28), pinned by digest so Dependabot updates it. `libgit2/build.sh
linux-musl-x86_64` (or `-aarch64`) builds for musl libc, as Alpine uses, in
the same project's musllinux_1_2 image. macOS and Windows build with the host
toolchain, and use SecureTransport and WinHTTP for HTTPS.

On Linux, `Git2Loader` picks the musl library when the process has musl's
dynamic loader or libc mapped (`/ld-musl-` or `/libc.musl-` in
`/proc/self/maps`), and the glibc one otherwise. glibc and musl share the
Linux bindings: jextract output depends on the OS and its type sizes, which
are the same. musl builds are tested on GitHub's Ubuntu runners inside an
Alpine image, `.github/alpine/Dockerfile`, Temurin's pinned JDK 25 image plus
git and ssh-keygen at pinned versions, through `.github/scripts/on-alpine.sh`.
Alpine serves only the latest revision of each package, so a security release
of git or OpenSSH removes the pinned one and `apk add` fails. Dependabot bumps
the base image; the daily `Alpine apk bump` workflow runs
`.github/scripts/alpine-apk-bump.sh`, which reads the package index of the
image's Alpine release for x86_64 and aarch64, and opens a pull request moving
each pin to the version served now. That pull request runs the musl rows. To
do it by hand, run the script and commit the Dockerfile.

On every platform, SSH goes through libssh2, built statically with OpenSSL as
its crypto backend. OpenSSL is also built statically, and on Linux it serves
HTTPS too. Both come from releases pinned by version and sha256 in
`libgit2/Dockerfile`; `build.sh` reads those same `ARG`s on macOS and Windows.
There it also hides pkg-config from libgit2's configure step, which would
otherwise link a libssh2 the host has installed, such as Homebrew's, in place
of the static one.

OpenSSL is the only libssh2 backend with ed25519 keys. WinCNG has none and
offers ECDSA only behind a build flag, and mbedTLS has none either. libssh2 is
built with `LIBSSH2_NO_RSA_SHA1` and without `LIBSSH2_DSA_ENABLE`, so, like
OpenSSH's defaults, it accepts ed25519, ECDSA and RSA with SHA-2
(`rsa-sha2-256`/`512`), but neither SHA-1 `ssh-rsa` nor DSA.
`src/build/libssh2-check` lists libssh2's host key algorithms after each build
and fails on any other set. On macOS and Windows, OpenSSL is built with
`no-autoload-config`, so it reads no `openssl.cnf` from a path that a user
could write to. Linux keeps loading the distribution's root-owned
configuration.

Negotiate (Kerberos) authentication uses GSS.framework on macOS, and SSPI and
WinHTTP's own on Windows. It is off on Linux, where it would need the system's
GSSAPI library. The CI `native` job fails if libgit2 links anything beyond the
system's base libraries: libc (glibc's or musl's), libpthread, libdl, librt,
libm and the dynamic loader on Linux, `/usr/lib` and the system frameworks on
macOS, and on Windows the `api-ms-win-*` API sets and DLLs in
`C:\Windows\System32`, except the Visual C++ runtime (`vcruntime*`, `msvcp*`,
`concrt*`), which a runner may have installed there but a user's machine may
not. The license texts of OpenSSL (`OPENSSL-LICENSE.txt`) and libssh2
(`LIBSSH2-COPYING`) ship next to each library.

A local build holds only the host's platform and OS family; CI assembles the
jar with all eight platforms and all three OS families.

CI builds libgit4j-libgit2 from source whenever its version has no
`libgit2-v<version>` GitHub release. `main` creates that release only after
fetching the published jar back from Maven Central, so the release proves
publication without asking Maven Central, which rate-limits CI runners.
`.github/scripts/assemble-libgit2.sh <dir>` assembles the full jar
from the `native-*` and `bindings-*` artifacts of a CI run, for example after
`gh run download <run> -p 'native-*' -p 'bindings-*' -D <dir>`.

## Binding tests

`mvnw test` with `-Plibgit2` runs, on each of the eight CI platforms:

- `BindingsCoverageTest`: every function, struct, typedef, union and constant
  that libgit2's headers declare, `git2.h` and every `git2/sys/*.h` as
  `libgit2/src/jextract/libgit2.h` includes them and jextract's
  `--dump-includes` lists them, is in `libgit2/src/jextract/includes.txt`
  (bound) or in `libgit2/src/jextract/not-bound.txt` (left out, with a
  reason), never both, and neither list names a symbol libgit2 no longer
  declares. It also reads the export table of the libgit2 library it loads
  (ELF, Mach-O or PE) and fails on any exported `git_` symbol in neither list,
  so a symbol in a header `libgit2.h` misses still fails the build.
- `BindingsParityTest`: every bound function, constant and struct exists in
  the bindings of each OS family in the build, and `Git2` maps every function,
  constant and struct accessor of each family, and the function type of every
  function pointer field, such as `git_writestream$write`. `Git2Generator`
  also fails when a jextract class yields no members, or declares a function
  type it does not turn into a callback, so a change in jextract's output
  format cannot silently drop bindings.
- `BindingsLoadTest`: the host's bindings load against the bundled libgit2
  and every bound function resolves to a symbol and a downcall handle.

The runners first run these tests on the bindings they generate. Once the jar
is assembled, each of the eight platforms runs them again against the classes and
libraries inside the jar, the ones that ship, with
`.github/scripts/test-libgit2-jar.sh <jar> <mvnw>`.

### When the coverage test fails after a libgit2 bump

The failure lists each new symbol as a ready-to-paste line with its header:

```
--include-function git_foo_new   # git2/foo.h
```

1. Paste the line into `libgit2/src/jextract/includes.txt` to bind the symbol.
   libgit4j-libgit2 binds everything libgit2 offers. Only three kinds of
   symbol go into `libgit2/src/jextract/not-bound.txt`, followed by
   `# <reason>`:
   - opaque structs, declared but never defined;
   - declarations libgit2 does not export;
   - types of dependencies libgit4j does not build.
2. Remove any symbol the stale-symbol test lists from both files.
3. When the export-table test lists a symbol, include its header in
   `libgit2/src/jextract/libgit2.h`, or declare it there when libgit2 exports
   it from an internal header only, then bind it as in step 1.
3. Run `./mvnw clean install -Plibgit2` again; the parity and load tests then
   check the new bindings on every OS family in CI.

## Tests

- Unit tests: `./mvnw test`
- Integration tests are named `*IT` and run only with
  `./mvnw clean install -Pdev`
- The `tests` module holds the tests against real repositories: local ones as
  `*Test`, server-backed ones as `*IT`. The git CLI builds their repositories
  and checks what libgit4j wrote, so it must be git 2.29 or newer.
- A class annotated `@BothFormats` runs every test once on SHA-1 and once on
  SHA-256; its `@Parameter ObjectFormat format` field says which.
- Each git process costs far more on Windows and macOS runners than on Linux,
  so a generated history is written with one `git fast-import` through
  `FastImport`, and built once per class and object format in a
  `@BeforeParameterizedClassInvocation` when its tests only read it.
- JUnit runs test classes and their methods concurrently in every module, set
  in each module's `src/test/resources/junit-platform.properties`, with as
  many threads as the machine has cores. Each test owns its repositories and
  temporary directories, and never shares a `Repository` with another thread.
  - A test that changes process-wide state runs alone, in a small class of
    its own marked `@Isolated`. That covers the server timeouts, the config
    search paths and the files under them, such as the XDG attributes file.
    A method-level global lock would make JUnit run the method's whole class
    alone, so `ProcessWideExamplesIT` and `LfsXdgAttributesIT` hold these
    tests apart from `DocsExamplesIT` and `LfsIT`.
    `RestoresProcessWideSettings` puts the settings back after an example
    that changes them. A named `@ResourceLock` fits only state that the
    tests taking it alone can see, such as this JVM's filter spill files.
  - A test that injects failures into the git server or counts its requests
    starts a server of its own with `Fixture.startOwnServer()`, over the same
    repositories, so concurrent tests on the class's shared server neither
    see its failures nor add to its counts.
- The `tests` module reads no system config and takes its global and XDG config
  from `tests/target/home`, so libgit2 never reads your own git config.
  `IsolatedGitConfig`, a JUnit `LauncherSessionListener`, sets this up through
  `Libgit4j`'s config search paths before any test runs, the same way in
  surefire and failsafe. Failsafe also runs the integration tests without
  `SSH_AUTH_SOCK`, so your ssh-agent's keys never reach the SSH tests.
- `ApiCoverageTest` fails unless every libgit2 function libgit4j-libgit2
  binds is either called by the api's `src/main/java` or listed in
  `api/src/test/resources/not-wrapped.txt` with a reason. Remove each
  function from the list in the PR that wraps it; the test also fails on a
  listed function the api calls. libgit2's deprecated aliases stay listed.
- `.github/scripts/CheckBrain.java` fails unless every page under `brain/`,
  except `index.md` and `log.md`, has frontmatter with a `type` and a
  `title`, every relative link resolves, and `brain/index.md` lists every
  page. It needs only a JDK: `java .github/scripts/CheckBrain.java brain`.
  `BrainTest` runs it, so `mvnw test` checks the brain too.
- CI on a pull request runs the whole suite on linux-x86_64 only, or on every
  platform when the pull request changes `libgit2/`. `main` and releases
  always run every platform. While a test row failed or was skipped in
  `main`'s latest finished Main run, `ci` fails on every pull request; only
  the fix merges, with admin bypass. A change that may behave differently on
  macOS or Windows, such as paths, file modes, line endings or transports, is
  worth running on that OS locally.

## Pinned downloads

Every image and download in the build is pinned:

- by version and sha256, or by image digest
- no `latest` tags
- no `curl | sh`

jextract, for example, is downloaded by the build from jdk.java.net at a fixed
version, and its sha256 in the pom is verified before it is unpacked.

CI installs nothing on its runners: the test rows use the git, curl and unzip
that ship on each GitHub-hosted runner, and fail with a clear error if that git
is older than 2.29. All rows share one Maven cache, the repository and the
wrapper's Maven distribution, across Linux, macOS and Windows, keyed by the
POMs and wrapper files. On a hit each row restores it and builds at once; on
a miss one Linux job fills and saves it, the rows wait for that job, and no
row downloads anything from Maven Central.

## libgit2 updates

A scheduled workflow, `.github/workflows/libgit2-release.yml`, runs daily at
02:00 São Paulo time:

1. Picks the highest version among the releases and pre-releases of
   `libgit2/libgit2` whose major version is at least that of
   `<libgit2.version>`, so a patch release of an older line never opens a
   downgrade.
2. If it is not `<libgit2.version>`, moves the submodule, sets
   `<libgit2.version>` to the new tag and `<libgit2.build>` to 1.
3. Opens a PR titled `Bump libgit2 from X to Y` with the release notes.

Renovate with a regex manager is the alternative if the workflow proves
harder to maintain. Maven dependencies, GitHub Actions and the manylinux
images are updated by Dependabot. Its Docker updates of `libgit2/` come
grouped, as one pull request a day, and for that pull request the build bump
workflow opens the one pull request that increments `<libgit2.build>`. The
only Maven group is surefire and failsafe, which Apache releases together
from one project; every other dependency comes on its own.

## Secrets

| Secret | Scope | Used by |
|--------|-------|---------|
| `CENTRAL_TOKEN_USERNAME`, `CENTRAL_TOKEN_PASSWORD` | `marvinformatics` organization secrets, visible only to this repository | publishing to Maven Central, and checking whether Central has a version (`.github/scripts/central-state.sh`) |
| `GPG_PRIVATE_KEY`, `GPG_PASSPHRASE` | organization secrets, as above | signing; the key is an ed25519 primary key with no subkeys and no passphrase, so `GPG_PASSPHRASE` is empty |
| `BOT_APP_ID`, `BOT_PRIVATE_KEY` | organization secrets visible to all repositories, for Actions and for Dependabot | opening the bump pull requests as the `marvinformatics` GitHub App; pull requests opened with the default `GITHUB_TOKEN` run no checks, so there is no fallback |

The job that uploads to Maven Central runs in the `central` environment,
which GitHub creates on first use; organization secrets are readable from it,
and protection rules can be added there. The registry checks read the Central
token outside that environment: the jobs that find where a version is
published (in `release-artifact.yml`, `main.yml` and `copy-published.yml`)
ask the Central Publisher API with it, so a protection rule on `central` does
not cover them. Central checks signatures against the public key on a
keyserver, so the key must be on `keyserver.ubuntu.com` or `keys.openpgp.org`
before the first publish:

```bash
gpg --keyserver keyserver.ubuntu.com --send-keys <key id>
```

### The marvinformatics GitHub App

The bump workflows open pull requests with a short-lived installation token
from `actions/create-github-app-token`, scoped to Contents and Pull requests
write. Their commits and pull requests appear as `marvinformatics[bot]`, the
author, committer and sign-off of every bump commit. The app is installed on
all of the organization's repositories and needs:

- Repository permissions: Contents read and write (pushes the bump branches),
  Pull requests read and write (opens the pull requests and labels them), and
  Metadata read-only, which GitHub requires. The bumps never change
  `.github/workflows/`, so Workflows is not needed.
- No webhook; the app receives no events.
- `BOT_APP_ID` and `BOT_PRIVATE_KEY` as organization secrets for Actions and
  for Dependabot, so `libgit2-build-bump.yml` also works on Dependabot's pull
  requests.
