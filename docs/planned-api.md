---
title: Planned API (v1)
nav_order: 4
---

# Planned API (v1)
{: .no_toc }

1. TOC
{:toc}

---

{: .planned }
> Nothing on this page exists yet. Names lean to the git CLI, with git2-rs and
> LibGit2Sharp as the alternatives, and avoid clashes with Java (no
> `clone` method, which would collide with `Object.clone`). The snippets show
> intended usage; the first API pull request settles the actual names.

v1 covers what a clone-and-checkout consumer needs: clone and shallow fetch of
SHA-1 and SHA-256 repositories, revision parsing, checkout, config and
submodules.

The API has two layers. The core follows git2-rs, 1:1 with libgit2. A few
conveniences inspired by LibGit2Sharp sit on top, added only when a real caller
needs them; see [Conveniences](#conveniences) and the
[introduction]({{ site.baseurl }}{% link introduction.md %}#conveniences-inspired-by-libgit2sharp).

Every call works without options; each snippet shows the zero-config call
first. See
[convention over configuration]({{ site.baseurl }}{% link introduction.md %}#convention-over-configuration).

## Libgit2

Initialises libgit2 lazily, once per JVM. Exposes `features()`, `version()`,
`setServerTimeout` and `setServerConnectTimeout` (through `git_libgit2_opts`).

## Repository

`AutoCloseable`. One `Repository` per thread.

| Method | Purpose |
|:-------|:--------|
| `init(path)`, `init(path, InitOptions)` | Create a repository; `InitOptions.objectFormat(SHA256)` to deviate from the default |
| `open(path)` | Open an existing repository; the object format is detected |
| `remote(name, url)`, `findRemote(name)` | Create or look up a remote |
| `revparseSingle(spec)` | Resolve `<id>^{commit}`, abbreviated ids, `origin/<branch>` |
| `checkoutTree(obj, CheckoutBuilder)` | Check out a tree |
| `setHeadDetached(oid)` | Detach `HEAD` at a commit |
| `config()`, `submodules()`, `objectFormat()` | Config, submodules, SHA-1 or SHA-256 |

```java
// planned
try (Repository repo = Repository.open(path)) {
    ObjectFormat format = repo.objectFormat();
}

try (Repository repo = Repository.init(path, new InitOptions().objectFormat(ObjectFormat.SHA256));
     Remote origin = repo.remote("origin", url)) {
}
```

Everything a `Repository` returns that wraps a native handle (`Remote`,
`GitObject`, `Reference`, `Config`, `Submodule`) is `AutoCloseable` and is
closed by the caller, in try-with-resources.

## RepoBuilder

`RepoBuilder`, in the `com.marvinformatics.libgit4j.build` package like
git2-rs's `build` module, clones a repository: `fetchOptions`, `bare`,
`cloneTo(url, path)`. SHA-1 and SHA-256 remotes need no option.

```java
// planned
try (Repository repo = new RepoBuilder().cloneTo(url, path)) {
}

try (Repository repo = new RepoBuilder()
        .fetchOptions(new FetchOptions().depth(1))
        .cloneTo(url, path);
     GitObject main = repo.revparseSingle("origin/main")) {
    repo.checkoutTree(main, new CheckoutBuilder());
}
```

## Remote

`fetch(String[] refspecs)` and `fetch(String[] refspecs, FetchOptions, reflogMsg)`.

```java
// planned
try (Repository repo = Repository.open(path);
     Remote origin = repo.findRemote("origin")) {
    origin.fetch(new String[] {"main"});
    origin.fetch(new String[] {commitId}, new FetchOptions().depth(1), null);
    repo.setHeadDetached(Oid.fromStr(commitId));
}
```

## FetchOptions

Optional. `depth(1)`, `downloadTags(NONE)`, `remoteCallbacks(RemoteCallbacks)`,
each only to deviate from libgit2's default.

## RemoteCallbacks

`credentials((url, username, allowed) -> Cred)`, backed by an FFM upcall stub
whose `Arena` stays alive for the whole fetch.

```java
// planned
FetchOptions options = new FetchOptions().remoteCallbacks(new RemoteCallbacks()
        .credentials((url, username, allowed) -> Cred.userpassPlaintext("x-access-token", token)));
```

## Oid

Holds its `ObjectFormat`. `fromStr` accepts 40 (SHA-1) or 64 (SHA-256) hex
characters; `toString()` and `abbrev(n)` format it.

## Config

Read and set string entries, iterate by subsection, and open a file directly
with `Config.openOndisk(path)`.

## Submodule

`name`, `path`, `url`, `headId`, `init(overwrite)`,
`update(init, SubmoduleUpdateOptions)`, and `status()` returning
`SubmoduleStatus` flags.

## Conveniences

LibGit2Sharp-inspired helpers built on the git2-rs layer, such as typed
collections `repo.branches()` and `repo.remotes()`, and
`repo.head().peelToCommit()`. Each one is added only when a real caller needs
it; none is part of v1 until then.

A chained convenience closes every intermediate handle it does not return:
`repo.head().peelToCommit()` releases the `HEAD` reference internally, so only
the returned `Commit` is the caller's to close.

```java
// planned
try (Commit head = repo.head().peelToCommit()) {
}

try (Reference ref = repo.head();
     Commit head = ref.peelToCommit()) {
}
```

## GitException

Thrown for every negative libgit2 return, built from `git_error_last()` read
immediately after the failing call (see
[Errors]({{ site.baseurl }}{% link introduction.md %}#errors)). Carries `ErrorCode` (`NOT_FOUND`, `AMBIGUOUS`, `AUTH`,
`CERTIFICATE`, `EOF`, `TIMEOUT`, ...), `ErrorClass` (`NET`, `HTTP`, `SSL`, ...)
and `isNetwork()`.

```java
// planned
try (GitObject commit = repo.revparseSingle(commitId + "^{commit}")) {
    repo.setHeadDetached(commit.id());
} catch (GitException e) {
    if (e.code() == ErrorCode.NOT_FOUND) {
        // fetch it first
    }
}
```
