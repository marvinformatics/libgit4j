---
title: API by type
nav_order: 4
---

# API by type
{: .no_toc }

1. TOC
{:toc}

---

{: .note }
> Every type on this page is in the released 0.x API, except the items marked
> planned; names may still change before 1.0. Names lean to the git CLI, with
> git2-rs and LibGit2Sharp as the alternatives. The
> [Javadoc]({{ site.baseurl }}/api/) documents each method.

The `Git` facade runs git's commands, from `add` and `commit` to `merge`,
`rebase`, `cherry-pick`, `revert`, `stash`, `remote` and `mv`, over HTTPS and
SSH. Under it, `Repository` binds the rest of libgit2: clone and shallow fetch
of SHA-1 and SHA-256 repositories, revision parsing, checkout, config and
submodules, with retries, reporting and cancellation on thread interrupt.

The API has two layers. The core follows git2-rs, 1:1 with libgit2. A few
conveniences inspired by LibGit2Sharp sit on top, added only when a real caller
needs them; see [Conveniences](#conveniences) and the
[introduction]({{ site.baseurl }}{% link introduction.md %}#conveniences-inspired-by-libgit2sharp).

Every call works without options. See
[convention over configuration]({{ site.baseurl }}{% link introduction.md %}#convention-over-configuration).

## Libgit4j

libgit2 starts the first time the library needs it, once per JVM; there is no
init call. `Libgit4j` gives the `version()` and `features()` of the loaded
libgit2. It also has two process-wide settings, `setServerConnectTimeout(Duration)`
and `setServerTimeout(Duration)`, set through `git_libgit2_opts`; you cannot set
a timeout for a single operation. libgit2 alone waits forever; libgit4j sets 30
seconds to connect (`DEFAULT_SERVER_CONNECT_TIMEOUT`) and 60 seconds per read or
write (`DEFAULT_SERVER_TIMEOUT`). These apply to libgit2's own socket transport
on Linux and macOS; on Windows, WinHTTP uses the system's timeouts.

The directories where libgit2 looks for each `ConfigLevel`'s config file are
process-wide too, like git2-rs `opts::set_search_path`:

- `setConfigSearchPath(ConfigLevel, List<Path>)` searches the listed
  directories; an empty list searches none. It throws
  `IllegalArgumentException` for a directory containing the path separator or
  `$PATH`, which libgit2 would split or expand.
- `resetConfigSearchPath(ConfigLevel)` goes back to libgit2's default.
- `configSearchPath(ConfigLevel)` reads the current directories.
- `ignoreSystemConfig()` is git's `GIT_CONFIG_NOSYSTEM`. Use it when the system
  config should not apply, such as the `core.autocrlf=true` that Git for
  Windows installs.

The levels are git's: `SYSTEM`, `XDG` and `GLOBAL`. libgit2 2.0 no longer reads
Windows' ProgramData config, so it has no level here.

The home directory is process-wide too, like pygit2's `settings.homedir`:

- `setHomeDirectory(Path)` sets it (`GIT_OPT_SET_HOMEDIR`), with the same
  `IllegalArgumentException` as `setConfigSearchPath`.
- `resetHomeDirectory()` goes back to libgit2's default.
- `homeSearchPath()` reads the directories in use.

It is where `~/.ssh/known_hosts` and the default SSH keys are read, and what a
leading `~/` in config expands to.

`registerFilter(String name, Filter filter)` registers a [filter](#filter) for
the whole process and returns its `FilterRegistration`.

`registerExtension(Extension extension)` starts an [extension](#extension)
that `ServiceLoader` cannot find, such as one from another class loader.

## Extension

What an opt-in module such as `libgit4j-lfs` plugs in, for every repository of
the process. libgit4j loads the implementations `ServiceLoader` finds when
libgit2 starts: the api's module-info `uses` the interface and a module
`provides` it, or a jar lists it in `META-INF/services`. Adding the jar is the
whole setup. `Libgit4j.registerExtension` is the deviation, and starts an
extension of a class only once.

- `start()` runs once, for example to register filters. Discovery is
  fail-closed: if a discovered extension's `start()` throws, that libgit4j call
  and every later one throw an `IllegalStateException` naming the extension,
  with its exception as the cause, rather than run without it, which would
  commit LFS files raw. `registerExtension` throws the same exception and
  leaves libgit4j working.
- `beforePush(PushContext)` runs on every `Remote.push`, on the pushing thread,
  after `FetchOptions.pushNegotiation` and before any reference moves. Throwing
  aborts the push, as `pushNegotiation` does.
- `PushContext(repository, remoteName, url, updates)` is the push:
  `remoteName` is empty for `remoteAnonymous`, `url` is where it goes, and
  `credentialsFor(url)` gives the push's `FetchOptions.credentials` only for a
  URL of the same origin (scheme, host and port), the rule libgit4j's own
  requests follow.

## Filter

git's `filter.<name>.clean` and `smudge`, written in Java: pygit2 `Filter` and
`filter_register`, LibGit2Sharp `Filter` and `GlobalSettings.RegisterFilter`;
git2-rs has none. libgit2 runs no external filter commands, so this is how
filters such as LFS run.

- `Libgit4j.registerFilter(name, filter)` runs the filter on the files whose
  gitattributes say `filter=<name>`, in every repository, at libgit2's
  `GIT_FILTER_DRIVER_PRIORITY`. A second filter of the same name fails with
  `EXISTS`; a name that is empty or holds whitespace or `=` throws
  `IllegalArgumentException`.
- `Filter.clean(FilterSource, InputStream, OutputStream)` and `smudge(...)`
  run on every operation that converts between the work tree and the
  repository: add, checkout, clone, status and diff against the work tree.
  Both may run on any thread. The streams work only on the thread that called
  the filter, and throw `IOException` once the call returns.
- `FilterSource` gives the `path` in the repository, the blob `id` being
  checked out (empty when cleaning), the `gitDir`, the `commonDir` linked
  worktrees share, and the `workTree`.
  `credentialsFor(url)` gives the `FetchOptions.credentials` of the clone,
  fetch, push or submodule update the filter runs in, for a URL of the same
  origin only; it is empty outside one, such as in `checkoutHead`.
- A filter that throws fails the operation, as git's `filter.<name>.required`
  does: a `GitException` of class `FILTER`, with the filter's exception as its
  cause.
- `FilterRegistration.close()` unregisters the filter and frees its upcalls.
  Until then they stay alive, even if the registration is no longer
  referenced. As in libgit2, close it only when no operation that may run the
  filter is running.

Filters use libgit2's `stream` callback, as LibGit2Sharp does. libgit2 writes a
file's input in chunks; libgit4j keeps the first MiB in memory and the rest in
a temporary file, deleted once the file is filtered. The filter then runs, and
its output goes on to libgit2 in 64 KiB chunks, so no file is held in memory
whole.

## Git

The documented front door: git's everyday commands on one repository, built on
the git2-rs-shaped `Repository`, which `git.repo()` returns for everything else.

`Git.local()` and `Git.builder()` return a `GitBuilder`: what `git -c` and the
environment would give a git command. `Git.local()` starts from git as this
machine runs it, `GIT_AUTHOR_*` and `GIT_COMMITTER_*` included;
`Git.builder()` starts from nothing but the repository's config. Both can be
overridden; its `open`, `init` and `clone` are the build methods.

| `GitBuilder` method | git | Purpose |
|---------------------|-----|---------|
| `withIdentity(signature)` | `-c user.name=... -c user.email=...` | Author and committer, at the time of each commit |
| `withSigner(signer)` | `-c user.signingKey=...` | Signs the commits that ask with `signed()` |
| `withConfigs(map)` | `-c key=value` | In memory at the highest config level, never written to `.git/config` |
| `withCredentials(username, password)`, `withFetchOptions(options)` | | Credentials, origin-bound, retries, logging and `allowFileProtocol` for every network command; options without credentials keep those `withCredentials` gave, in either order |
| `withCredentialHelper()` | `git credential fill`, `approve`, `reject` | HTTPS credentials from git's helpers when none are set, stored or erased by them as the server accepts or refuses them; the default for `Git.local()` |
| `open(path)`, `init(path[, InitOptions])` | `git init` | A `Git` that owns the repository and closes it |
| `clone(url, dir[, CloneOptions])` | `git clone` | `CloneOptions`: `revision(rev)`, `branch(name)`, `bare()`, `depth(n)`, `fetchOptions(options)`, which the `Git` keeps |

A `GitBuilder` is reusable: each build takes what is set at that moment. A
`Git` keeps its credentials only in memory, never in a config file, and drops
them on `close()`. One built without `withCredentials` uses SSH defaults, and
for HTTPS asks git's credential helpers if it comes from `Git.local()` or
`withCredentialHelper()`, otherwise has no HTTPS credentials.

The helpers are asked through `git credential fill`, run in an empty
directory outside any repository with `GIT_CEILING_DIRECTORIES` set, so only
the global (`~/.gitconfig` or `GIT_CONFIG_GLOBAL`), XDG, system and
ProgramData config and the `withConfigs` settings choose them, never a
repository's `.git/config`. `withConfigs` reaches git as `GIT_CONFIG_COUNT`
entries after any the process inherited, so a value never shows on a command
line. git's own prompts are off (`GIT_TERMINAL_PROMPT=0`, `GIT_ASKPASS` and
`SSH_ASKPASS` unset, `core.askPass` empty), and Git Credential Manager is told
never to interact (`GCM_INTERACTIVE=never`, `GCM_GUI_PROMPT=false`). Other
helpers have no such switch: `osxkeychain` may show the macOS keychain's
access dialog, and `libsecret` may ask to unlock the desktop keyring.
Interrupting the thread kills `git credential fill` and the processes under
it, and cancels the command. On Windows, a process that Git for Windows' shell
starts in the background is no longer under it, so it keeps running. A call
that completes leaves what a helper started in the background, such as
`credential-cache`'s daemon, running, as the git CLI does. Without a helper
that answers, or without `git` on the `PATH`, there are no credentials. Each
helper answers for the host that asks, so its credentials go only there.
As the git CLI does, credentials a helper gave are passed to
`git credential approve` once the operation succeeds, so helpers such as
`store` and `cache` keep them, and to `git credential reject` once the server
refuses them, which fails with `AUTH`; credentials from `withCredentials`
never reach a helper. Both are best effort: a failure there is logged and
never replaces the command's own result. Asking the helpers by default is a
deliberate deviation from git2-rs, LibGit2Sharp, pygit2 and Rugged, which
offer a helper only as an opt-in: `Git.local()` behaves like the git CLI, and
`Git.builder()` opts in with `withCredentialHelper()`.

`Git`'s commands return records implementing `GitResult`: `command()`, the
equivalent git command line, quoted for a POSIX shell, and `output()`, broadly
what git prints; `toString()` is `$ <command>` and the output. Neither ever
holds a password, a token in a URL, key material or a signature. A local
command without arguments returns a builder run by `call()`; `addAll()` and
the network commands run at once. A builder's modes, such as `delete()` or
`list()`, are flags like git's options; settings that contradict each other,
or a missing name, fail at `call()` with `INVALID`.

| `Git` method | git | Result |
|--------------|-----|--------|
| `add()`, `add(pathspecs...)`, `addAll()` | `git add`, `git add -A` | `AddResult` |
| `rm()`, `rm(paths...)` | `git rm`; `rm().recursive()` is `-r`, needed for a directory | `RmResult`: `removed()` |
| `commit()`, `commit(message[, CommitOptions])` | `git commit` | `CommitResult`: `id()`, `branch()`, `summary()`, `filesChanged()`; `all()`, `signed()`, `signOff()`, `amend()`, `allowEmpty()`, `author(signature)` |
| `push()`, `push(PushOptions)` | `git push` | `PushResult`: `url()`, `updates()`; `PushOptions`: `remote(name)`, `refspecs(...)`, `force()`, `fetchOptions(options)`; short names resolve as git resolves them (tags, then branches); a commit id or revision expression as the source fails with `INVALID` |
| `fetch()` | `git fetch` | `FetchResult`: `url()`, `updates()` |
| `pull()` | `git pull` | `PullResult`: `outcome()`, `fetch()`, `head()` |
| `status()` | `git status` | `StatusResult`: `staged()`, `unstaged()`, `untracked()`, `conflicted()` |
| `submoduleUpdate()` | `git submodule update --init` | `SubmoduleUpdateResult`: `updates()` |
| `log()` | `git log --oneline` | `LogResult`: `entries()`, each a `LogEntry` with `id()`, `author()`, `committer()`, `message()`, `summary()`; `from(rev)`, `maxCount(n)`, `firstParent()`, `paths(...)` |
| `show(rev)` | `git show` | `ShowResult`: `id()`, `author()`, `message()`, `stats()`, `patch()`; the commit header and first-parent patch only, renames detected as `diff.renames` says, as git does, with no tag header and no combined diff for a merge; a tag shows the commit it names, a tree or blob fails with `INVALID` |
| `diff()` | `git diff` | `DiffResult`: `deltas()`, `stats()`, `patch()`; `cached()`, `against(rev)`, `paths(...)`; renames detected as `diff.renames` says, as git does |
| `branch()`, `branch(name)` | `git branch` | `BranchResult`: `branches()`, `current()`, `id()`; `name(n)`, `startPoint(rev)`, `track()`, `force()`, `delete()` (`-d`, `-D` with `force()`), `list()` |
| `tag()`, `tag(name)` | `git tag` | `TagResult`: `tags()`, `id()`; `name(n)`, `message(m)` (annotated), `target(rev)`, `force()`, `delete()`, `list()`, `pattern(p)` |
| `checkout()`, `checkout(name)` | `git switch`, `git checkout <commit>` | `CheckoutResult`: `branch()`, `head()`, `created()`; `name(n)`, `create()` (`-c`), `startPoint(rev)`, `detach()`, `force()` (`--discard-changes`); a name only one remote has creates a tracking branch; local changes in the way fail with `CONFLICT` and change nothing |
| `restore()`, `restore(paths...)` | `git restore` | `RestoreResult`: `paths()`; `staged()`, `worktree()`, `source(rev)`, `paths(...)`; a pathspec that matches nothing in the index or the source fails with `NOT_FOUND` and nothing is restored |
| `reset()` | `git reset` | `ResetResult`: `head()`, `paths()`; `soft()`, `hard()`, `target(rev)`, `paths(...)`; `--mixed HEAD` by default; with `paths(...)` the target may be any tree-ish; on a branch with no commit yet it resets to nothing, as git does |
| `merge()`, `merge(rev)` | `git merge` | `MergeResult`: `outcome()` (`UP_TO_DATE`, `FAST_FORWARD`, `MERGED`, `SQUASHED`, `STOPPED_BEFORE_COMMIT`, `CONFLICTS`, `ABORTED`), `before()`, `head()`, `conflicts()`; `revision(rev)`, `noFastForward()`, `fastForwardOnly()`, `squash()`, `noCommit()`, `message(m)`, `abort()`; one revision, as libgit2 has no octopus merge |
| `rebase()`, `rebase(upstream)` | `git rebase` | `RebaseResult`: `outcome()` (`UP_TO_DATE`, `FAST_FORWARD`, `REBASED`, `CONFLICTS`, `ABORTED`), `branch()`, `head()`, `rewrites()`, `conflicts()`; `upstream(rev)`, `onto(rev)`, `resume()` (`--continue`), `skip()`, `abort()` |
| `cherryPick()`, `cherryPick(rev)` | `git cherry-pick` | `CherryPickResult`: `outcome()` (`PICKED`, `CONFLICTS`, `EMPTY`, `ABORTED`, `ABORTED_WITHOUT_REWINDING`), `commits()`, `conflicts()`; `commits(revs...)`, `noCommit()`, `mainline(n)`, `resume()` (`--continue`), `skip()`, `abort()` |
| `revert()`, `revert(rev)` | `git revert --no-edit` | `RevertResult`: `outcome()` (`REVERTED`, `CONFLICTS`, `EMPTY`, `ABORTED`, `ABORTED_WITHOUT_REWINDING`), `commits()`, `conflicts()`; the same settings as `cherryPick()` |
| `stash()` | `git stash` | `StashResult`: `outcome()` (`SAVED`, `NOTHING_TO_SAVE`, `APPLIED`, `DROPPED`, `LISTED`, `CONFLICTS`), `id()`, `entries()`, `conflicts()`; `push` by default with `message(m)`, `includeUntracked()`, `keepIndex()`, `paths(...)`; `pop()`, `apply()`, `drop()` with `index(n)` and `restoreIndex()` (`--index`); `list()` |
| `remote()`, `remote(name, url)` | `git remote`, `git remote add` | `RemoteResult`: `remotes()`, each a name, URL and push URL with credentials redacted, `keptRefspecs()`; `-v` listing by default; `add()`, `remove()`, `rename()` with `newName(n)`, `setUrl()` with `push()`; `name(n)`, `url(u)` |
| `mv()`, `mv(source, destination)` | `git mv` | `MvResult`: `moves()`; `paths(...)`, `to(destination)`, `force()`; moves the files and renames their index entries, as libgit2 has no move |
| `submodules()`, `head()`, `currentBranch()`, `isShallow()`, `objectFormat()` | `git submodule status`, `git rev-parse`, `git branch --show-current` | The submodules to `init`, the HEAD commit and branch, whether shallow, SHA-1 or SHA-256 |
| `repo()` | | The `Repository`, owned by the `Git` |

A content conflict in `merge`, `rebase`, `cherryPick`, `revert`, or a stash
`pop` or `apply`, is not an exception: the result's outcome is `CONFLICTS`,
with the paths in `conflicts()`, and the operation stays in progress, as git
leaves it. Local changes the operation would overwrite fail with `CONFLICT`
and change nothing. Like `git rebase`, `rebase()` fails with `CONFLICT` and
changes nothing when the index or any tracked file has a change, even one the
rebase would not touch. Like git, it drops a commit whose patch id the
upstream already has, even if a later upstream commit edited the same lines,
which libgit2's rebase alone would replay. `resume()` is `--continue`, a name
Java leaves free.

`cherryPick()` and `revert()` keep a stopped sequence of several commits in
`.git/sequencer` (`todo`, `head`, `abort-safety`, `opts`) as git does, so `git
cherry-pick --continue` finishes a sequence libgit4j stopped and `resume()` one
git stopped; `todo` names commits by their full id. A revert's message is
git's, `Reapply "<subject>"` for a revert of a revert included. A commit whose
changes HEAD already has stops the sequence with `EMPTY`, keeping its state as
git does; `resume()` stops there again, and `skip()` (`--skip`) or `abort()`
go on. As in git, `revert().resume()` refuses a cherry-pick in progress
("cannot revert during a cherry-pick.") and the reverse, `skip()` finds no
operation of its own kind, and `abort()` aborts either; `resume()` with
nothing pending refuses staged changes ("your local changes would be
overwritten"), and a missing `MERGE_MSG` or `sequencer/head` fails with
`GitException`, as does a damaged `opts` or a `mainline(n)` the commit has no
parent for ("commit X does not have parent N"). A deviation from git: a
negative `mainline` in `opts` is refused, where git 2.43 accepts it and goes
on. `rebase()` keeps its upstream in
`rebase-merge/libgit4j-upstream`, so `resume()` and `skip()` drop the same
commits as the first run, `--onto` included, and it refuses to resume, skip
or abort a rebase the git CLI started. `rebase()`
keeps its state in libgit2's `.git/rebase-merge`, which only libgit4j resumes:
it has no `git-rebase-todo`, so `git rebase --continue` refuses it.
`merge().abort()` and the sequences' `abort()` are `git reset --merge`: they
reset only the paths the operation touched, conflicted or staged, and keep a
local change to any other file; like git, they fail with `CONFLICT` and change
nothing when one of the touched paths has an unstaged change. If HEAD moved
since a sequence stopped, the sequence's `abort()` only drops it and logs a
warning, as git does, and the outcome is `ABORTED_WITHOUT_REWINDING`.
`noCommit()` merges each commit into the index in memory and never moves HEAD,
so several commits add up there and no reflog entry is written; it leaves the
state files git leaves: `MERGE_MSG`, and `REVERT_HEAD` for a revert, never
`CHERRY_PICK_HEAD`. As in git, a leftover `REVERT_HEAD` does not block the next
`noCommit()` call, so they chain; only a sequence, a merge or a rebase does. A
merge that stops keeps `message(m)` in `MERGE_MSG`. `mv()` refuses a path
outside the work tree, under `.git` or beyond a symbolic link, a source
missing from disk, a directory moved into itself, sources that overlap (the
same path, or one under another, where `git mv` fails part way), and two
sources for one target; a symbolic link counts as a file, never as the
directory it points to, so nothing moves out of the work tree where `git mv`
2.43 would; it renames the case of a file on a case-insensitive file system,
and a move that fails part way puts back the files already moved and the
destinations `force()` replaced, each on its own, and names any it cannot put
back. A read-only destination is replaced too. A hard link of the source is an
existing destination, and `force()` replaces it and removes the source. This is a
deviation from git: `git mv -f` 2.43 leaves the source on disk as an
untracked file.
`squash()` writes git's `SQUASH_MSG`, so `git commit --no-edit` takes it. In a
conflicted file, the marker after a remote-tracking branch is its short name,
`topic` where git writes `origin/topic`: libgit2 labels the merge that way
whether the commit comes from the reference, a revision or `FETCH_HEAD`.
git 2.43 cannot reliably `git stash push` in a SHA-256 repository ("Cannot
save the current status"); `stash()` can, and the tests compare it with
`git stash` on SHA-1 only.

{: .planned }
> `rebase -i` in `Git`: a typed todo list (`pick`, `reword`, `squash`,
> `fixup`) on top of `RebaseSquash`; `Rebase` already does each step by hand.

`push()` is git's `push.default=simple`: the current branch to the branch of
the same name it tracks, else to `origin` under its own name; a detached HEAD
fails with `INVALID`.

`Signer` signs a commit object and returns the armored signature.
`Signer.ssh(key)` runs `ssh-keygen -Y sign -n git`, which is what git runs for
`gpg.format=ssh`; use an ed25519 key. `signed()` without a signer fails with
`IllegalStateException`; `commit.gpgSign` is not read yet.

## Repository

`AutoCloseable`. One `Repository` per thread. Closing it closes every handle it
returned. A closed handle's methods throw `IllegalStateException`, except
`toString()`, which returns `<Type> (closed)`, such as `Commit (closed)`.

| Method | git | Purpose |
|:-------|:----|:--------|
| `init(path)`, `init(path, InitOptions)` | `git init` | `InitOptions.objectFormat(SHA256)` to deviate from SHA-1 |
| `open(path)` | | Open an existing repository; the object format is detected |
| `clone(url, path)` | `git clone` | Zero-config clone; see `CloneBuilder` |
| `addRemote(name, url)`, `findRemote(name)` | `git remote add` | Create or look up a remote |
| `remotes()`, `remoteDelete(name)`, `remoteRename(name, newName)` | `git remote`, `git remote remove`, `git remote rename` | List, remove or rename remotes with their remote-tracking branches; rename returns the non-default fetch refspecs it left alone, and refuses with `NOT_SUPPORTED` a remote that has its default fetch refspec and others, which libgit2 would rename only halfway, or a config value with a backslash (such as a Windows path), a double quote or a control character, which libgit2 would write unescaped |
| `remoteSetUrl(name, url)`, `remoteSetPushUrl(name, url)` | `git remote set-url [--push]` | Change the URLs in the config; a `null` push URL removes it |
| `remoteAddFetch(name, refspec)`, `remoteAddPush(name, refspec)`, `remoteSetAutotag(name, Tags)` | `git remote set-branches --add`, `git config remote.<name>.tagOpt` | Add refspecs; set the tags fetches follow, `AUTO` removing the setting. Like git, these and `remoteSetUrl` fail with `NOT_FOUND` for a missing remote |
| `revParse(spec)` | `git rev-parse` | Resolve ids, abbreviated ids, `origin/<branch>`, `<rev>^{commit}` |
| `head()` | `git symbolic-ref HEAD` | The `HEAD` reference |
| `checkoutTree(obj)`, `checkoutTree(obj, CheckoutOptions)` | `git checkout <rev> -- .` | Update the work tree without moving `HEAD` |
| `checkoutHead()`, `checkoutHead(CheckoutOptions)`, `checkoutIndex(index, CheckoutOptions)` | `git checkout -- <path>`, `git checkout-index`, `git clean` | Discard local changes, restore from an index (`null` for the repository's), clean untracked files |
| `reset(obj, ResetType)`, `reset(obj, ResetType, CheckoutOptions)` | `git reset --soft/--mixed/--hard` | Move HEAD's branch, and reset the index and work tree as the type says |
| `resetDefault(obj, pathspecs)` | `git reset <obj> -- <path>` | Unstage paths; a `null` object removes them from the index |
| `mergeBase(a, b)`, `mergeBases(a, b)`, `mergeBaseMany(ids)`, `mergeBasesMany(ids)`, `mergeBaseOctopus(ids)` | `git merge-base [--all] [--octopus]` | Common ancestors; empty when the histories share none |
| `findAnnotatedCommit(oid)`, `annotatedCommitFromRef(ref)`, `annotatedCommitFromRevspec(spec)`, `annotatedCommitFromFetchHead(branch, url, oid)` | | An `AnnotatedCommit`: a commit plus how it was named, for merges |
| `mergeAnalysis(theirs)`, `mergeAnalysisForRef(ref, theirs)` | | A `MergeAnalysisResult`: `UP_TO_DATE`, `FASTFORWARD`, `NORMAL` or `UNBORN`, and the `merge.ff` `MergePreference` |
| `merge(theirs, MergeOptions, CheckoutOptions)` | `git merge --no-commit --no-ff` | Merge into the index and work tree, writing `MERGE_HEAD` and `MERGE_MSG`; conflicts stay in the index |
| `mergeCommits(ours, theirs, MergeOptions)`, `mergeTrees(base, ours, theirs, MergeOptions)` | `git merge-tree --write-tree` | Merge in memory into a new `Index`; `index.writeTreeTo(repository)` writes the result. A `null` base merges unrelated trees |
| `diffFromBuffer(bytes)` | | Read a patch, as `git diff` or `git format-patch` writes it, into a `Diff`; ids are read in the repository's object format |
| `apply(diff, ApplyLocation)`, `apply(diff, ApplyLocation, ApplyOptions)` | `git apply`, `--cached`, `--index` | Apply a patch to the work tree, the index or both; nothing changes unless every hunk applies, else `APPLY_FAIL` |
| `applyToTree(tree, diff[, ApplyOptions])` | | Apply a patch to a tree in memory into a new `Index`; `index.writeTreeTo(repository)` writes it as a tree |
| `cherrypick(commit, CherrypickOptions)`, `revert(commit, RevertOptions)` | `git cherry-pick --no-commit`, `git revert --no-commit` | Apply a commit, or its reverse, to the index and work tree, writing `CHERRY_PICK_HEAD` or `REVERT_HEAD` and `MERGE_MSG`; conflicts stay in the index |
| `cherrypickCommit(commit, ours, mainline, MergeOptions)`, `revertCommit(commit, ours, mainline, MergeOptions)` | | The same in memory, onto the commit `ours`, into a new `Index` |
| `rebase(branch, upstream, onto[, RebaseOptions])`, `openRebase([RebaseOptions])` | `git rebase --merge --onto <onto> <upstream> <branch>` | Start a `Rebase`, or resume the one in progress; `null` branch is HEAD, `null` onto is upstream |
| `stashSave(stasher[, StashSaveOptions])`, `stashes()` | `git stash push`, `git stash list` | Save local changes as `stash@{0}`, empty when nothing changed; list `StashEntry(index, message, id)`, newest first |
| `stashApply(index[, StashApplyOptions])`, `stashPop(index[, StashApplyOptions])`, `stashDrop(index)` | `git stash apply`, `pop`, `drop` | Bring a stash back, keeping or dropping it, or delete it |
| `reflog(name)`, `reflogRename(old, new)`, `reflogDelete(name)` | `git reflog show <ref>`, `git reflog delete` | Read a reference's `Reflog`, move it or delete it |
| `state()`, `stateCleanup()`, `message()`, `messageRemove()` | `git status`, `git merge --abort` minus the reset | The `RepositoryState`; remove `MERGE_HEAD` and friends; read or remove `MERGE_MSG` |
| `setHeadDetached(oid)` | `git update-ref --no-deref HEAD <oid>` | Detach `HEAD` at a commit without touching the work tree |
| `gitDir()` | `git rev-parse --git-dir` | The `.git` directory, or the repository itself when bare |
| `commonDir()` | `git rev-parse --git-common-dir` | The directory every worktree shares; `gitDir()` outside a linked worktree |
| `workTree()` | `git rev-parse --show-toplevel` | The work tree; empty when bare |
| `index()` | | The staging area; see `Index` |
| `commit(updateRef, author, committer, message, tree, parents)` | `git commit-tree`, `git update-ref` | Write a commit, returning its `Oid`; no hooks, signing or `user.*` config |
| `commitCreateBuffer(author, committer, message, tree, parents)` | `git commit-tree`, unwritten | The commit object `commit` would write, to sign |
| `commitSigned(content, signature)`, `commitSigned(content, signature, field)` | `git commit -S` | Write a commit with a caller-made signature in `gpgsig`, or `gpgsig-sha256` in a SHA-256 repository, as git does; moves no reference |
| `extractSignature(commit)`, `extractSignature(commit, field)` | `git verify-commit`, without the check | A `CommitSignature`: the signature and the bytes it signs, for the caller's tool to verify; empty if unsigned |
| `branch(name, commit, force)` | `git branch [--force]` | Create a branch at a commit |
| `tag(name, target, tagger, message, force)`, `tagLightweight(name, target, force)` | `git tag -a`, `git tag` | Create an annotated or a lightweight tag |
| `tagAnnotationCreate(name, target, tagger, message)` | `git mktag` | Write a tag object without a `refs/tags/` reference |
| `findTag(oid)`, `tagNames(pattern)`, `tagDelete(name)` | `git cat-file tag`, `git tag -l`, `git tag -d` | Read an annotated tag; list tag names, `null` for all; delete a tag |
| `reference(name, target, force, logMessage)` | `git update-ref` | Create or move a direct reference |
| `referenceSymbolic(name, target, force, logMessage)`, `setHead(name)` | `git symbolic-ref` | Create a symbolic reference; point `HEAD` at a reference |
| `findReference(name)`, `resolveReferenceFromShortName(name)`, `referenceNameToId(name)` | `git show-ref`, `git rev-parse --verify` | Look up a reference by full or short name, or just its id |
| `referenceNames(glob)` | `git for-each-ref` | Every reference name, or those matching a glob; `null` for all |
| `branches(BranchType)`, `findBranch(name, BranchType)` | `git branch --list`, `-r`, `-a` | `Branch` handles; a `null` type lists both |
| `branchUpstreamName(ref)`, `branchUpstreamRemote(ref)`, `branchUpstreamMerge(ref)`, `branchRemoteName(ref)` | `git rev-parse <b>@{upstream}`, `git config branch.<b>.remote`, `.merge` | A branch's upstream, from full reference names |
| `graphAheadBehind(local, upstream)`, `graphDescendantOf(commit, ancestor)`, `graphReachableFromAny(commit, tips)` | `git rev-list --left-right --count`, `git merge-base --is-ancestor` | An `AheadBehind`; whether one commit is in another's history |
| `blob(bytes)`, `treeBuilder()` | `git hash-object -w`, `git mktree` | Write blobs and trees without an index; see `TreeBuilder` |
| `remoteAnonymous(url)` | `git push <url>` | A remote that is not saved in the config |
| `addSubmodule(url, path)`, `addSubmodule(url, path, FetchOptions)` | `git submodule add` | Clone a submodule and stage it with `.gitmodules` |
| `statuses()`, `statuses(StatusOptions)` | `git status --porcelain` | One `StatusEntry` per changed path; see `StatusOptions`. Like git, it refreshes the index's file stats when it can lock the index |
| `statusFile(path)`, `statusShouldIgnore(path)` | `git status -- <path>`, `git check-ignore --no-index` | One file's `Set<Status>`; whether ignore rules match a path |
| `findCommit(oid)`, `revwalk()` | `git show -s`, `git rev-list` | Read a commit; walk history, see `Revwalk` |
| `commitGraphWriter()` | `git commit-graph write` | A `CommitGraphWriter`, in the repository's object format |
| `packBuilder()`, `packRefs()` | `git pack-objects`, `git pack-refs --all` | Write packs, see `PackBuilder`; move every loose reference into `packed-refs` |
| `findTree(oid)`, `findBlob(oid)` | `git ls-tree`, `git cat-file blob` | Read a tree or a file's contents; see `Tree` and `Blob` |
| `odb()` | `git cat-file -s`, `-t` | The object database: `readHeader(oid)` gives an object's `ObjectHeader(size, type)` without loading its content |
| `diffTreeToTree(old, new, DiffOptions)`, `diffTreeToIndex(tree, DiffOptions)`, `diffIndexToWorkTree(DiffOptions)`, `diffTreeToWorkTreeWithIndex(tree, DiffOptions)`, `diffTreeToWorkTree(tree, DiffOptions)` | `git diff <old> <new>`, `git diff --cached <tree>`, `git diff`, `git diff <tree>` | A `Diff`; a `null` tree is the empty tree. `diffTreeToWorkTree` ignores the index. Like git, `diffIndexToWorkTree` and `diffTreeToWorkTreeWithIndex` refresh the index's file stats when they can lock the index |
| `blameFile(path)`, `blameFile(path, BlameOptions)` | `git blame -- <path>` | A `Blame` of the committed file |
| `describe(oid, DescribeOptions)`, `describeWorkTree(DescribeOptions)` | `git describe [--dirty]` | The nearest tag; see `DescribeOptions` |
| `nameRev(oid)`, `nameRev(oid, NameRevOptions)` | `git name-rev --name-only` | A name such as `main~2` or `tags/v1.0^0`, empty for `undefined`; see `NameRevOptions` |
| `archive(treeish, out)`, `archive(treeish, out, ArchiveOptions)` | `git archive` | A tar, tar.gz or zip of a commit or tree; see `ArchiveOptions` |
| `note(ref, author, committer, target, message, force)`, `findNote(ref, target)`, `notes(ref)`, `noteDelete(ref, author, committer, target)`, `noteDefaultRef()` | `git notes add/show/list/remove/get-ref` | A `null` ref is `core.notesRef`, else `refs/notes/commits`; a missing note or notes ref reads as empty |
| `config()`, `submodules()`, `objectFormat()`, `isShallow()`, `isBare()` | | |

```java
try (Repository repo = Repository.init(path, new InitOptions().objectFormat(ObjectFormat.SHA256));
     Remote origin = repo.addRemote("origin", url)) {
    origin.fetch(List.of(commitId), new FetchOptions().depth(1));
}
```

## CloneBuilder

`bare`, `branch`, `revision`, `fetchOptions`, then `clone(url, path)`. SHA-1
and SHA-256 remotes need no option. Depth, credentials, tags, retries and
logging go through [`FetchOptions`](#fetchoptions).

- A full commit id as the revision initialises a repository in that id's
  format, fetches only that commit, and checks it out detached, like
  `git clone --revision <id> --depth 1`. 40 hex characters are a full id only
  when the remote advertises SHA-1; on a SHA-256 remote they are an
  abbreviation.
- Any other revision does a normal clone, resolves it (also as
  `origin/<rev>`), and checks it out detached.
- Setting both `branch` and `revision` throws `IllegalStateException`, as
  `git clone` rejects `--branch` with `--revision`.
- The target path must not exist or must be an empty directory. Otherwise the
  clone fails with `ErrorCode.EXISTS` before anything is written.
- On success the clone logs `HEAD is now at <abbreviated id> <subject>`, as
  git does; `objectFormat()` and `isShallow()` on the result tell what was
  cloned.
- Clone never recurses into submodules and never runs gc. Before a retry, and
  when the clone fails for good, like `git clone`, the repository is closed and
  the target is emptied, or removed if the clone created it. That happens
  before `logFatalError`, which also logs a failure to remove it.

```java
try (Repository repo = new CloneBuilder()
        .revision(commitId)
        .fetchOptions(new FetchOptions().depth(1))
        .clone(url, path)) {
}
```

## Remote

`fetch()`, `fetch(refspecs)`, `fetch(FetchOptions)`,
`fetch(refspecs, FetchOptions)`, like `git fetch <remote> [<refspec>...]`.
`fetchRefspecs()` and `autotag()` read `remote.<name>.fetch` and
`remote.<name>.tagOpt`; `Remote.nameIsValid(name)` checks a name as
`git remote add` does. The Repository layer has no pull, as git2-rs has none;
`git.pull()` on the `Git` facade fetches and fast-forwards or merges like
`git pull`; see
[Fetch and pull]({{ site.baseurl }}{% link examples.md %}#fetch-and-pull). To
pull with the Repository layer, fetch, then fast-forward or merge as
`mergeAnalysis` says, as in the
[Pull]({{ site.baseurl }}{% link advanced.md %}#pull) recipe.

`list()`, `list(FetchOptions)`, like `git ls-remote --symref <remote>`: the
advertised references as `RemoteHead(name, id, symrefTarget)`, `HEAD` first,
without fetching. Of the options, the credentials, retryer and logger apply.

`push(refspecs)`, `push(refspecs, FetchOptions)`, like
`git push <remote> <refspec>...`, with full reference names as destinations.
It pushes to `pushUrl()` (`remote.<name>.pushurl`) when set, else to `url()`,
with `pushRefspecs()` (`remote.<name>.push`) when no refspec is given.
Of the options, the credentials, retryer and logger apply. A reference the
remote rejects fails the push with `GENERIC`, naming the reference and the
remote's reason; one that is not a fast-forward fails with `NOT_FAST_FORWARD`
unless its refspec starts with `+`. SHA-1 and SHA-256 repositories push over
HTTP, SSH, a local path or a `file://` URL alike.

## Index

`addPath(path)` (`git add <path>`), `addAll()` (`git add -A`),
`addAll(pathspecs)` (`git add -A <pathspec>...`, the whole work tree for an
empty list), `removePath(path)` (`git rm --cached`),
`write()`, which saves `.git/index`, and `writeTree()` (`git write-tree`),
which returns the root tree's `Oid` for `Repository.commit`. Symlinks are
staged as links, mode `120000`, where `core.symlinks` is true. Like git, it
refuses paths a checkout would refuse, such as a symlink named `.gitmodules`.
After a merge, `hasConflicts()`, `conflicts()` and `conflict(path)` read the
three stages of each conflicted file as an `IndexConflict` of optional
`IndexEntry` values; `conflictRemove(path)` and `conflictCleanup()` drop them.
`writeTreeTo(repository)` writes an in-memory index such as `mergeCommits`
returns, and `read(force)` reloads `.git/index` after another process wrote
it.

`entries()` (`git ls-files --stage`), `entryCount()`, `entry(path)` and
`entry(path, stage)` read entries as `IndexEntry` records of path, id, mode,
stage, size and modification time. `add(IndexEntry)` is `git update-index
--add --cacheinfo`, at any stage, without touching the work tree; `remove(path,
stage)` drops one stage, `removeAll(pathspecs)` is `git rm --cached -r`,
`updateAll(pathspecs)` is `git add -u`, and `clear()` empties the index. A
stage outside 0 to 3 fails with `IllegalArgumentException`.

## MergeOptions

Like `git merge` by default: renames are detected and conflicts recorded.
`findRenames(false)` is `-X no-renames`; `failOnConflict(true)` stops at the
first conflict with `MERGE_CONFLICT`; `fileFavor(FileFavor.OURS)`, `THEIRS`
or `UNION` settles overlapping changes instead of recording a conflict.

## ApplyOptions

Like `git apply` by default. `check(true)` is `--check`: it fails as the
apply would, with `APPLY_FAIL`, but changes nothing. Applying is all or
nothing, as in git; `--reject`, `--3way` and filtering hunks or files are not
offered.

## CherrypickOptions and RevertOptions

Like `git cherry-pick --no-commit` and `git revert --no-commit` by default.
`mainline(n)` is `-m n`, needed for a merge commit; `mergeOptions` and
`checkoutOptions` take the `MergeOptions` and `CheckoutOptions` above. Local
changes to a file the commit touches fail with `CONFLICT`, as git refuses them.

## Rebase

A rebase in progress, driven step by step like `git rebase`: `next()` applies
the next commit and returns its `RebaseOperation`, empty when none is left;
`commit(author, committer, message)` records it, `null` author and message
keeping the original's; `finish(signature)` moves the branch; `abort()` puts
everything back. `operationCount()`, `operation(i)` and `currentOperation()`
read the plan; `originalHeadName()`, `originalHeadId()`, `ontoName()` and
`ontoId()` say what is rebased onto what. A step whose change upstream already
has fails `commit` with `APPLIED`; go on with `next()`. Merge commits are left
out, as git does.

The steps of `git rebase -i` work through the same loop: `commit` with a
message is `reword`; changing the index between `next()` and `commit` is
`edit`; `squash(committer, message)` and `fixup(committer)` fold the step into
the previous commit, keeping its author and parents, in the work tree or in
memory. A `null` squash message is git's default: both messages without the
lines that start with `core.commentChar`: `#` by default, any string such as
`§` as git allows since 2.45, and none with `auto`, since git then picks a
character that starts no line. `fixup` keeps the
previous message as it is. Both fail with `IllegalStateException` before the
rebase has written a commit, in memory too, as git refuses a leading `squash`.
libgit2 replays the steps in their original order, so they cannot be reordered
or dropped, and there is no `exec`. After a squash or fixup, `finish` copies
the notes of the folded commits to the commit the squash replaced, not to the
squashed one, since libgit2 rewrites notes from its own list of written
commits.

`RebaseOptions` is `git rebase --merge` by default. `inMemory(true)` touches
neither HEAD, the index nor the work tree: each step lands in
`inMemoryIndex()`. `mergeOptions`, `checkoutOptions`, `quiet` and
`rewriteNotesRef` deviate from the defaults.

## StashSaveOptions and StashApplyOptions

`StashSaveOptions` is `git stash push` by default: `message` is `-m`,
`keepIndex` `--keep-index`, `includeUntracked` `-u`, `includeIgnored` adds
ignored files, `keepAll` saves without resetting anything, and `paths` saves
and resets only matching tracked paths. libgit2 would stash every untracked or
ignored file whatever the paths, so `paths` with `includeUntracked` or
`includeIgnored` throws `IllegalArgumentException`.

`StashApplyOptions` is `git stash apply` by default: `reinstateIndex(true)` is
`--index`, `checkoutOptions` updates the work tree, and `progress` is told each
`StashApplyProgress` stage. Staged changes fail with `UNCOMMITTED` and local
changes in the way with `CONFLICT`, leaving everything as it was. What
`progress` throws stops the apply and comes back as the cause of a
`GitException` of `USER` and `CALLBACK`, as remote callbacks do.

## Reflog

A reference's reflog, read into memory: `entries()`, `entry(i)` and
`entryCount()`, newest first, each a `ReflogEntry(oldId, newId, committer,
message)`. `append(newId, committer, message)` and `remove(i,
rewritePreviousEntry)` change it in memory; `write()` saves it. Reading a
reference without a reflog creates an empty one, as libgit2 does.

## Signature

A record of `name`, `email` and `when`, an `OffsetDateTime` truncated to whole
seconds. `Signature.now(name, email)` uses the current time.

## Commit

`message()`, `summary()`, `author()`, `committer()`, `parentIds()` (empty for
a root commit) and `treeId()`, like `git log -1 --format=%B/%s/%an/%cn/%P/%T`;
`tree()` opens the root `Tree`. `GitObject.peelToTree()` and `peelToBlob()`
peel a commit or tag to its tree, and a tag or `<revision>:<path>` to a blob.
`body()` is `%b`, `messageEncoding()` the `encoding` header, and
`rawHeader()`, `messageRaw()` and `headerField(name)` read the commit as `git
cat-file commit` prints it. `parent(n)` opens `<commit>^<n+1>` and
`nthGenAncestor(n)` `<commit>~<n>`. `GitObject.shortId()` is `git rev-parse
--short`.

`amend(updateRef, author, committer, message, tree)` is `git commit --amend`:
a new commit with the same parents, keeping whatever is passed as `null`. Like
`Repository.commit` it reads no `user.*` config and no clock, so a `null`
committer keeps the old committer and time, where git records new ones.

## CommitGraphWriter

Writes `objects/info/commit-graph` like `git commit-graph write`:
`addRevwalk(revwalk)` adds the commits a walk reaches (`--reachable` with
`pushGlob("*")`), `addIndexFile(path)` those of a pack (`--stdin-packs`);
`write()` replaces the file and `dump()` returns its bytes instead.

## Tree and Blob

A `Tree` is one directory level, like `git ls-tree`. `entries()` lists its
`TreeEntry(name, id, type, mode)` records sorted by name; `get(name)`,
`getId(oid)` and `getPath("dir/file")` look one up, the last below this
level too. `walk(TreeWalkMode, visitor)` visits every entry below it, pre- or
post-order like `git ls-tree -r -t`, passing each entry's parent path; the
visitor returns `TreeWalkResult.SKIP` to leave a directory out or `ABORT` to
stop. A `Blob` holds a file's `content()` as stored, its `size()`, and
`isBinary()`, libgit2's guess from the first 8000 bytes.

## Tag

An annotated tag object; a lightweight tag is only a `Reference`. `id()`,
`name()`, `message()` and `tagger()` (both `Optional`), `targetId()`,
`targetType()` and `target()`; `peel()` is `<tag>^{}`, following tags of tags.
`Tag.nameIsValid(name)` checks a tag name.

## Reference

`name()`, `shorthand()`, `kind()` (`DIRECT` or `SYMBOLIC`), `target()`,
`symbolicTarget()`, and `isBranch()`, `isRemote()`, `isTag()`, `isNote()`.
`resolve()` follows symbolic references; `peelToCommit()` is
`<ref>^{commit}`. `setTarget(oid, logMessage)` and `rename(name, force,
logMessage)` return a new handle and leave this one at the old value;
`delete()` removes the reference and leaves this handle open.

## Branch

`AutoCloseable`, owning its `reference()`. `name()` is the short name, such as
`main` or `origin/main`. `isHead()`; `isCheckedOut()` also looks at linked
worktrees, and not at the main HEAD of a bare repository. `rename(name,
force)` is `git branch -m` and returns the renamed branch; `delete()` is `git
branch -D`. `upstream()` is empty without one; `setUpstream("origin/main")`
sets it and `setUpstream(null)` unsets it. `Branch.nameIsValid(name)` is `git
check-ref-format --branch`.

## CheckoutOptions

Safe by default, like `git checkout`: it refuses to overwrite local changes.
`force(true)` overwrites them; `paths(list)` limits the checkout to pathspecs,
or exact paths with `disablePathspecMatch(true)`. Without `force`,
`removeUntracked(true)` is `git clean -f`, keeping changes to tracked files;
`removeIgnored(true)` alone is `git clean -fX`, and both together are `git
clean -fx`. `recreateMissing(true)` writes files deleted from the work tree
in a safe checkout. `allowConflicts(true)` lets a safe checkout go ahead
around local changes, keeping those files, instead of failing with
`CONFLICT`. After a conflicted merge, `useOurs(true)` and `useTheirs(true)`
write one side of each conflicted file instead of conflict markers, like
`git checkout --ours` and `--theirs`. A `HARD` reset always forces its checkout: libgit2
replaces the strategy flags, so of these options only `paths` applies there.

## StatusOptions

By default `statuses()` reports like `git status --untracked-files=all`:
every untracked file, no ignored ones and no rename detection, as git2-rs,
pygit2 and Rugged do. `includeUntracked(false)`, `includeIgnored(true)`,
`detectRenames(true)` (`StatusEntry.oldPath()` then names the old path) and
`pathspecs(list)` deviate. A bare repository fails with `BARE_REPO`.

## Diff

`AutoCloseable`. `deltas()` lists a `DiffDelta` per file (a `Delta` status,
the old and new `DiffFile` with path, id, size and `FileMode`, and the rename
similarity); `stats()` is `--shortstat`; `toText(DiffFormat)` prints `PATCH`,
`PATCH_HEADER`, `RAW`, `NAME_ONLY`, `NAME_STATUS` or `PATCH_ID`; `patchId()`
is `git patch-id`'s id of the diff, the same for two commits making the same
change.
`findSimilar()` and `findSimilar(DiffFindOptions)` turn deletes and adds into
renames and copies (`-M`, `-C`, `-B`), following `diff.renames` when nothing
is set. `DiffFindOptions` thresholds are percentages, 1 to 100; libgit2 reads
0 as the default, so 0 and anything outside the range throw
`IllegalArgumentException`. `merge(other)` appends another diff. `DiffOptions`
sets pathspecs, context, untracked and ignored files, `-R`, whitespace and
submodule handling; by default it is `git diff`.

## Patch

`AutoCloseable`: one file's text changes, like git2-rs `Patch`.
`Patch.fromDiff(diff, index)` reads delta `index` of a diff; it is empty when
the diff's options leave that delta out, and a binary file's patch has no
hunks. `fromBlobs`, `fromBlobAndBuffer` and `fromBuffers` diff two blobs, a
blob and new content, or two contents without a repository; a `null` side is
an added or deleted file. A patch stays usable after its diff or blobs are
closed, and keeps its own copy of the buffers.

`delta()` is the `DiffDelta`; `hunkCount()` and `hunk(i)` read each
`DiffHunk` (old and new start and line counts, and the `@@` header);
`lineCountInHunk(i)` and `lineInHunk(i, j)` read each `DiffLine`: its
`DiffLineType` (`CONTEXT`, `ADDITION`, `DELETION` or a missing-newline note,
with `origin()` the character `git diff` prints), old and new line numbers
(`-1` on the side it is not on), and its content as UTF-8. Indexes out of
range throw `IndexOutOfBoundsException`. `lineStats()` counts context, added
and deleted lines, `size(...)` the bytes of the text, and `toText()` prints
the file's part of `git diff`.

## Blame

`AutoCloseable`. `hunks()` lists `BlameHunk`s in line order, each with its
line range, the final and original commit ids, signatures and path, the
summary and the boundary flag; `hunkByLine(n)` finds one, `lines()` reads the
blamed text. `blameBuffer(bytes)` blames edited content on top, like
`git blame --contents`, with uncommitted lines on an all-zero id
(`Oid.isZero()`); its `lines()` are the given content's, and an empty buffer
is refused. `BlameOptions` sets `newestCommit`, `oldestCommit`,
`lines(min, max)`, `firstParent`, `ignoreWhitespace` and `useMailmap`.

## NameRevOptions

By default `git name-rev --name-only <id>`: any reference under `refs/` may
name the commit. `tags` (`--tags`), `refs` (`--refs`) and `exclude`
(`--exclude`) narrow the references; a glob matches the whole name or any part
after a `/`, and a match of only a part shortens the names, as git does.
libgit2 has no name-rev, so `nameRev` ports git's walk and tie-breaks, and
`NameRevIT` compares every name with git's on a generated history.

## ArchiveOptions

By default `git archive <tree-ish>`: a tar of the whole tree. `format`
(`TAR`, `TGZ`, `ZIP`), `prefix` (`--prefix`) and `paths` (files and
directories, without wildcards) deviate. The tar is byte for byte the one git
writes, including the pax comment holding the commit id; the zip holds the same
entries, modes, times and comment, though another zlib may deflate them
differently. Like git, the archive applies the `.gitattributes` filters and
leaves out `export-ignore` paths, reading `.gitattributes` from the archived
tree alone, never the index or the work tree; `export-subst` is not expanded. A
path in `paths` that matches nothing fails with `NOT_FOUND`, as git does. Past
65535 entries or 4 GiB the zip gets git's ZIP64 records, and a tar entry past
8 GiB gets a pax `size`. A blob larger than `core.bigFileThreshold` (512 MiB
unless configured) is streamed without the `.gitattributes` filters, as git
streams it. A tree entry named `.` or `..`, or holding `/` or `\`, fails with
`INVALID` before anything is written. A directory whose name the host file
system cannot hold or create, such as `a:b` or `nul` on Windows, is archived,
but only patterns that need no directory, like `*.log`, match beneath it.

## DescribeOptions

By default `git describe`: annotated tags only, 7-character ids. `tags`,
`all`, `pattern`, `firstParentOnly`, `showCommitIdAsFallback` (`--always`),
`abbreviatedSize`, `alwaysUseLongFormat` (`--long`) and `dirtySuffix`
(`--dirty`) deviate. With no tag to use it fails with `errorClass()`
`DESCRIBE`.

## Revwalk

`AutoCloseable` and `Iterable<Oid>`, like `git rev-list`. `pushHead()`,
`push(oid)`, `pushReference(name)`, `pushGlob(glob)` and `pushRange("a..b")`
pick the starting commits; `hide(oid)`, `hideHead()`, `hideReference(name)`
and `hideGlob(glob)` leave commits and their ancestors out. `sorting(Set<Sort>)`
takes `TOPOLOGICAL`, `TIME` and `REVERSE`; `firstParentOnly()` is
`--first-parent`. `paths(pathspecs)` is `git rev-list -- <path>...`: only
commits that change a path, with git's default history simplification, so a
merge that matches one parent under the paths follows only that parent.
libgit2's own path filter follows every parent, so libgit4j ports git's rule.
A commit hidden through an annotated tag counts as hidden directly, as with
git's `^tag`. `PackBuilder.insertWalk` refuses a walk with paths.
`reset()`, the end of a walk and a failed walk clear the pushed and hidden
commits, the sorting, `firstParentOnly()` and the paths. A missing reference fails with
`errorClass()` `REFERENCE`, and a glob reaching outside `refs/` matches
nothing.

## TreeBuilder

`insert(filename, oid, FileMode)` adds one entry of one tree level and
`write()` returns the tree's `Oid`; nested trees are built bottom-up.
`FileMode` is `TREE`, `BLOB`, `BLOB_EXECUTABLE`, `LINK` or `COMMIT`. It skips
the index's path checks, so it can write a tree a checkout refuses, as tests of
that refusal need.

## FetchOptions

Applies to clone, fetch, push, ls-remote, submodule update and submodule add.
Push and ls-remote ignore `depth`, `tags` and `prune`; only push sends
`pushOptions`.

| Option | Default |
|:-------|:--------|
| `depth(n)` | full history; see the local-transport note below |
| `tags(Tags)` | `remote.<name>.tagOpt`, else `AUTO`, git's tag following |
| `prune(boolean)` | `remote.<name>.prune`, else `fetch.prune`, else no pruning; `git fetch --prune` |
| `credentials(username, password)` | none; see [Credentials](#credentials) |
| `sshKey(SshKey)`, `hostKeyCheck(Predicate<HostKey>)` | see [SSH](#ssh) |
| `retryer(Retryer)` | `Retryer.NEVER`; see [Retryer](#retryer) |
| `logger(Logger)`, `logLevel(Logger.Level)` | `Logger.SystemLogger` at `FULL` |
| `allowFileProtocol(boolean)` | `false`; see [Submodule](#submodule) |
| `pushOptions(List<String>)` | none; `git push -o`, needs `receive.advertisePushOptions` on the server; refuses an option with a newline or NUL, or over 65516 UTF-8 bytes (one pkt-line) |
| `pushNegotiation(PushNegotiation)` | none; see below |

`pushNegotiation` is libgit2's `push_negotiation` callback (git2-rs
`RemoteCallbacks::push_negotiation`, LibGit2Sharp
`OnNegotiationCompletedBeforePush`), git's `pre-push` hook in Java. Push calls
it once per attempt, after it knows which references it updates and before it
sends any object or reference. It gets one `PushUpdate` per reference: the
`sourceRefname` (empty for a deletion), the `destinationRefname`, the `oldId`
the remote has (zero when created) and the `newId` (zero when deleted).
Throwing aborts the push with a `GitException` of code `USER` and class
`CALLBACK`, with the exception as its cause.

libgit2's local transport cannot fetch shallow. A depth on a `file://` URL
fails with `NOT_SUPPORTED` ("shallow fetch is not supported by the local
transport"), where git would make a shallow clone; libgit4j keeps libgit2's
refusal. From a plain local path, `git clone` itself ignores `--depth`, and so
does `CloneBuilder.clone`, logging "warning: --depth is ignored in local
clones." It leaves out git's "use file:// instead", since that fails here.

Interrupting the calling thread cancels the transfer, or the checkout that
follows a clone or submodule update, at the next progress report and throws a
`GitException` with `isCancelled()`. Checkout progress is reported once
libgit2 knows how many files it will update, starting at 0 of that total.

### Credentials

The username and password answer the server's first request for credentials
over HTTP basic authentication. If the server rejects them, the operation fails
with `AUTH` instead of asking again. Without credentials, a server that asks
for them fails the operation with `AUTH` on every platform, naming the
redacted URL; any later failure that is not about authentication keeps its own
code. Here a failure is about authentication when libgit2 returns `GIT_EAUTH`,
or when its error class is `HTTP` and its message names status 401 or 407, or
when its class is `HTTP` or `NET` and its message is one of libgit2's
authentication messages, such as "too many redirects or authentication
replays", "server requires authentication that we do not support" or "ntlm
authentication failed". Any other HTTP failure, such as an unexpected content
type or redirect, keeps its own code.

On Windows, a server that offers NTLM or Negotiate may still accept the user's
Windows credentials. libgit2 tries them on its own, for Local Machine, Intranet
and Trusted zone hosts only. If the server rejects them, libgit2 replays the
request until it gives up with "too many redirects or authentication replays",
and the operation fails with `AUTH`; the cause carries libgit2's message. The
same holds for a request from another origin. If the server accepts them and
the operation later fails with any other HTTP status, such as a 404, a 413 or
a 500, that failure keeps its own error; a 429 or a 5xx stays retryable. Also
on Windows, a server that offers only authentication schemes libgit2 does not
know fails with `GENERIC`, because libgit2 rejects it before asking libgit4j.

Credentials go only to the origin (scheme, host and port, not path) of the
operation's URL:

- the clone URL for a clone;
- the remote's URL for a fetch;
- the parent repository's `origin` remote for a submodule update, so never to a
  submodule hosted elsewhere, and nowhere if the parent has no `origin` remote.

A request for credentials from any other origin fails the operation with `AUTH`,
naming the redacted URL, unless the operation then fails for a reason other
than authentication. While credentials are set, redirects to another host
are not followed; redirects on the same host are, except on Windows. There
libgit2's own transport (`transports/winhttp.c`) turns off WinHTTP's
redirects and follows a redirect only when its `Location` starts with
`https://`. Any other `Location` replays the original URL until libgit2 gives
up with "too many redirects or authentication replays". libgit4j does the
same as libgit2 here.

**Future:** libgit4j may follow plain-`http://` redirects on Windows in a
later version.

### SSH

`ssh://` and scp-style (`git@host:path`) URLs go through libssh2, which signs
with ed25519, ECDSA or RSA keys (SHA-2 only: `rsa-sha2-256`/`512`), and
refuses servers whose host key only signs with SHA-1 `ssh-rsa` or is DSA, as
OpenSSH does by default.

| Option | Default |
|:-------|:--------|
| `sshKey(SshKey)`, `sshKey(username, SshKey)` | the ssh-agent's keys, then `~/.ssh/id_ed25519`, then `~/.ssh/id_ecdsa`, each tried only if present, needing no passphrase and readable by libssh2; never an RSA key |
| `hostKeyCheck(Predicate<HostKey>)` | trust only host keys `~/.ssh/known_hosts` lists for the host |

`SshKey.fromFile(path)`, `SshKey.fromMemory(privateKey)` and
`SshKey.fromAgent()` follow git2-rs `Cred::ssh_key`, `ssh_key_from_memory` and
`ssh_key_from_agent`; `passphrase(p)` decrypts a file or memory key. The user
is the URL's, else the one given to `sshKey`, else the local user, as `ssh`
does. Each key is offered once; when the server accepts none, the operation
fails with `AUTH` and class `SSH`, naming the keys tried. The agent is
`SSH_AUTH_SOCK`, or on Windows Pageant or the OpenSSH agent's pipe.
`credentials(user, password)` logs in over SSH as that user with that password
when the URL names no user or the same one. When the URL names another user,
the password is never sent: the agent and default keys are tried as the URL's
user, and if they fail too, `AUTH` names both users and the key failure.

A `HostKey` carries the host, the key `type`, the `key` in SSH wire format, its
`sha256` and `fingerprint()` as `ssh-keygen -l` shows it, and `knownHost()`,
libgit2's verdict against `known_hosts`. A host key that is not trusted fails
the operation with `CERTIFICATE` and class `SSH`, naming the fingerprint.

`~` is libgit2's home directory: `HOME`, or on Windows the first of `HOME`,
`HOMEDRIVE` followed by `HOMEPATH`, and `USERPROFILE` that exists, unless
`Libgit4j.setHomeDirectory(path)` sets another (`GIT_OPT_SET_HOMEDIR`).
`Libgit4j.homeSearchPath()` lists the directories in use.

libssh2 is not OpenSSH: it reads neither `~/.ssh/config` nor
`/etc/ssh/ssh_known_hosts`, so host aliases, `ProxyJump` and `IdentityFile`
do not apply, and FIDO (`sk-`) keys and
keyboard-interactive authentication are not supported.

### Retryer

`Retryer.NEVER`, the default, never retries, like git's default
`http.maxRetries=0`. `new Retryer.Default(maxRetries, retryAfter, maxRetryTime)`
retries [transient network failures](#gitexception) with git's meaning of
`http.maxRetries`, `http.retryAfter` and `http.maxRetryTime`: up to `maxRetries`
retries after the first attempt, waiting `retryAfter` before the first retry and
doubling each time, never longer than `maxRetryTime`. `new Retryer.Default()` is
2 retries, waiting 1 second and then 2 seconds, capped at 10 seconds.

`Retryer.Default` gives up at once on any other failure, and when the thread is
interrupted, before or while waiting; the interrupt status is kept.

## Logger

Logger is based on Feign's `Logger`. Subclasses implement `log`, through a
protected constructor. The default text looks like what the git CLI prints for
the same operation:

- the equivalent command, with the URL redacted;
- the server's `remote:` lines, a line longer than 65516 characters split
  there: the pkt-line payload limit, counted in characters rather than bytes,
  never between the two halves of a surrogate pair;
- "Receiving objects" and "Updating files" progress, at most once per second;
- `HEAD is now at <abbreviated id> <subject>` after a clone;
- `warning: ...`, such as a depth ignored for a local clone;
- `Submodule path '<name>': checked out '<id>'`.

Each event is also a method you can override, so an SLF4J or metrics adapter
can take more detail:

- `logStart`
- `logWarning`
- `logCheckedOut(operation, commit, subject)`
- `logSuccess`
- `logFatalError`
- `logRetry`
- `logCredentialRequest(operation, url, username, credentialAttempt)`
- `logRemoteMessage`
- `logTransferProgress`
- `logCheckoutProgress(operation, checkedOutFilePath, completedFiles, totalFiles)`

Passwords are never shown; credentials are reported by username only. Text from
the server or the repository goes through `Logger.printable(String)` before it
reaches `log`. `printable` escapes control characters and line and paragraph
separators, so a server cannot forge log lines or send terminal escape
sequences.

URLs are redacted so they fail closed: the userinfo is masked as `user:***@` or
`***@`, and everything up to the last `@` counts as userinfo, so a URL with `@`
in its path is masked too much rather than a password too little. A URL whose
host cannot be told for sure has no origin, so it never gets credentials.

An exception thrown by a callback while libgit2 runs the operation
(`logCredentialRequest`, `logRemoteMessage`, `logTransferProgress`,
`logCheckoutProgress` or another callback) fails it with a `GitException` with
code `USER` and class `CALLBACK`, whose cause is that exception. One thrown by
any other event fails the operation as thrown, except from `logFatalError`,
where it is suppressed into the failure being reported. The default
`logFatalError` logs each suppressed exception after the `fatal:` line, such as
a failure to remove what the operation created.

### Operation

Every event names its `Operation`, a sealed interface with six records:
`Operation.Clone(url, revision, depth)`, `Operation.Fetch(url, refspecs, depth)`,
`Operation.Push(url, refspecs)`, `Operation.LsRemote(url)`,
`Operation.SubmoduleUpdate(name, url, commit, depth)` and
`Operation.SubmoduleAdd(url, path, depth)`. `toString()` is the
equivalent git command with the URL redacted, for example
`git clone --revision <id> --depth 1 https://***@host/repo`.

## Oid

Holds its `ObjectFormat`, returned by `objectFormat()`. `fromString` accepts 40
(SHA-1) or 64 (SHA-256) hex characters and `isFullObjectId` checks a string
first; `toString()` and `abbrev(n)` format it. `ObjectFormat.idByteLength()` is
the size of an id in bytes, 20 or 32, and `ObjectFormat.toString()` is git's
name, `sha1` or `sha256`.

## Config

`get(key)` returns an `Optional`, and `getLong(key)` an `OptionalLong` read
like `git config --type=int`, so `512m` is 536870912; `set(key, value)` takes dotted keys like
`submodule.lib.url`. `remove(key)` is `git config unset`, and
`removeMultivar(key, regexp)` removes the values of a multivar that match. A
key with an entry that has no value, such as a bare `active` line, fails
`removeMultivar` with `NOT_SUPPORTED`, since libgit2 would crash matching it;
`remove` removes such a key when it has that one entry. `Config.open(path)` reads a file directly.

## Submodule

`name`, `path`, `url` (the configured URL, else `.gitmodules`), `headId`,
`workTreeId`, `init(overwrite)`, `update()` and `update(FetchOptions)`, like
`git submodule update --init`. `setUrl(url)` is `git config
submodule.<name>.url <url>`, after an `init` that keeps a URL already set;
unlike git2-rs `submodule_set_url`, it leaves `.gitmodules` alone, and it fails
with `NOT_FOUND` when neither HEAD, the index nor `.gitmodules` has the
submodule. A URL changed with it, or with `config().set`, takes effect on the
next update. Like `git submodule update`, it fails with `EXISTS` when the
submodule is not cloned yet and its path holds files, so a retry never removes
files that were there before. Before a retry, and when the update
fails for good, it removes what it created in the submodule's path and in
`.git/modules/<path>`, so the next update starts clean. libgit4j creates the
submodule's repository itself before the first clone, so that clean-up stays
inside the superproject. A submodule without a URL fails with `NOT_FOUND`.

With a depth, like `git submodule update --depth`, the update first fetches at
that depth only the remote's default branch into a submodule it clones, as
`git clone --single-branch` does, and narrows `remote.origin.fetch` to it. One
connection finds the branch and fetches it. When the remote's HEAD names no
branch, such as a detached HEAD, it fetches the configured branches and leaves
`remote.origin.fetch` as it is. A submodule already cloned fetches its
configured branches. If the recorded commit is still missing, because it is
behind a branch tip, it then fetches that commit by id at the same depth. A
recorded tip therefore works even on servers that refuse ids they do not
advertise. libgit2's own submodule update fetches only the branches and would
miss a commit behind a tip.

Like git since 2.38.1 (`protocol.file.allow=user`), an update from a local
path or a `file://` URL, or from a relative URL under a local parent, fails
with `NOT_SUPPORTED` unless `FetchOptions.allowFileProtocol(true)` is set, the
equivalent of `git -c protocol.file.allow=always`.

`sync()` is `git submodule sync`: it copies the `.gitmodules` URL, a relative
one resolved against the parent's remote, to `submodule.<name>.url` when the
submodule is initialized, and to the cloned submodule's remote; on Windows a
local path gets forward slashes where git writes backslashes, and git accepts
both. `deinit(force)` is `git submodule deinit`: it empties the working tree,
removes every `submodule.<name>.*` key, leaving an empty section header that
libgit2 never drops and git ignores, unsets the module's `core.worktree`, and
keeps `.git/modules/<path>`, from which the next update checks out again; if
that update fails, it is undone, removing only the keys the update added, and
the submodule stays deinitialized. Without `force` it fails with `MODIFIED` on
staged or unstaged changes, untracked files, another checked-out commit, or
files in a directory without `.git`, as git does. A working tree with its own
`.git` directory, or a key with several entries one of which has no value,
fails with `NOT_SUPPORTED` before anything changes; a working tree that
resolves outside the parent's, through a symbolic link, fails with `INVALID`.

## PackBuilder

`git pack-objects`, from `repository.packBuilder()`: `insert(id, path)`,
`insertRecursive(id, path)`, `insertTree(id)`, `insertCommit(id)` (its tree,
not its parents) and `insertWalk(revwalk)` collect objects; `write()` writes
`pack-<name>.pack` and its index into `objects/pack`, `write(directory)` into
another directory, and `writeToBytes()` returns the pack alone, like
`--stdout`. `objectCount()`, `written()`, `name()` and `setThreads(n)` complete
it.

## Conveniences

LibGit2Sharp-inspired helpers on the git2-rs layer. v1 has
`repo.submodules()` as a list and `reference.peelToCommit()`; more are added
only when a real caller needs them.

## GitException

`GitException` is an unchecked exception (a `RuntimeException`), so callers do
not have to catch or declare it. It is thrown for every negative libgit2
return. It is built from `git_error_last()`, read right after the failed call
on the same thread (see
[Errors]({{ site.baseurl }}{% link introduction.md %}#errors)).

It has:

- `code()`, an `ErrorCode`; `ErrorCode.libgit2Value()` is libgit2's number for it
- `errorClass()`, an `ErrorClass`
- `isCancelled()`
- `isTransientNetworkFailure()`

A repository owned by another user fails with `OWNER`, like git's "detected
dubious ownership". The message ends with git's hint: "To add an exception for
this directory, call: git config --global --add safe.directory <path>".

`isTransientNetworkFailure()` tells whether a retry may help. It is true for
`TIMEOUT`, for an unexpected `EOF`, for an `OS` error only when connecting had
started and the server never answered (how libgit2 reports a refused or
unreachable server), and for `NET`, `HTTP` and `SSL` errors that report an HTTP
5xx or 429 status, an early EOF or a dropped connection. A 404, a 403, a
server refusing an unadvertised commit id and every other `NET`, `HTTP` or
`SSL` error are permanent. It is never true for `AUTH`, `CERTIFICATE`, `USER`
(including failed callbacks), `NOT_SUPPORTED`, or cancellation.
