---
title: Examples
nav_order: 2.5
---

# Examples
{: .no_toc }

1. TOC
{:toc}

---

`Git` runs git's everyday commands on one repository. Every example here uses
it; [Going deeper]({{ site.baseurl }}{% link advanced.md %}) shows the
`Repository` API underneath, which `git.repo()` returns.

Each example is the body of a test in
[`DocsExamplesIT`](https://github.com/marvinformatics/libgit4j/blob/main/tests/src/test/java/com/marvinformatics/libgit4j/it/DocsExamplesIT.java),
run against SHA-1 and SHA-256 repositories served over HTTP, and
`DocsExamplesTest` fails when a block here differs from its test. The
assertions show what each call returns. In them:

- `url` is a repository with three commits on `main` (`one`, `two`, `three`)
  and a `feature` branch; `commitId` is the id of `two`;
- `privateUrl` is the same repository behind HTTP basic auth, and `token` its
  password;
- `superprojectUrl` is a repository with one submodule, `lib`;
- `directory` and `home` are empty directories; `format` is the
  `ObjectFormat` the server uses.

## Set up a Git

`Git.local()` and `Git.builder()` return a `GitBuilder`. `Git.local()` starts
from git as this machine runs it: `GIT_AUTHOR_*` and `GIT_COMMITTER_*`, else
`user.name` and `user.email`. Its `open`, `init` and `clone` build a `Git`
that owns the repository and closes it.

<!-- DocsExamplesIT#openWithGitLocal -->
```java
new CloneBuilder().clone(url, directory).close();

try (Git git = Git.local().open(directory)) {
  assertThat(git.currentBranch()).contains("refs/heads/main");
  assertThat(git.objectFormat()).isEqualTo(format);
}
```

`Git.builder()` ignores those variables and reads the identity only from the
repository's config. Either builder takes:

- `withIdentity`, the author and committer, at the time of each commit;
- `withSigner`, which signs the commits that ask with `signed()`; here an
  ed25519 key made with `ssh-keygen -t ed25519`, as git signs with
  `gpg.format=ssh`;
- `withConfigs`, applied like `git -c`, in memory, never written to
  `.git/config`;
- `withCredentials` or `withFetchOptions`, used by every network command of
  the `Git`. They go only to the origin of the remote each command talks to,
  stay in memory and are dropped on `close()`. Over SSH, `FetchOptions` takes
  a key with `sshKey(SshKey.fromFile(path))` and a host key check with
  `hostKeyCheck(...)`; by default the ssh-agent, `~/.ssh/id_ed25519` and
  `~/.ssh/id_ecdsa` are tried and host keys are checked against
  `~/.ssh/known_hosts`;
- `withCredentialHelper()`, which asks git's credential helpers for HTTPS
  credentials when none are set, as `git credential fill` does. `Git.local()`
  asks them by default, so a clone or an opened HTTPS repository pushes with
  the credentials git itself would use, and the helpers store or erase them
  as git's `approve` and `reject` do. Only the global, XDG, system and
  ProgramData config and `withConfigs` choose the helpers, never a
  repository's own config, so opening an untrusted checkout cannot run a
  command through `credential.helper`. git does not prompt on the terminal or
  run `askpass`, and Git Credential Manager is told never to interact; a
  helper's own UI, such as the macOS keychain's access dialog, may still
  appear.

A `GitBuilder` is reusable: each `open`, `init` or `clone` takes what is set at
that moment.

<!-- DocsExamplesIT#buildYourOwnGit -->
```java
GitBuilder builder = Git.builder()
    .withIdentity(Signature.now("Jane Doe", "jane@example.com"))
    .withSigner(Signer.ssh(sshKey()))
    .withConfigs(Map.of("core.autocrlf", "false"))
    .withCredentials("x-access-token", token);

try (Git git = builder.clone(privateUrl, directory);
    Config config = git.repo().config()) {
  CommitResult commit = git.commit().allowEmpty().signed().message("Signed").call();

  assertThat(git.repo().extractSignature(commit.id())).isPresent();
  assertThat(config.get("core.autocrlf")).contains("false");
}
```

Without an identity, a commit takes `user.name` and `user.email` as
`git commit` does; here they come from `withConfigs`. `signed()` without a
signer fails with `IllegalStateException`; `commit.gpgSign` is not read yet.

<!-- DocsExamplesIT#commitAsTheConfiguredUser -->
```java
GitBuilder jane = Git.builder().withConfigs(Map.of("user.name", "Jane Doe", "user.email", "jane@example.com"));

try (Git git = jane.clone(url, directory)) {
  Files.writeString(directory.resolve("README.md"), "# Hello\n");
  assertThat(git.status().call().untracked()).containsExactly("README.md");

  git.add("README.md");
  CommitResult commit = git.commit("Add README");

  try (Commit added = git.repo().findCommit(commit.id())) {
    assertThat(added.author().name()).isEqualTo("Jane Doe");
    assertThat(added.committer().email()).isEqualTo("jane@example.com");
  }
}
```

## Init and clone

`init(path)` makes an empty repository; `InitOptions` chooses the object
format, the initial branch and `--bare`.

<!-- DocsExamplesIT#initWithGit -->
```java
GitBuilder jane = Git.builder().withIdentity(Signature.now("Jane Doe", "jane@example.com"));

try (Git git = jane.init(directory, new InitOptions().objectFormat(format).initialBranch("main"))) {
  Files.writeString(directory.resolve("README.md"), "# Hello\n");
  git.addAll();
  CommitResult first = git.commit("Add README");

  assertThat(first.output()).startsWith("[main (root-commit) ");
}
```

`clone(url, directory)` clones; `CloneOptions` adds a `branch`, a `revision`
(a full or abbreviated commit id or a branch name, leaving HEAD detached), a
`depth`, `bare()` and `FetchOptions`, which the cloned `Git` keeps for its
later network commands.

<!-- DocsExamplesIT#cloneABranchShallowWithGit -->
```java
try (Git git = Git.local().clone(url, directory, new CloneOptions().branch("feature").depth(1))) {
  assertThat(git.currentBranch()).contains("refs/heads/feature");
  assertThat(git.isShallow()).isTrue();
}
```

<!-- DocsExamplesIT#cloneARevisionWithGit -->
```java
try (Git git = Git.local().clone(url, directory, new CloneOptions().revision(commitId).depth(1))) {
  assertThat(git.head().toString()).isEqualTo(commitId);
  assertThat(git.currentBranch()).isEmpty();
  assertThat(git.isShallow()).isTrue();
}
```

## Add and remove

`add(paths)` and `addAll()` stage files; `rm(paths)` removes them from the
index and the work tree, `rm().cached()` from the index only, and
`rm().recursive()`, git's `-r`, takes a directory. A file already deleted from
the work tree is removed from the index too.

<!-- DocsExamplesIT#addAndRemoveFilesWithGit -->
```java
try (Git git = Git.local().clone(url, directory)) {
  Files.writeString(directory.resolve("four"), "four\n");

  git.add("four");
  RmResult removed = git.rm("one");
  git.rm().cached().paths("two").call();

  assertThat(removed.removed()).containsExactly("one");
  assertThat(git.status().call().staged()).containsExactly("four", "one", "two");
  assertThat(directory.resolve("two")).exists();
}
```

## Commit

`commit("message")` commits the index at once; `commit()` is a builder for
`all()` (`-a`), `signed()` (`-S`), `signOff()` (`-s`), `amend()`,
`allowEmpty()` and `author(signature)`, run by `call()`. Like `git commit -m`,
it cleans up whitespace, refuses a commit that changes nothing, and writes the
reflog.

<!-- DocsExamplesIT#commitAllAndAmendWithGit -->
```java
GitBuilder jane = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com"));

try (Git git = jane.clone(url, directory)) {
  Oid parent = git.head();
  Files.writeString(directory.resolve("three"), "three, changed\n");
  git.commit().all().signOff().message("Change three").call();

  CommitResult amended = git.commit().amend().message("Change three, reworded").call();

  assertThat(amended.command()).isEqualTo("git commit --amend -m 'Change three, reworded'");
  try (Commit commit = git.repo().findCommit(amended.id())) {
    assertThat(commit.parentIds()).containsExactly(parent);
  }
}
```

## Status

`status().call()` splits the paths into `staged()`, `unstaged()`,
`untracked()` and `conflicted()`; its output is `git status --short --branch`.

<!-- DocsExamplesIT#readTheStatusWithGit -->
```java
try (Git git = Git.local().clone(url, directory)) {
  Files.writeString(directory.resolve("one"), "one, changed\n");
  Files.writeString(directory.resolve("new"), "new\n");

  StatusResult status = git.status().call();

  assertThat(status.unstaged()).containsExactly("one");
  assertThat(status.untracked()).containsExactly("new");
  assertThat(status.output()).isEqualTo("## main\n M one\n?? new");
}
```

## Log, show and diff

`log()` walks from HEAD, or `from(rev)`, newest first; `maxCount(n)`,
`firstParent()` and `paths(...)` narrow it, and its output is `git log
--oneline`. `show(rev)` gives the commit header and its patch against the
first parent; a tag shows the commit it names, without the tag's own header,
and a merge gets no combined diff. `diff()` compares the index with the working
tree; `cached()` compares HEAD with the index, and `against(rev)` compares that
commit instead.

<!-- DocsExamplesIT#readTheHistoryAndChangesWithGit -->
```java
try (Git git = Git.local().clone(url, directory)) {
  Files.writeString(directory.resolve("one"), "one, changed\n");

  LogResult log = git.log().maxCount(2).call();
  ShowResult head = git.show("HEAD");
  DiffResult diff = git.diff().call();

  assertThat(log.entries()).hasSize(2);
  assertThat(head.id()).isEqualTo(git.head());
  assertThat(diff.deltas()).extracting(delta -> delta.newFile().path()).containsExactly("one");
}
```

## Branches, tags, switching and undo

`branch()`, `tag()` and `checkout()` are builders: set them up, then `call()`.
They create unless `delete()` or `list()` says otherwise, and settings that
contradict each other, such as `list()` with a name, fail with `INVALID`.
A branch started from a remote-tracking branch tracks it, and `checkout(name)`
of a branch only a remote has creates one that tracks it, as `git switch`
does. Local changes in the way make a switch fail with `CONFLICT` unless
`force()`. `restore(paths...)` discards unstaged changes; `restore().staged()`
unstages. `reset()` is `--mixed` unless `soft()` or `hard()`.

<!-- DocsExamplesIT#branchTagSwitchAndUndoWithGit -->
```java
try (Git git = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com")).clone(url, directory)) {
  git.branch().name("topic").startPoint("HEAD~1").call();
  git.tag().name("v1").message("First release").call();
  CheckoutResult switched = git.checkout("topic");
  Files.writeString(directory.resolve("one"), "scratch\n");
  git.restore("one");
  git.reset().hard().target("main").call();

  assertThat(switched.output()).isEqualTo("Switched to branch 'topic'");
  assertThat(git.status().call().unstaged()).isEmpty();
  assertThat(git.currentBranch()).contains("refs/heads/topic");
  assertThat(git.head()).isEqualTo(git.show("v1").id());
}
```

## Merge, rebase, stash and remotes

`merge(rev)` fast-forwards when it can and commits a merge otherwise;
`rebase(upstream)`, `cherryPick(rev)` and `revert(rev)` replay commits.
A content conflict is an outcome, not an exception: the result says
`CONFLICTS`, lists the paths, and leaves the operation in progress for
`resume()` or `abort()`, as git does. `stash()` pushes unless `pop()`,
`apply()`, `drop()` or `list()` says otherwise, `remote()` lists unless told to
`add()`, `remove()`, `rename()` or `setUrl()`, and `mv(source, destination)`
moves a tracked file.

<!-- DocsExamplesIT#mergeStashAndAddARemoteWithGit -->
```java
try (Git git = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com")).clone(url, directory)) {
  git.checkout().create().name("topic").startPoint("HEAD~1").call();
  Files.writeString(directory.resolve("topic.txt"), "topic\n");
  git.add("topic.txt");
  git.commit("Add topic");
  git.checkout("main");
  Files.writeString(directory.resolve("one"), "scratch\n");

  StashResult stashed = git.stash().message("scratch").call();
  MergeResult merged = git.merge("topic");
  git.stash().pop().call();
  git.remote("upstream", "https://example.com/upstream.git");

  assertThat(stashed.output()).isEqualTo("Saved working directory and index state On main: scratch");
  assertThat(merged.outcome()).isEqualTo(MergeResult.Outcome.MERGED);
  assertThat(git.log().maxCount(1).call().entries().getFirst().summary()).isEqualTo("Merge branch 'topic'");
  assertThat(directory.resolve("one")).hasContent("scratch");
  assertThat(git.remote().call().remotes())
      .extracting(RemoteResult.Entry::name)
      .containsExactly("origin", "upstream");
}
```

## Push

`push()` runs at once and needs no arguments: as git's
`push.default=simple`, it pushes the current branch to the branch of the same
name it tracks, else to `origin` under its own name, with the credentials the
`Git` was built or cloned with. A detached HEAD fails with `INVALID`.

<!-- DocsExamplesIT#cloneCommitSignAndPush -->
```java
Path origin = directory.resolve("origin.git");
Path work = directory.resolve("work");
GitBuilder janeSigning = Git.local()
    .withIdentity(Signature.now("Jane Doe", "jane@example.com"))
    .withSigner(Signer.ssh(sshKey()));

try (Repository bare = new CloneBuilder().bare(true).clone(url, origin);
    Git git = janeSigning.clone(origin.toString(), work)) {
  Files.writeString(work.resolve("README.md"), "# Hello\n");

  git.addAll();
  CommitResult commit = git.commit().signed().signOff().message("Add README").call();
  PushResult push = git.push();

  assertThat(commit.toString()).startsWith("$ git commit -S -s -m 'Add README'\n[main ");
  assertThat(push.updates()).singleElement().extracting(PushUpdate::newId).isEqualTo(commit.id());
  assertThat(bare.extractSignature(commit.id())).isPresent();
}
```

`push(PushOptions)` takes a `remote`, `refspecs`, `force()` and
`FetchOptions` for this push only.

<!-- DocsExamplesIT#pushWithOptions -->
```java
Path origin = directory.resolve("origin.git");
GitBuilder jane = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com"));

try (Repository bare = new CloneBuilder().bare(true).clone(url, origin);
    Git git = jane.clone(origin.toString(), directory.resolve("work"))) {
  git.commit().allowEmpty().message("Release").call();

  PushResult pushed = git.push(new PushOptions().refspecs("main:release"));

  assertThat(pushed.command()).isEqualTo("git push origin main:release");
  assertThat(bare.referenceNameToId("refs/heads/release")).isEqualTo(git.head());
}
```

## Fetch and pull

`fetch()` fetches the remote the current branch tracks, else `origin`.
`pull()` fetches and fast-forwards; when the branches have diverged it merges
only if `pull.rebase` is false or `pull.ff` is set (any git boolean, such as
`no` or `off`), fails with `NOT_FAST_FORWARD` with `pull.ff=only`, and
otherwise fails with `INVALID`, as git does. Both run at once.

<!-- DocsExamplesIT#fetchAndPullWithGit -->
```java
Path origin = directory.resolve("origin.git");
new CloneBuilder().bare(true).clone(url, origin).close();
GitBuilder jane = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com"));

try (Git mine = jane.clone(origin.toString(), directory.resolve("mine"));
    Git theirs = jane.clone(origin.toString(), directory.resolve("theirs"))) {
  Oid pushed = theirs.commit().allowEmpty().message("From theirs").call().id();
  theirs.push();

  FetchResult fetched = mine.fetch();
  PullResult pulled = mine.pull();

  assertThat(fetched.updates()).extracting(FetchResult.Update::newId).containsExactly(pushed);
  assertThat(pulled.outcome()).isEqualTo(PullResult.Outcome.FAST_FORWARD);
  assertThat(mine.head()).isEqualTo(pushed);
}
```

## Submodules

`submoduleUpdate()` is `git submodule update --init`: it clones or fetches
each submodule and checks out the commit the parent records. To point a
submodule at another URL first, call `setUrl(url)` on it from `submodules()`:
like `git config submodule.<name>.url`, it writes the repository's own config,
initializing the submodule first if needed, and leaves `.gitmodules` alone.

<!-- DocsExamplesIT#updateSubmodulesWithGit -->
```java
try (Git git = Git.local().clone(superprojectUrl, directory)) {
  SubmoduleUpdateResult updated = git.submoduleUpdate();

  assertThat(updated.updates()).extracting(SubmoduleUpdateResult.Update::path).containsExactly("lib");
  for (Submodule submodule : git.submodules()) {
    assertThat(submodule.workTreeId()).isEqualTo(submodule.headId());
  }
}
```

## Results

Every command returns a `GitResult`. `command()` is the equivalent git command
line, quoted for a POSIX shell, and `output()` is broadly what git prints;
`toString()` is both, after `$ `. Neither ever holds a password, a token in a
URL, key material or a signature. Each result also has typed fields, such as
`CommitResult.id()`, `branch()` and `filesChanged()`, `PushResult.updates()`
and `StatusResult.staged()`.

<!-- DocsExamplesIT#printAResultAndReadItsFields -->
```java
try (Git git = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com")).clone(url, directory)) {
  Files.writeString(directory.resolve("README.md"), "# Hello\n");
  git.addAll();
  CommitResult commit = git.commit("Add README");

  System.out.println(commit);
  assertThat(commit).hasToString("$ git commit -m 'Add README'\n[main " + commit.id().toString().substring(0, 7)
      + "] Add README\n 1 file changed, 1 insertion(+)");
  assertThat(commit.branch()).isEqualTo("main");
  assertThat(commit.filesChanged()).isEqualTo(1);
}
```
