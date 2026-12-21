---
title: Home
nav_order: 1
---

# libgit4j
{: .fs-9 }

Git for Java 25 on libgit2, with SHA-1 and SHA-256 repositories.
{: .fs-6 .fw-300 }

[Read the design]({{ site.baseurl }}{% link introduction.md %}){: .btn .btn-primary .fs-5 .mb-4 .mb-md-0 .mr-2 }
[View on GitHub](https://github.com/marvinformatics/libgit4j){: .btn .fs-5 .mb-4 .mb-md-0 }

---

{: .warning }
> libgit4j is in its 0.x releases on Maven Central: the API is usable and
> tested on every platform, and names may still change before 1.0.

## What it is

libgit4j is a Java 25 library that calls [libgit2](https://libgit2.org) through
the Foreign Function & Memory API (FFM). There is no JNI: bindings are generated
by jextract during the Maven build. The public API follows
[git2-rs](https://github.com/rust-lang/git2-rs), the Rust binding of libgit2,
with a few conveniences inspired by
[LibGit2Sharp](https://github.com/libgit2/libgit2sharp).

libgit2 for every supported platform ships inside one jar, so no system git or
libgit2 installation is needed.

## Quick start

`Git` is the front door: git's everyday commands on one repository.

```java
GitBuilder me = Git.local()
    .withCredentials("x-access-token", token)
    .withSigner(Signer.ssh(Path.of(System.getProperty("user.home"), ".ssh", "id_ed25519")));

try (Git git = me.clone("https://github.com/octo/hello.git", Path.of("hello"))) {
  git.addAll();
  CommitResult commit = git.commit().all().signed().message("Update").call();
  System.out.println(commit);
  git.push();
}
```

`Git.local()` is git as this machine runs it, with `user.name` and
`user.email` from its config; `Git.builder()` starts from nothing but the
repository's config. Both return a `GitBuilder` whose `open`, `init` and
`clone` build a `Git` that owns the repository. A local command without
arguments, such as `git.commit()`, is a builder that runs on `call()`;
`git.commit("message")` runs at once, as do `push()`, `fetch()` and `pull()`,
with the credentials given once. Every command returns a result that prints
as the git command line and its output, such as `$ git commit -a -S -m Update`
and `[main 1a2b3c4] Update`. For anything else, `git.repo()` is the
git2-rs-shaped `Repository` underneath.
[Examples]({{ site.baseurl }}{% link examples.md %}) shows every `Git`
command; [Going deeper]({{ site.baseurl }}{% link advanced.md %}) shows the
`Repository` API, its handles and its limits.

## Why

GitHub serves SHA-256 repositories, in
[public preview since 2026-12-03](https://github.blog/changelog/2026-12-03-sha-256-git-repositories-are-now-in-public-preview/),
and JGit, the standard pure-Java git
library, cannot read them: as of JGit 8.0.0 its `ObjectId` is still fixed at 20
bytes. SHA-256 support is a long-open request,
[eclipse-jgit/jgit#73](https://github.com/eclipse-jgit/jgit/issues/73).

libgit2 added experimental SHA-256 support in version 1.6.1. It had to be
turned on with the `EXPERIMENTAL_SHA256` CMake flag and worked only for bare
repositories. Version 1.7 completed it, and version 2.0 makes it supported
([libgit2 changelog](https://github.com/libgit2/libgit2/blob/main/docs/changelog.md)).

libgit4j uses libgit2 2.x, so Java code can clone, fetch and push both SHA-1 and
SHA-256 repositories. For code that uses JGit today,
[Coming from JGit]({{ site.baseurl }}{% link coming-from-jgit.md %}) maps its
calls to libgit4j's.

## Status

| Stage | State |
|:------|:------|
| [Spike]({{ site.baseurl }}{% link roadmap.md %}#spike) | Done |
| [`Git` facade]({{ site.baseurl }}{% link examples.md %}) | Released: everyday commands, merge, rebase, cherry-pick, revert, stash, remotes and mv |
| [v1 API]({{ site.baseurl }}{% link planned-api.md %}) | In 0.x releases; names may change before 1.0 |
| [Maven Central releases]({{ site.baseurl }}{% link releasing.md %}) | Published from GitHub releases |

## Coordinates

- groupId and Java package root: `{{ site.group_id }}`
- the API: `{{ site.group_id }}:libgit4j-api`, the only dependency to add; see
  [Getting started]({{ site.baseurl }}{% link introduction.md %}#getting-started)
- libgit2 and its bindings for every
  [platform]({{ site.baseurl }}{% link architecture.md %}#platforms), one jar:
  `{{ site.group_id }}:libgit4j-libgit2:<libgit2 version>-<build>`, a
  dependency of the API that consumers never call
- Git LFS, opt in: `{{ site.group_id }}:libgit4j-lfs`, released with the API
  under the same version; see [Git LFS]({{ site.baseurl }}{% link lfs.md %})
- Published to Maven Central from GitHub releases; the
  [API reference]({{ site.baseurl }}/api/) is the Javadoc of `main`

## License

libgit4j is licensed under the Apache License 2.0. libgit4j-libgit2 includes
libgit2's own `COPYING` alongside each platform's binary. The Linux binaries
link OpenSSL statically, so their directories also hold OpenSSL's license as
`OPENSSL-LICENSE.txt`; macOS and Windows use the system TLS.
