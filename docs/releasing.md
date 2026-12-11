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
Packages; the next push to `main` retries Central.

Both registries and the GitHub release hold the same bytes of a version by
construction. Before publishing, `.github/scripts/published-files-source.sh`
probes both registries once and picks where every job takes the four files
from: Maven Central if it has the version, else GitHub Packages if it has it,
else this run's build. A registry that already has the version is skipped. So
once either registry has a version, the other one and the GitHub release get
its files, never a rebuild: `.github/scripts/fetch-published.sh` downloads
them, from Central only with a valid `.asc` signature by the release key for
each. Only a version neither registry has is published from the build, and
then both jobs publish that one build. Neither workflow runs twice at once, so
no other build can land in between. The `libgit2-v<version>` release targets
the commit that built its files: the run's own commit for a fresh build, else
the last commit that changed `<libgit2.version>` or `<libgit2.build>`.

libgit4j is released by publishing a GitHub release tagged `v<major>.<minor>.<patch>`:

1. `.github/workflows/release.yml` rejects any other tag.
2. The CI [platform matrix]({{ site.baseurl }}{% link architecture.md %}#platforms) runs
   every test on each platform's runner against the libgit4j-libgit2 in
   `<libgit4j-libgit2.version>`.
3. The `package` job builds the api jar, its sources and Javadoc jars and its
   consumer POM once with `-Drevision=<version>`. Two independent jobs publish
   the files from the source picked as above, each only to a registry that
   lacks the version; one failing does not stop the other:
   - `central`: `.github/scripts/publish-to-central.sh`, the script that also
     publishes libgit4j-libgit2, signs them, uploads them through the Central
     Publisher API and waits until Maven Central has published them; it fails
     on any other outcome.
   - `github-packages`: `.github/scripts/publish-to-github-packages.sh`, also
     shared with libgit4j-libgit2, uploads them with `deploy:deploy-file`. The
     probe before it fails if the registry has only some of the four files,
     naming the missing ones; delete that package version and run again.

   Once either succeeds, or a registry already had the version, the `attach`
   job attaches the jars from that same source to the release.

A release is not published unless every platform in the matrix passed.

To publish an existing release again, for example after Central rejected an
upload, run the Release workflow by hand with the release's tag. It skips the
platform matrix, so it first requires the tag's GitHub release and a
successful `ci` check on the tag's commit, then runs the same two jobs from
that tag, with the JDK version in the tag's `.java-version`, or in the
workflow's own for a tag that predates it. A version
already on Central or on GitHub Packages is left as it is, and the registry
that lacks it gets the other one's files, not this run's build.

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
