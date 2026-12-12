---
title: Git LFS
nav_order: 2.7
---

# Git LFS
{: .no_toc }

1. TOC
{:toc}

---

## Add the dependency

Git LFS is the opt-in `libgit4j-lfs` module, released with `libgit4j-api` under
the same version. Add it next to the API and there is nothing to call or
configure:

```xml
<dependency>
  <groupId>com.marvinformatics.libgit4j</groupId>
  <artifactId>libgit4j-lfs</artifactId>
  <version>${libgit4j.version}</version>
</dependency>
```

libgit4j finds it with `ServiceLoader` when libgit2 starts, on the class path
or the module path (module `com.marvinformatics.libgit4j.lfs`). The lookup
uses libgit4j-api's own class loader, not the starting thread's context class
loader, so which extensions start does not depend on which thread touches
libgit2 first. When libgit4j-lfs sits in a child class loader that the api's
loader cannot see, as with some plugin class loaders, call `Lfs.register()`
once.

From then on, in every repository:

| Operation | What happens to files whose gitattributes say `filter=lfs` |
|:----------|:------------------------------------------------------------|
| `Index.addPath`, `addAll` | The content goes to `.git/lfs/objects/<oid[0:2]>/<oid[2:4]>/<oid>` and the index stages its pointer |
| Checkout, clone, pull | The pointer is replaced by the content, from `.git/lfs/objects` or downloaded |
| Status, diff | The work tree file is compared through its pointer |
| `Remote.push` | Objects the remote lacks are uploaded before any reference moves |

Mark files for LFS as with git-lfs, in `.gitattributes`:

```
*.bin filter=lfs diff=lfs merge=lfs -text
```

Objects and pointers follow the
[Git LFS specification](https://github.com/git-lfs/git-lfs/blob/main/docs/spec.md):
SHA-256 object ids in repositories of either object format, and the same
layout under `.git/lfs` as git-lfs, so git-lfs and libgit4j can work on the same
clone. Linked worktrees (`git worktree add`) share the main one's
`.git/lfs`, as with git-lfs. A file that is already a pointer is staged
unchanged, and a blob that is not a pointer is checked out unchanged.

## The server

The LFS server is found as git-lfs finds it, first match wins:

1. `lfs.url` in git config
2. `remote.<name>.lfsurl` in git config
3. the same two keys in `.lfsconfig`: the work tree's file, or, when the work
   tree has none, the one staged in the index, else the one in `HEAD`
4. derived from the remote's URL: `https://host/org/repo` gives
   `https://host/org/repo.git/info/lfs`, and an SSH or scp-style URL the
   `https://` URL of the same host and path

Checkout uses the `origin` remote; a push uses the remote it pushes to. A
remote that is a local path needs `lfs.url`.

Requests use the batch API and the `basic` transfer adapter, with each
action's `href` and headers as the server gives them. A push asks about 100
objects per batch request, git-lfs's default `lfs.transfer.batchSize`. Only
answers for the objects asked about are acted on, so a server cannot make
libgit4j read or write any other file. An `href` must be an absolute `http` or
`https` URL; any other fails naming only the object. A download stops one byte
past the object's size and fails, so a server cannot fill the disk.

A push looks for LFS objects only when `filter=lfs` appears in any of these
places; otherwise it sends no LFS request:

- a `.gitattributes` of any commit the push sends, not only the tips;
- `info/attributes`;
- the user's attributes file, found where libgit2 finds it: `core.attributesFile`,
  else `attributes` in the XDG config search path;
- `gitattributes` in the system search path.

A `core.attributesFile` starting with `~` never skips the push, as libgit2
expands it against a home directory that libgit4j does not expose.

Checkout downloads each missing object on its own, with one batch request per
file, as JGit's smudge does. libgit2 hands a filter one file at a time and never
the set a checkout will touch. git-lfs batches only through the filter-process
`delay` capability, which libgit2 lacks. Guessing the set, such as every
pointer in `HEAD`, would download files a sparse or path-limited checkout never
writes. Every request shares one HTTP client, so connections are reused across
files.

Batch requests, verifications and the response headers of downloads time out
after `lfs.activitytimeout` seconds, 60 unless set; git-lfs's own default is
30. An upload gets that much plus one second for every 64 KiB of the object,
so a large object on a slow link is not cut off.

## Credentials

An LFS request carries the operation's `FetchOptions.credentials` only when its
URL has the same origin (scheme, host and port) as the Git remote, the rule
libgit4j applies to its own requests. So a server under the remote's
`/info/lfs`, as on GitHub, GitLab and Bitbucket, gets them, and a server
elsewhere does not. A request that carries them follows no redirect.

Checkouts outside a network operation, such as `Repository.checkoutHead`, have
no operation credentials, so they download only from servers that need none.

## Differences from git-lfs and JGit

- No `git lfs install`, hooks or `filter.lfs.*` config: libgit2 runs no filter
  commands or hooks, so the module registers the `lfs` filter in Java and
  uploads from `Extension.beforePush`.
- SSH remotes get no `git-lfs-authenticate`; their derived `https://` endpoint
  is used, with the operation's credentials only if its origin matches.
- Only the `basic` transfer adapter; no locking, `fetch --all`, `prune` or
  `migrate`.
- An upload is read into memory whole, as Feign sends request bodies from a
  byte array. So a push with an object over 2,147,483,639 bytes (just under
  2 GiB) fails before any reference moves, with an error naming the object and
  its size; downloads stream. Feign tracks streaming request bodies in
  [OpenFeign/feign#2734](https://github.com/OpenFeign/feign/issues/2734).
- JGit's `BuiltinLFS.register()` plus `lfs.install` or
  `filter.lfs.useJGitBuiltin` becomes the dependency alone.

## Dependencies

`libgit4j-lfs` brings [Feign](https://github.com/OpenFeign/feign) `feign-core`,
`feign-java11` (Feign on the JDK `HttpClient`) and `feign-gson`, with
[Gson](https://github.com/google/gson) as the one JSON codec. All are JPMS
modules. `libgit4j-api` itself has none of them.
