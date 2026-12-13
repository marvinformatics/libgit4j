---
title: Roadmap
nav_order: 5
---

# Roadmap
{: .no_toc }

1. TOC
{:toc}

---

## Spike

{: .note }
> Done. Each answer is now an integration test that runs on every platform:
> `CloneIT` clones SHA-1 and SHA-256 repositories over smart HTTP and clones a
> revision id at depth 1, and `FirstLibgit2CallIT` loads libgit2 on each
> platform's own runner.

A throwaway test using jextract output against libgit2 2.0.0-rc.1 answered
three questions before the library was built:

1. **SHA-256 over smart HTTP.** Does libgit2 fetch a SHA-256 repository over
   smart HTTP, negotiating `object-format=sha256`, and is protocol v2 needed?
   Tested against a local `git http-backend` serving a
   `git init --object-format=sha256` repository. If this fails, the project
   stops here.
2. **Fetch an unadvertised id at depth 1.** Does libgit2 fetch a commit id that
   no ref advertises, like `git fetch --depth 1 origin <sha>`? If not, the
   fallback is a full clone followed by `revParse`.
3. **Loading on amd64 and arm64.** Does the `libgit2.so` built on each platform
   load on `eclipse-temurin:25` on both architectures?

## v1

The [API]({{ site.baseurl }}{% link planned-api.md %}), released in 0.x versions while names may still change, built and tested by the CI
[platform matrix]({{ site.baseurl }}{% link architecture.md %}#platforms) and released to
Maven Central. Acceptance tests:

- clone and shallow fetch of SHA-1 and SHA-256 repositories
- abbreviated ids and `origin/<branch>`
- a submodule, with a SHA-256 parent and a SHA-256 child
- token credentials against an authenticated HTTP endpoint, sent only to the
  operation's origin
- error codes for a missing commit, bad credentials and an occupied clone path
- retries of transient network failures with `Retryer.Default`

Every download in the build is pinned by version and sha256.

## Consumers

The first consumer is a service whose clone step must handle
SHA-1 and SHA-256 repositories. It will depend on libgit4j through a version
property so Dependabot can bump it.
