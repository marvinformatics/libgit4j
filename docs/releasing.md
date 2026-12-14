---
title: Releasing
nav_order: 7
---

# Releasing
{: .no_toc }

1. TOC
{:toc}

---

## Release flow

`main` is outside the
[snapshot phase]({{ site.baseurl }}{% link building.md %}#snapshot-phase).
In that phase, nothing below runs: `main.yml` deploys snapshots to GitHub
Packages only, and `release.yml` refuses to release while the api depends on a
snapshot.

libgit4j-libgit2 and libgit4j are released separately, with independent
versions; see
[Two release cycles]({{ site.baseurl }}{% link building.md %}#two-release-cycles).

libgit4j-libgit2 is released by merging a new `<libgit2.version>` or
`<libgit2.build>` into `main`: `.github/workflows/main.yml` builds and tests
it on every platform, and publishes the jar it tested through
`.github/workflows/publish.yml`, the workflow libgit4j releases use too. Only once
Maven Central has it does it create the `libgit2-v<version>` GitHub release
and open a pull request that moves libgit4j to the new version and to its next
patch version, because the api build resolves libgit4j-libgit2 from Central
and that release marks it as there. That job reads `main` as it is when the
job runs, not the commit the run built. It opens nothing if `main` already
depends on the version, as when a bump merged while the run was going. A
Central failure, such as the monthly size limit, fails its own job and shows
in the run, but does not block GitHub Packages; the next push to `main`
retries Central.

Both registries serve the same bytes of a version, signatures included, and
the GitHub release attaches those jars. Before publishing,
`.github/scripts/published-files-source.sh` probes both registries once and
picks where the four files (jar, sources, Javadoc, POM) come from: Maven
Central if it has the version, else GitHub Packages if it has it, else this
run's build. Once either registry has a version, the other one and the GitHub
release get its files, never a rebuild: `.github/scripts/fetch-published.sh`
downloads them with their `.asc` signatures. Neither workflow runs twice at
once, so no other build can land in between. The `libgit2-v<version>` release
targets the commit that built its files: the run's own commit for a fresh
build, else the last commit that changed `<libgit2.version>` or
`<libgit2.build>`.

Every file is signed exactly once. A GPG signature embeds its creation time,
so signing again gives a different `.asc`. Unless both registries already
have every file and signature, `publish.yml` runs these jobs:

1. `sign` signs, with `.github/scripts/sign-missing.sh`, only the files that
   have no `.asc` yet, so a fresh build. It verifies all four signatures
   against the release key, then hands the eight files to both registry jobs.
2. `central` (`.github/scripts/publish-to-central.sh`) runs only when Central
   lacks the version. It verifies the signatures, never signs, and uploads
   the files through the Central Publisher API. It then waits until Maven
   Central serves them, and fails on any other outcome.
3. `github-packages` (`.github/scripts/publish-to-github-packages.sh`) uploads
   the version with `deploy:deploy-file` if the registry lacks it, then each
   `.asc` the registry lacks. It fails unless the registry serves every one of
   the eight files byte for byte. The registry refuses to replace a file; if
   it holds only some of the four files, the job fails naming the missing
   ones. Delete that package version and run again.

After `publish.yml`, even when one of its jobs failed, the calling workflow's
`compare` job runs `.github/workflows/compare-registries.yml`. It is a job of
its own, so a failed comparison never holds back the jobs that follow
publishing. `.github/scripts/compare-registries.sh` downloads the eight files
from both registries and fails unless:

- each file is byte-identical on both;
- every signature is valid;
- every `.md5`, `.sha1` and `.sha256` either registry serves holds the digest
  of that registry's copy of the file.

The run's summary shows the table. Run the workflow by hand to compare any
published version again.

### Requests to Maven Central

`repo.maven.apache.org` and `repo1.maven.org` rate-limit with HTTP 429, and
GitHub's runners share addresses, so CI asks Central only what it must:

- Whether Central has a version comes from the authenticated Central
  Publisher API, with the credentials the upload uses, never from the
  public pages: the directory page of a version Central lacks answers
  GitHub's runners with 429s for minutes. `.github/scripts/central-state.sh`
  reads whether the version is published and, if not, whether any
  deployment of it is still being validated or published.
  `.github/scripts/on-central.sh` turns that into true or false. It fails
  while such a deployment is unfinished, or on any error, so a version is
  never uploaded twice.
- Which files Central has for a published version comes from one request
  for its directory page (`.github/scripts/central-files.sh`). It replaces a
  probe per file. The comparison downloads only listed files, so checksum
  files a version never had cost no request.
- Central never changes a published version, so the comparison keeps the
  file list and the Central files of a passing run in the Actions cache. A
  re-run or a later comparison asks Central nothing. Actions caches are scoped
  per ref: a run restores what its own ref or `main` saved, and what it saves
  only its own ref sees. So the cache helps `main` runs and copies or
  comparisons dispatched from `main`; a Release run on a tag reuses `main`'s
  files at most, and nothing it saves helps any other run.
- After an upload, `publish-to-central.sh` reads that directory page once a
  minute until Central serves the version.
- Test rows, the snapshot deploys and the release build run Maven offline;
  `deploy:deploy-file` goes online only to upload. The run's fill job
  reaches Central only when the saved Maven cache misses: it restores the
  nearest saved repository and fetches the difference. A Release run by hand
  runs no build, so its package job is that fill, and it saves nothing. Two
  more downloads happen outside it: the deploy-mode jobs fetch the deploy
  plugin with `-N deploy:help` when their cache misses, and a runner whose
  jextract cache misses downloads jextract.
- A 429 is not a failure yet. Every request to Central or GitHub Packages but
  one goes through `registry_curl` (`.github/scripts/registry-curl.sh`),
  curl with `--retry 8 --retry-max-time 300`. curl treats 429, 408 and 5xx as
  transient: it waits what the answer's `Retry-After` asks, else 1, 2, 4...
  seconds, and gives up on a request after five minutes, or at once when
  `Retry-After` asks for longer. Only then does the job fail, naming the
  status. The one exception is the bundle upload to Central, which is never
  retried: a retry after an upload that reached Central would create a second
  deployment. During builds Maven's resolver retries 429 and 503 too: it waits
  what `Retry-After` asks, else 5, 10, 15... seconds, and gives up at once
  when `Retry-After` asks for more than five minutes. `.mvn/maven.config`
  raises its retries from 3 to 10
  (`aether.transport.http.retryHandler.count`), about four and a half minutes
  without `Retry-After`; the default 30 seconds was too short for a Central
  rate limit.

`.github/workflows/copy-published.yml`, run by hand with an artifact and a
version one registry already has, gives the other registry that version's
files and signatures through `publish.yml`, then compares them. Only files
without a signature anywhere are signed.

The copy refuses to start while a run of the workflow that publishes the
artifact has not finished: `main.yml` for libgit4j-libgit2, `release.yml` for
libgit4j-api and libgit4j-lfs. Run it again once that run is done. The check
happens only when the copy starts. A Main or Release run that begins after
that can still publish beside the copy, so hold merges to `main` and releases
until the copy finishes.

The copy does not join their concurrency group. GitHub keeps only one pending
run per group, so a copy waiting there would cancel a pending Main or Release
run.

GitHub Packages computes its own `.md5`, `.sha1` and `.sha256` for every file:
lowercase hex with no trailing newline. It ignores uploaded checksum files.
`publish-to-central.sh` writes Central's in that same format, so for every
file, `.asc` included, both registries serve byte-identical checksums.
Versions published before this rule, up to libgit4j-libgit2 2.0.0-rc.1-2, end
Central's `.md5` and `.sha1` with a newline and have no `.sha256` there. The
check therefore compares checksums by value.

libgit4j is released by publishing a GitHub release tagged `v<major>.<minor>.<patch>`:

1. `.github/workflows/release.yml` rejects any other tag.
2. The CI [platform matrix]({{ site.baseurl }}{% link architecture.md %}#platforms) runs
   every test on each platform's runner against the libgit4j-libgit2 in
   `<libgit4j-libgit2.version>`.
3. `release-artifact.yml` runs once for libgit4j-api and once for
   libgit4j-lfs, under the same version. Each finds which registries already
   have its artifact. Its `package` job builds the jar, its sources and Javadoc
   jars and its consumer POM once with `-Drevision=<version>`, from the JDK,
   Maven wrapper and dependencies the build cached. `publish.yml` signs and
   publishes them, as above.

   Once either registry has them, the `attach` job attaches the jars from
   that same source to the release.

   A tag without the artifact's module, such as one from before
   libgit4j-lfs existed, publishes nothing for that artifact.

A release is not published unless every platform in the matrix passed.

The two artifacts publish independently. libgit4j-lfs depends on libgit4j-api
of the same version, so if the api fails while lfs reaches Central, the lfs
release cannot be resolved until the api is published: run the Release
workflow by hand with the tag, which copies or builds only what a registry
lacks.

To publish an existing release again, for example after Central rejected an
upload, run the Release workflow by hand with the release's tag. It skips the
platform matrix, so it first requires the tag's GitHub release and a
successful `ci` check on the tag's commit. It then builds from that tag and
publishes with the workflow's own `publish.yml`. Every script it runs, the
registry probe included, comes from the branch it was started on, normally
`main`, so a fix to them on `main` applies without moving the tag; only the
build itself, with the tag's `setup-build`, comes from the tag. A version already on Central
or on GitHub Packages is not rebuilt: the registry that lacks it gets the
other one's files and signatures. Building needs the tag to carry
`.java-version` and `.github/actions/setup-build`, which every tag from v0.2.0
on does. v0.1.0 predates them, but GitHub Packages has it, so it is only ever
copied, never rebuilt.

### Using a release from GitHub Packages

Releases are on GitHub Packages as well as Maven Central. GitHub Packages needs
a token with `read:packages` even for a public package. Add the registry to
the build, with the token in the `github` server of `settings.xml`:

```xml
<repositories>
  <repository>
    <id>github</id>
    <url>https://maven.pkg.github.com/marvinformatics/libgit4j</url>
  </repository>
</repositories>
```

The same registry holds libgit4j-libgit2. With Maven 4, declare the
repository in a `settings.xml` profile instead, as libgit4j's own
`.mvn/settings.xml` does, so the token stays bound to that origin without a
warning.

## Documentation

`.github/workflows/docs.yml` builds this site from `docs/` and deploys it to
GitHub Pages:
- on every push to `main` whose build passed, so the site follows green `main`
  only. `main.yml` runs it once the libgit4j-libgit2 the api depends on is
  published (after its snapshot deploy or its Central release, when the push
  made one), so the deploy never races it;
- on a manual run.

The site build uploads its site under the name of its own attempt,
`github-pages-<attempt>`, and the deploy takes the artifact its build named.
Re-running a failed `main` run, such as one whose Central release hit HTTP
429, then deploys the site that attempt built, beside the artifact an earlier
attempt left; re-running only a failed deploy deploys the site its earlier
build uploaded.

Pull requests that change `docs/`, `api/`, the parent POM or the workflow only
build the site, as a check.

The `libgit4j-api` Javadoc is built first, with the `maven-javadoc-plugin`'s
`javadoc` goal after `compile`, and published at
[`/libgit4j/api/`]({{ site.baseurl }}/api/). So the API reference describes
`main`, as the rest of the site does. The api compiles against
libgit4j-libgit2, so the Javadoc needs that version published:
- When it is not, as on a pull request that bumps `<libgit2.build>`, the build
  skips the Javadoc with a notice.
- On `main` it then also skips the deploy, so the live site never loses its API
  reference.

The Javadoc of each release is also on Maven Central, as
`libgit4j-api-<version>-javadoc.jar`.

## Dependency updates

- Dependabot opens PRs for Maven dependencies and GitHub Actions.
- libgit2 is not a Maven dependency, so a scheduled workflow bumps it instead;
  see [libgit2 updates]({{ site.baseurl }}{% link building.md %}#libgit2-updates).
- Consumers depend on libgit4j through a version property, so their own
  Dependabot picks up new releases.
