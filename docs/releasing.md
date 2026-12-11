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

libgit4j-libgit2 and libgit4j are released separately, with independent
versions; see
[Two release cycles]({{ site.baseurl }}{% link building.md %}#two-release-cycles).

libgit4j-libgit2 is released by merging a new `<libgit2.version>` or
`<libgit2.build>` into `main`: `.github/workflows/main.yml` builds and tests
it on every platform, and publishes the jar it tested from two independent
jobs, one for Maven Central (signed) and one for GitHub Packages. Only once
Maven Central has it does it create the `libgit2-v<version>` GitHub release
and open a pull request that moves libgit4j to the new version and to its next
patch version, because the api build resolves libgit4j-libgit2 from Central
and that release marks it as there. A Central failure, such as the monthly
size limit, fails its own job and shows in the run, but does not block GitHub
Packages; the next push to `main` builds the jar again and retries Central.
The two registries are written separately, so a rebuild could leave them
holding different builds of one version. Once the version is released,
`main.yml` closes that gap: it copies Central's files to GitHub Packages only
after verifying each one's signature, and it fails if GitHub Packages already
serves a jar other than the one in the release's `SHA256SUMS`.

libgit4j is released by publishing a GitHub release tagged `v<major>.<minor>.<patch>`:

1. `.github/workflows/release.yml` rejects any other tag.
2. The CI [platform matrix]({{ site.baseurl }}{% link architecture.md %}#platforms) runs
   every test on each platform's runner against the libgit4j-libgit2 in
   `<libgit4j-libgit2.version>`.
3. The `package` job builds the api jar, its sources and Javadoc jars and its
   consumer POM once with `-Drevision=<version>`, and two independent jobs
   publish those files; one failing does not stop the other:
   - `central`: `.github/scripts/publish-to-central.sh`, the script that also
     publishes libgit4j-libgit2, signs them, uploads them through the Central
     Publisher API and waits until Maven Central has published them; it fails
     on any other outcome.
   - `github-packages`: `.github/scripts/publish-to-github-packages.sh`, also
     shared with libgit4j-libgit2, first probes the repository's GitHub
     Packages Maven registry for all four files: all present skips the upload,
     only some present fails and names the missing ones. Otherwise it uploads
     them with `deploy:deploy-file`; if that fails, it probes again and
     succeeds only if all four are now there, as after a concurrent upload.

   Once either succeeds, the `attach` job attaches the jars to the release.

A release is not published unless every platform in the matrix passed.

To publish an existing release again, for example after Central rejected an
upload, run the Release workflow by hand with the release's tag. It skips the
platform matrix, so it first requires the tag's GitHub release and a
successful `ci` check on the tag's commit, then runs the same two jobs from
that tag, with the JDK version in the tag's `.java-version`, or in the
workflow's own for a tag that predates it. A version
already on Central or on GitHub Packages is left as it is.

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

The same registry holds libgit4j-libgit2.

## Documentation

`.github/workflows/docs.yml` builds this site from `docs/` and deploys it to
GitHub Pages on a push to `main` that changes `docs/` or the workflow, and on a
manual run; pull requests only build it, as a check. Publishing on releases
comes with the aggregated Javadoc, at
[`/libgit4j/api/`]({{ site.baseurl }}{% link api/index.md %}), once the Maven
build exists.

## Dependency updates

- Dependabot opens PRs for Maven dependencies and GitHub Actions.
- libgit2 is not a Maven dependency, so a scheduled workflow bumps it instead;
  see [libgit2 updates]({{ site.baseurl }}{% link building.md %}#libgit2-updates).
- Consumers depend on libgit4j through a version property, so their own
  Dependabot picks up new releases.
