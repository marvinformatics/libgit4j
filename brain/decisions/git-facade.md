---
type: decision
title: The Git facade is the main public API, over the git2-rs core
updated: 2026-12-13
sources:
  - owner 2026-12-12 "I would like to fold Index into  Reposity"
  - owner dialog 2026-12-12 "Separate Git facade"
  - owner dialog 2026-12-12 "Overload constructor"
  - owner 2026-12-12 "Maybe constructor methods."
  - owner 2026-12-12 "I was thinking an api like this"
  - owner 2026-12-12 "for each command, return a result type"
  - owner 2026-12-12 "Let's make that the main public API"
  - owner 2026-12-12 "both local() and builder() return a GitBuilder"
  - owner 2026-12-12 "Push is a tricky command for us"
  - owner 2026-12-12 "push(), fetch() and pull() all like addAll()"
  - owner 2026-12-12 "Are documentation and examples oriented to new Git API?"
---

# The Git facade is the main public API, over the git2-rs core

## Orders

- 2026-12-12: "I would like to fold Index into  Reposity

  And simplify the api to allow commands to be given straight repo.

  Can you make me a proposal for that?!"
- Dialog, 2026-12-12, "How should libgit4j add git-style commands (add,
  commit -s -S, push, pull)? My proposal keeps the Index class for merge
  results and conflicts, which AGENTS.md's git2-rs rule requires.":
  "Separate Git facade". The option read: "new Git(repo).add(\".\")
  .commit(...).push(), JGit-porcelain style. Keeps Repository's 124 methods
  from growing."
- Dialog, 2026-12-12, "Should the new commit command read
  user.name/user.email from git config and include a built-in ssh-keygen
  signer?": "Overload constructor. User might just use whatever is on
  environment or set details."
- 2026-12-12, refining that answer: "Maybe constructor methods."
- 2026-12-12, superseding that shape:

  ```text
  I was thinking an api like this:

  var git = Git.local();
  or
  var git = Git.builder().withIdentity(...).withSigner(...).withConfigs(...).build();

  try (var git = Git.local().open(Path.of(..));)  { // or var git = Git.local().clone("https://....");
  {
    git.addAll();
    git.commit().all().signed().message("").call(); // or shortcut git.commit("message");
  // commit(message, options) is a good option too.
    git.push().call(); // or git.push(options);
  }


  Methods without args on git will act like a builder, and only do anything after `call()`


  I would like this for most commands available on git... you probably know what the top 20 most popular git commands, start there
  ```
- 2026-12-12, on results: "for each command, return a result type that
  hold the git command string that would be executed and the text output
  for that. so a toString() would pretty print the gitCommand + the
  output. And with methods that allow extract the details from result.
  I'm not sure if it's a single result, or each command holds it's own
  result type. the output don't need to match verbatin the git command
  output... just broad brushes"
- 2026-12-12, on the facade as a whole: "awesome, that looks gold. Let's
  make that the main public API we will present on the documentation,
  with possibility to dig into internals using repo().index() and all the
  schenanigans you did before."
- 2026-12-12, refining the shape: "Now that I though a bit more, both
  local() and builder() return a GitBuilder. local() just has a lot
  populated. And both open and clone methods operate like a build method"
- 2026-12-12, on push: "Push is a tricky command for us, it shouldn't need
  arguments"
- 2026-12-12, following up: "push(), fetch() and pull() all like
  addAll()"
- 2026-12-12, on the docs: "Are documentation and examples oriented to new
  Git API? Must also include advanced docs that exposes repo, index and
  all complications/complexity"

## Decision

- **A `Git` facade**, layered on top, JGit-porcelain style, so
  `Repository` does not grow.
- **The main public API:** the facade (`GitBuilder`, the
  repository-bound `Git`, `call()` builders and `GitResult` types) is what
  `docs/` presents first.
- **Digging deeper:** the git2-rs-shaped layer stays and is reached from
  the bound `Git` through `repo()`, as in `git.repo().index()`. `docs/`
  presents it as the way into the internals.
- **Docs:** `docs/examples.md` shows only the facade. A new
  `docs/advanced.md` covers the Repository API reached through
  `git.repo()`, with its complexity in the open: `Index` versus in-memory
  indexes, handle ownership and `close()`, one `Repository` per thread,
  `TreeBuilder`, low-level and signed commits, callbacks, SHA-256 limits
  and errors. Agent B writes it in
  [#122](https://github.com/marvinformatics/libgit4j/pull/122).
- **Root AGENTS.md:** the API rules gain a matching line, that the facade
  is the documented front door and the git2-rs core underneath is
  unchanged. Agent B adds it in facade PR 1, alongside the git2-rs rule,
  whose wording stays as it is.
- **`Index` stays a class**, and `Repository` keeps its git2-rs core. The
  owner chose the facade instead of folding `Index` in, so the root
  AGENTS.md rule ("The core is git2-rs-shaped… never replacing the git2-rs
  layer") stands unchanged ([git2-rs core](git2-rs-core.md)).
- **`GitBuilder`:**
  - `Git.local()` and `Git.builder()` both return a `GitBuilder`.
    `local()` comes pre-populated from the environment: identity from
    `user.name` and `user.email` in config or the `GIT_AUTHOR_*` and
    `GIT_COMMITTER_*` variables, as git does. `builder()` is set through
    `withIdentity(...)`, `withSigner(...)` and `withConfigs(...)`.
  - There is no separate context object and no `build()`: `open(path)` and
    `clone(url)` are the terminal build methods and return the
    `AutoCloseable` object bound to that repository.
  - The manager's choices, open to the owner's override: `init(path)` is a
    third terminal method; `builder()` starts empty; the bound object is
    named `Git`; `clone` takes its options through a `CloneOptions`
    parameter; a `GitBuilder` is reusable, so one builder can open, init
    or clone more than one repository.
- **Commands:**
  - A no-argument command method returns a command builder that acts only
    on `call()`: `git.commit().all().signed().message("...").call()`.
  - An argument form is a shortcut that runs at once: `git.commit("msg")`,
    `git.commit(msg, options)`, `git.push(options)`.
  - `git.addAll()` is a no-argument shortcut that runs at once, the
    owner's own example and an exception to "Methods without args on git
    will act like a builder".
  - For facade PR 2, the manager's decisions applying that rule:
    - every no-argument builder ends in `call()`, and its modes are flags
      mirroring git's (`tag().delete().name(n).call()`,
      `branch().list().call()`), with INVALID for contradictory settings;
    - shortcuts with arguments run at once: `tag(name)`, `branch(name)`,
      `checkout(rev)`, `restore(paths)`, `reset(rev, type)`, `show(rev)`;
    - the method is named `checkout` because `switch` is a Java keyword;
      results report `git switch` where git would.
- **Push, fetch and pull need no arguments:** `git.push()`, `git.fetch()`
  and `git.pull()` run at once, like `addAll()`, the owner's exceptions to
  "Methods without args on git will act like a builder". Advanced
  settings go through argument forms such as `git.push(options)`. The
  manager's choices, open to the owner's override:
  - credentials are set once on `GitBuilder` with `withCredentials(...)`;
  - credentials given to `clone` are remembered, and every network command
    of that `Git` uses them;
  - push goes to the upstream, or to `origin` under the same branch name,
    as git's `push.default=simple`;
  - a `Git` holds credentials only in memory, never writes them to config,
    and drops them on `close()`;
  - a `Git` from `open(path)` without `withCredentials` uses the SSH
    defaults; for HTTPS, one built from `Git.local()` falls back to git's
    configured credential helper, as the git CLI does, so an opened HTTPS
    clone pushes with zero config. A `clone` through `Git.local()` without
    credentials uses the helper too. That is a deliberate deviation:
    git2-rs, LibGit2Sharp, pygit2 and Rugged offer a helper only as an
    opt-in, which is what `Git.builder()` does: no helper unless it opts
    in with `withCredentialHelper()`;
  - the helper is read only from the global (including XDG), system and
    ProgramData config levels, never the local or worktree levels, so an
    untrusted checkout can't run a command through `credential.helper`;
  - `pull()` follows `pull.rebase` and `pull.ff` from config; when they
    are unset it fast-forwards if it can, and otherwise fails clearly on
    divergent branches, as modern git does.
- **Signing:** the signer comes from `withSigner`, and from the environment
  for `Git.local()`. Which environment settings drive it (for example
  `commit.gpgSign`, `gpg.format=ssh`, `user.signingKey`) is still open: the
  owner has not answered that question.
- **Scope:** the top ~20 git commands first, then most git commands.
- **Results:** every command returns a result that carries the git
  command line it stands for and a broad-brush text output, not git's
  verbatim output. The owner left one type or one per command open; the
  manager chose, and the owner may override:
  - a common `GitResult` interface with `command()`, the equivalent git
    command line, and `output()`; `toString()` is `$ command`, a newline,
    then the output;
  - each command returns its own record implementing it, such as
    `CommitResult`, `PushResult`, `StatusResult` and `LogResult`, with
    accessors for the details;
  - `command()` and `output()` never hold secrets: no URL userinfo, tokens
    or key material.
- **Who and when:** agent B, in batches, starting with #116. The first
  batch, the manager's pick from "top 20": init, clone, add, rm, mv,
  commit, status, log, diff, show; branch, checkout/switch, restore,
  reset, tag; fetch, pull, push, merge, rebase, stash, remote.
- **Where applied:** facade PR 1,
  [#116](https://github.com/marvinformatics/libgit4j/pull/116), merged as
  6a1b906 after five review rounds:
  - `GitBuilder` (`local()` and `builder()`) and `Git` with `add`,
    `addAll`, `commit`, `rm`, `status`, `push`, `fetch`, `pull` and
    `submoduleUpdate`, typed `GitResult` records, and credentials given
    once;
  - facade commands reread the index from disk, like git;
  - `pull` anonymizes the URL in `MERGE_MSG`;
  - `push` follows simple mode; short names are looked up the way git
    does (tags before branches); unlike git, a commit id or revision
    expression is refused as a source;
  - `commit` takes `index.lock` first;
  - the front-door line in the root AGENTS.md API rules, and the README,
    `docs/index.md` quick start, `planned-api.md` and
    `coming-from-jgit.md`.

  The docs split landed in
  [#122](https://github.com/marvinformatics/libgit4j/pull/122), merged as
  0c44e40, with two should-fixes from #116 folded in, and docs follow-ups
  in [#137](https://github.com/marvinformatics/libgit4j/pull/137), merged
  as e62c1e2 (a runnable introduction, local push examples, a pull
  pointer, a handle-closing example).

  The credential helper landed in
  [#139](https://github.com/marvinformatics/libgit4j/pull/139), merged as
  0ed7119. It runs `git credential fill`, so it needs git on the `PATH`,
  non-interactively with `GCM_INTERACTIVE=never` and
  `GCM_GUI_PROMPT=false`; the macOS keychain and libsecret may still
  prompt. It is interruptible, credentials are counted per origin, and
  `withFetchOptions` keeps given credentials in either order, a gap found
  as the first consumer moved to the facade. The first consumer now uses
  `Git.builder()`.

  [#151](https://github.com/marvinformatics/libgit4j/pull/151), agent B,
  merged as b28f610, contains, as the manager's decisions:
  - credential approve and reject, run only for helper-supplied
    credentials: approve when the network call succeeds, reject on the
    server's refusal, matching the CLI;
  - `withConfigs` reaching the helper through `GIT_CONFIG_COUNT`
    environment entries, not `-c`, so values stay off the command line;
  - separately, `mv` `force()` setting replaced destinations aside and
    restoring them on failure;
  - `Diff.patchId()` never returns null, an empty diff included.

  [#177](https://github.com/marvinformatics/libgit4j/pull/177), merged
  as 931d334: a credential helper call is killed only when it is
  abandoned, as the git CLI does, with tests. On Windows, a process that
  Git for Windows' shell starts in the background escapes an abandoned
  call.

  PR 2, [#141](https://github.com/marvinformatics/libgit4j/pull/141),
  merged as b496b8a: log, show, diff, tag, branch, checkout, restore and
  reset, with builder flags and INVALID refusals. The manager renamed the
  query `Git.branch()` to `currentBranch()`, because `branch()` is now the
  builder and the snapshot isn't released. `restore` of an unmatched
  pathspec fails like git. The manager's readings:
  - `restore --staged` on an unborn branch fails with UNBORN_BRANCH, like
    git;
  - `checkout("HEAD")` stays on the branch;
  - `show()` gives the commit header plus the first-parent patch, with no
    tag header and no combined diff;
  - a mixed reset doesn't print git's "Unstaged changes" list.

  PR 3, [#147](https://github.com/marvinformatics/libgit4j/pull/147),
  agent B, merged as 8ebca53: merge, rebase, stash, remote, mv,
  cherry-pick and revert. The manager's decisions for it:
  - content conflicts return the outcome CONFLICTS with the paths and
    leave the repository mid-operation, as git and JGit do; local changes
    in the way throw CONFLICT and change nothing;
  - `--continue` is named `resume()`, because `continue` is a Java
    keyword;
  - `rebase -i` is out of PR 3; once sketched as a typed todo list on
    top of `RebaseSquash`, it is not planned until the owner says so
    (the owner's "Keep #105, nothing more (Recommended)", 2026-12-13);
  - cherry-pick and revert sequences persist in git's own `.git/sequencer`
    format, so the git CLI and a new `Git` can both continue them;
  - `merge` takes one revision, since libgit2 has no octopus merge;
  - `mv` is a file move plus an index update, since libgit2 has no `mv`.

  Decided during review (manager-approved):
  - an abort that doesn't rewind is its own outcome,
    ABORTED_WITHOUT_REWINDING;
  - `-n` (no commit) never moves HEAD;
  - rebase refuses any local change, like git;
  - `revert -n` keeps `REVERT_HEAD`, as git 2.43 does;
  - an empty cherry-pick or revert in a sequence stops with its own
    outcome, EMPTY, keeping the state as git 2.43 does; `skip()`
    (`--skip`) is the way on, and `resume()` stops again;
  - `mv` refuses any destination beyond a symbolic link with INVALID, a
    deliberate safety deviation from git 2.43, whose
    `git mv a.txt link/x.txt` moves the file out of the work tree; a
    symlink counts as a file (lstat), as in git;
  - `mv` refuses overlapping sources up front, a deliberate deviation
    from git 2.43, which fails part way;
  - rebase drops commits whose patch id is already upstream, as git does,
    through a new public `Diff.patchId()` (git2-rs `patchid`);
  - `MergeResult` carries `squash()`;
  - chained `-n` cherry-picks and reverts are allowed, as git allows
    them;
  - `abort()` aborts either a cherry-pick or a revert sequence, as git
    2.43 does; `resume()` and `skip()` refuse the other action's sequence
    with git's wording;
  - rebase stores its upstream in `.git/rebase-merge/libgit4j-upstream`,
    so the patch-id filter survives a stop;
  - libgit4j refuses to take over a rebase the git CLI started, because
    libgit2 can't read git's rebase state;
  - `mv -f` onto a hard link of the source removes the source, a
    deliberate deviation from git 2.43, which leaves it on disk as
    untracked because rename(2) does nothing between hard links; the
    index matches git;
  - a negative mainline in `sequencer/opts` is refused with INVALID, a
    deliberate deviation from git 2.43, which accepts it.

  [#142](https://github.com/marvinformatics/libgit4j/pull/142), merged as
  56a785d: `Submodule.setUrl(String)` writes the local config
  (`git config submodule.<name>.url`), not `.gitmodules`, because the
  first consumer rewrites submodule URLs before update; it also carries
  #139's follow-ups.

## Replaced

The context-object shape, from "I was thinking an api like this":
`Git.local()` returned the environment's context,
`Git.builder()...build()` built one explicitly, and that context's
`open(path)` and `clone(url)` returned the repository-bound object.

From the same sketch, `git.push().call()`: push, fetch and pull now run at
once with no arguments.

The earlier shape, from "Maybe constructor methods.": `Git.of(repo)`,
`Git.of(repo, identity)` and `Git.of(repo, identity, signer)` factories,
`Git.open(path)` and `Git.clone(url, dir)`, optional withers, and the
manager's reading that `Git.of(repo)` signs from the environment.

See the [master plan](../plan/master-plan.md) and
[conflicts.md](../conflicts.md).
