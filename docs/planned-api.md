---
title: API (v1 draft)
nav_order: 4
---

# API (v1 draft)
{: .no_toc }

1. TOC
{:toc}

---

{: .planned }
> This is the first-pass API under review; names may still change before a
> release. Names lean to the git CLI, with git2-rs and LibGit2Sharp as the
> alternatives.

v1 covers what a clone-and-checkout consumer needs: clone and shallow fetch of
SHA-1 and SHA-256 repositories, revision parsing, checkout, config and
submodules, with retries, reporting and cancellation on thread interrupt.

The API has two layers. The core follows git2-rs, 1:1 with libgit2. A few
conveniences inspired by LibGit2Sharp sit on top, added only when a real caller
needs them; see [Conveniences](#conveniences) and the
[introduction]({{ site.baseurl }}{% link introduction.md %}#conveniences-inspired-by-libgit2sharp).

Every call works without options. See
[convention over configuration]({{ site.baseurl }}{% link introduction.md %}#convention-over-configuration).

## Libgit2

Initialises libgit2 lazily, once per JVM. Exposes `version()`, `features()`,
and the process-wide `setServerConnectTimeout(Duration)` and
`setServerTimeout(Duration)` (through `git_libgit2_opts`; there is no
per-operation timeout). libgit2 waits forever by default; libgit4j sets 30
seconds to connect and 60 seconds per read or write.

## Repository

`AutoCloseable`. One `Repository` per thread. Closing it closes every handle it
returned.

| Method | git | Purpose |
|:-------|:----|:--------|
| `init(path)`, `init(path, InitOptions)` | `git init` | `InitOptions.objectFormat(SHA256)` to deviate from SHA-1 |
| `open(path)` | | Open an existing repository; the object format is detected |
| `clone(url, path)` | `git clone` | Zero-config clone; see `CloneBuilder` |
| `addRemote(name, url)`, `findRemote(name)` | `git remote add` | Create or look up a remote |
| `revParse(spec)` | `git rev-parse` | Resolve ids, abbreviated ids, `origin/<branch>`, `<rev>^{commit}` |
| `head()` | `git symbolic-ref HEAD` | The `HEAD` reference |
| `checkoutTree(obj)`, `checkoutTree(obj, CheckoutOptions)` | `git checkout <rev> -- .` | Update the work tree without moving `HEAD` |
| `setHeadDetached(oid)` | `git checkout --detach` | Detach `HEAD` at a commit |
| `config()`, `submodules()`, `objectFormat()`, `isShallow()`, `isBare()` | | |

```java
try (Repository repo = Repository.init(path, new InitOptions().objectFormat(ObjectFormat.SHA256));
     Remote origin = repo.addRemote("origin", url)) {
    origin.fetch(List.of(commitId), new FetchOptions().depth(1));
}
```

## CloneBuilder

`bare`, `branch`, `revision`, `depth`, `fetchOptions`, then
`clone(url, path)`. SHA-1 and SHA-256 remotes need no option.

- A full commit id as the revision initialises a repository in that id's
  format, fetches only that commit, and checks it out detached, like
  `git clone --revision <id> --depth 1`.
- Any other revision does a normal clone, resolves it (also as
  `origin/<rev>`), and checks it out detached.
- Clone never recurses into submodules and never runs gc. On failure the
  repository is closed; a retry empties the target directory first.

```java
try (Repository repo = new CloneBuilder().revision(commitId).depth(1).clone(url, path)) {
}
```

## Remote

`fetch()`, `fetch(refspecs)`, `fetch(FetchOptions)`,
`fetch(refspecs, FetchOptions)`, like `git fetch <remote> [<refspec>...]`.

## FetchOptions

Applies to clone, fetch and submodule update.

| Option | Default |
|:-------|:--------|
| `depth(n)` | full history |
| `tags(Tags)` | `AUTO`, git's tag following |
| `credentials(username, password)` | none; answered once, then the operation fails with `AUTH` |
| `retryer(Retryer)` | `Retryer.NEVER`; `new Retryer.Default()` retries network failures with backoff |
| `logger(Logger)`, `logLevel(Logger.Level)` | `Logger.SystemLogger` at `FULL` |

Interrupting the calling thread cancels the transfer at the next progress
report and throws a `GitException` with `isCancelled()`.

## Logger

Modelled on Feign's `Logger`. The default text follows the git CLI: the
equivalent command with the URL redacted, `remote:` lines, throttled
"Receiving objects" and "Updating files" progress, and
`Submodule path '<name>': checked out '<id>'`. Each event is also a
structured, overridable method (`logStart`, `logEnd`, `logError`, `logRetry`,
`logCredentials`, `logRemoteMessage`, `logTransferProgress`,
`logCheckoutProgress`), so an SLF4J or metrics adapter can take more detail.
Passwords are never reported.

## Oid

Holds its `ObjectFormat`. `fromString` accepts 40 (SHA-1) or 64 (SHA-256) hex
characters and `isHex` checks a string first; `toString()` and `abbrev(n)`
format it.

## Config

`get(key)` returns an `Optional`; `set(key, value)` takes dotted keys like
`submodule.lib.url`. `Config.open(path)` reads a file directly.

## Submodule

`name`, `path`, `url` (the configured URL, else `.gitmodules`), `headId`,
`workdirId`, `init(overwrite)`, `update()` and `update(FetchOptions)`, like
`git submodule update --init`. A URL changed with `config().set` takes effect
on the next update.

## Conveniences

LibGit2Sharp-inspired helpers on the git2-rs layer. v1 has
`repo.submodules()` as a list and `reference.peelToCommit()`; more are added
only when a real caller needs them.

## GitException

Unchecked. Thrown for every negative libgit2 return, built from
`git_error_last()` read immediately after the failing call (see
[Errors]({{ site.baseurl }}{% link introduction.md %}#errors)). Carries
`ErrorCode`, `ErrorClass`, `isCancelled()` and `isNetwork()`, which is true for
`NET`, `HTTP` and `SSL` failures, timeouts, unexpected EOF and refused
connections, and false for rejected credentials, certificates and
cancellation.
