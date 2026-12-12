---
title: Examples
nav_order: 2.5
---

# Examples
{: .no_toc }

1. TOC
{:toc}

---

Each example is the body of a test in
[`DocsExamplesIT`](https://github.com/marvinformatics/libgit4j/blob/main/tests/src/test/java/com/marvinformatics/libgit4j/it/DocsExamplesIT.java),
run against SHA-1 and SHA-256 repositories served over HTTP, or, for the two
that change process-wide settings, in
[`ProcessWideExamplesIT`](https://github.com/marvinformatics/libgit4j/blob/main/tests/src/test/java/com/marvinformatics/libgit4j/it/ProcessWideExamplesIT.java),
which runs alone. `DocsExamplesTest` fails when a block here differs from its
test. The
assertions show what each call returns. In them:

- `url` is a repository with three commits on `main` (`one`, `two`, `three`)
  and a `feature` branch; `commitId` is the id of `two`;
- `privateUrl` is the same repository behind HTTP basic auth;
- `superprojectUrl` is a repository with one submodule, `lib`;
- `directory` and `home` are empty directories; `format` is the
  `ObjectFormat` the server uses.

Every handle (`Repository`, `Reference`, `GitObject`, `Commit`, `Remote`,
`Config`, `Index`, `TreeBuilder`) owns native memory: open it in
try-with-resources.

## Git commands

`Git.local()` and `Git.builder()` return a `GitBuilder`: the identity, signer
and `-c` settings git would run with. `Git.local()` starts from git as this
machine runs it, `GIT_AUTHOR_*` and `GIT_COMMITTER_*` included;
`Git.builder()` ignores those variables. Either can be overridden with
`withIdentity`, `withSigner`, `withConfigs`, `withCredentials` and
`withFetchOptions`. Its `open`, `init` and `clone` build a `Git` that owns the
repository and closes it; each call builds a new, independent one from what
is set at that moment.

A local command without arguments, such as `commit()`, is a builder that runs
on `call()`; `commit("message")` and `add("path")` run at once. The network
commands `push()`, `fetch()`, `pull()` and `submoduleUpdate()` need no
arguments and run at once, with the credentials and `FetchOptions` the `Git`
was built or cloned with. Each command returns a `GitResult` whose
`toString()` is the git command line and its output, without passwords,
tokens or signatures. Here the signer is an ed25519
key made with `ssh-keygen -t ed25519`, as git signs with `gpg.format=ssh`.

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

Without an identity, a commit takes `user.name` and `user.email` as
`git commit` does. `withConfigs` applies like `git -c`, in memory, never
written to `.git/config`. `signed()` without a signer fails with
`IllegalStateException`; `commit.gpgSign` is not read yet.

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

`CloneOptions` takes a `revision` (a full or abbreviated commit id or a branch
name, leaving HEAD detached), a `branch`, a `depth`, `bare()` and
`FetchOptions`, which the cloned `Git` keeps for its later network commands.
`Git` also runs `rm`, `fetch`, `pull`, `status` and
`submoduleUpdate()`, and tells `branch()`, `isShallow()` and `objectFormat()`.

<!-- DocsExamplesIT#cloneARevisionWithGit -->
```java
try (Git git = Git.local().clone(url, directory, new CloneOptions().revision(commitId).depth(1))) {
  assertThat(git.head().toString()).isEqualTo(commitId);
  assertThat(git.branch()).isEmpty();
  assertThat(git.isShallow()).isTrue();
}
```

## Going deeper: the Repository API

`git.repo()` is the `Repository` underneath, shaped like git2-rs: the index,
references, objects, remotes and every option libgit2 has. The `Git` owns it,
so never close it yourself. The sections below use it directly.

Like git, each `Git` command reads `.git/index` from disk first, so what
another process such as the git CLI staged is kept. Changes made through
`repo().index()` but not written with `write()` are dropped when the file
changed on disk.

### Init and open

<!-- DocsExamplesIT#initARepository -->
```java
try (Repository repository = Repository.init(directory)) {
  assertThat(repository.isBare()).isFalse();
  assertThat(repository.workTree()).contains(directory);
}
```

<!-- DocsExamplesIT#initABareSha256RepositoryOnItsOwnBranch -->
```java
InitOptions options =
    new InitOptions().bare(true).objectFormat(ObjectFormat.SHA256).initialBranch("trunk");

try (Repository repository = Repository.init(directory, options)) {
  assertThat(repository.isBare()).isTrue();
  assertThat(repository.objectFormat()).isEqualTo(ObjectFormat.SHA256);
  assertThat(Files.readString(repository.gitDir().resolve("HEAD")))
      .isEqualTo("ref: refs/heads/trunk\n");
}
```

<!-- DocsExamplesIT#openARepository -->
```java
Repository.init(directory).close();

try (Repository repository = Repository.open(directory)) {
  assertThat(repository.gitDir()).isEqualTo(directory.resolve(".git"));
}
```

### Clone

<!-- DocsExamplesIT#cloneARepository -->
```java
try (Repository repository = Repository.clone(url, directory);
    Reference head = repository.head();
    Commit commit = head.peelToCommit()) {
  assertThat(head.name()).isEqualTo("refs/heads/main");
  assertThat(commit.summary()).isEqualTo("three");
}
```

The object format is detected from the server; there is nothing to declare
for SHA-256.

<!-- DocsExamplesIT#cloneTheObjectFormatTheServerUses -->
```java
try (Repository repository = Repository.clone(url, directory)) {
  assertThat(repository.objectFormat()).isEqualTo(format);
}
```

<!-- DocsExamplesIT#cloneABranch -->
```java
try (Repository repository = new CloneBuilder().branch("feature").clone(url, directory);
    Reference head = repository.head()) {
  assertThat(head.name()).isEqualTo("refs/heads/feature");
}
```

A revision and a depth clone one commit, with HEAD detached at it.

<!-- DocsExamplesIT#cloneOneCommitShallow -->
```java
try (Repository repository =
        new CloneBuilder()
            .revision(commitId)
            .fetchOptions(new FetchOptions().depth(1))
            .clone(url, directory);
    GitObject head = repository.revParse("HEAD")) {
  assertThat(head.id()).hasToString(commitId);
  assertThat(repository.isShallow()).isTrue();
}
```

<!-- DocsExamplesIT#cloneBare -->
```java
try (Repository repository = new CloneBuilder().bare(true).clone(url, directory)) {
  assertThat(repository.isBare()).isTrue();
  assertThat(repository.workTree()).isEmpty();
}
```

### Credentials, retries, logging and timeouts

Credentials are sent only to the origin (scheme, host and port) of the URL
being cloned or fetched.

<!-- DocsExamplesIT#cloneWithCredentials -->
```java
FetchOptions options = new FetchOptions().credentials("x-access-token", token);

try (Repository repository =
    new CloneBuilder().fetchOptions(options).clone(privateUrl, directory)) {
  assertThat(repository.isShallow()).isFalse();
}
```

A `Retryer` retries a clone or fetch that failed with a transient network
error; see `GitException.isTransientNetworkFailure()`.

<!-- DocsExamplesIT#retryTransientNetworkFailures -->
```java
Retryer retryer = new Retryer.Default(3, Duration.ofSeconds(1), Duration.ofSeconds(30));
FetchOptions options = new FetchOptions().retryer(retryer);

try (Repository repository = new CloneBuilder().fetchOptions(options).clone(url, directory)) {
  assertThat(repository.isShallow()).isFalse();
}
```

By default operations are reported to `System.Logger`; a `Logger` subclass
sends them elsewhere.

<!-- DocsExamplesIT#logProgressToYourOwnLogger -->
```java
List<String> lines = new ArrayList<>();
Logger logger =
    new Logger() {
      @Override
      protected void log(Operation operation, String template, Object... args) {
        lines.add(template.formatted(args));
      }
    };

new CloneBuilder()
    .fetchOptions(new FetchOptions().logger(logger).logLevel(Logger.Level.BASIC))
    .clone(url, directory)
    .close();

assertThat(lines).anyMatch(line -> line.startsWith("HEAD is now at "));
```

Server timeouts are process-wide.

<!-- ProcessWideExamplesIT#setServerTimeouts -->
```java
Libgit4j.setServerConnectTimeout(Duration.ofSeconds(10));
Libgit4j.setServerTimeout(Duration.ofMinutes(2));

Repository.clone(url, directory).close();
```

### Revisions

<!-- DocsExamplesIT#resolveARevision -->
```java
try (Repository repository = Repository.clone(url, directory);
    GitObject parent = repository.revParse("HEAD~1");
    Commit commit = parent.peelToCommit()) {
  assertThat(parent.type()).isEqualTo(ObjectType.COMMIT);
  assertThat(parent.id()).isEqualTo(Oid.fromString(commitId));
  assertThat(commit.message()).isEqualTo("two\n");
}
```

`nameRev` is `git name-rev --name-only`: a name for a commit relative to the
references that reach it, tags first.

<!-- DocsExamplesIT#nameACommit -->
```java
try (Repository repository = Repository.clone(url, directory)) {
  Oid middle = Oid.fromString(commitId);
  assertThat(repository.nameRev(middle)).contains("main~1");

  repository.tagLightweight("v1", middle, false);
  assertThat(repository.nameRev(middle)).contains("tags/v1");
  assertThat(repository.nameRev(middle, new NameRevOptions().tags(true))).contains("v1");
}
```

A commit or tag peels to its `Tree`, which lists its entries with their file
modes, looks one up with `get` or `getPath`, and walks the trees below it.
`<revision>:<path>` names a file at a commit; peel it to a `Blob` to read it.

<!-- DocsExamplesIT#readFilesAtACommit -->
```java
try (Repository repository = Repository.clone(url, directory);
    GitObject parent = repository.revParse("HEAD~1");
    Tree tree = parent.peelToTree();
    GitObject file = repository.revParse("HEAD~1:two");
    Blob blob = file.peelToBlob()) {
  assertThat(tree.entries())
      .extracting(TreeEntry::name, TreeEntry::mode)
      .containsExactly(tuple("one", FileMode.BLOB), tuple("two", FileMode.BLOB));
  assertThat(new String(blob.content(), StandardCharsets.UTF_8)).isEqualTo("two\n");
}
```

### Config

<!-- DocsExamplesIT#readAndWriteConfig -->
```java
try (Repository repository = Repository.clone(url, directory);
    Config config = repository.config()) {
  assertThat(config.get("remote.origin.url")).contains(url);

  config.set("core.autocrlf", "false");

  assertThat(config.get("core.autocrlf")).contains("false");
}
```

<!-- DocsExamplesIT#readAConfigFile -->
```java
Path file = Files.writeString(directory.resolve("settings"), "[user]\n\tname = Ada\n");

try (Config config = Config.open(file)) {
  assertThat(config.get("user.name")).contains("Ada");
}
```

The config search path is process-wide, like the timeouts.

<!-- ProcessWideExamplesIT#ignoreTheSystemAndUserGitConfig -->
```java
Libgit4j.ignoreSystemConfig();
Libgit4j.setConfigSearchPath(ConfigLevel.GLOBAL, List.of(home));
Libgit4j.setConfigSearchPath(ConfigLevel.XDG, List.of());

assertThat(Libgit4j.configSearchPath(ConfigLevel.SYSTEM)).isEmpty();
```

### Fetch

<!-- DocsExamplesIT#addARemoteAndFetch -->
```java
try (Repository repository = Repository.init(directory, new InitOptions().objectFormat(format));
    Remote origin = repository.addRemote("origin", url)) {
  origin.fetch(new FetchOptions().tags(Tags.NONE));

  try (GitObject main = repository.revParse("refs/remotes/origin/main")) {
    assertThat(main.type()).isEqualTo(ObjectType.COMMIT);
  }
}
```

<!-- DocsExamplesIT#fetchOneCommitShallow -->
```java
try (Repository repository = Repository.init(directory, new InitOptions().objectFormat(format));
    Remote origin = repository.addRemote("origin", url)) {
  origin.fetch(List.of(commitId + ":refs/remotes/origin/pinned"), new FetchOptions().depth(1));

  assertThat(repository.isShallow()).isTrue();
}
```

`remotes()`, `remoteSetUrl`, `remoteSetPushUrl`, `remoteRename` and
`remoteDelete` are `git remote`; `prune(true)` is `git fetch --prune`.

<!-- DocsExamplesIT#manageRemotesAndFetchWithPrune -->
```java
try (Repository repository = Repository.init(directory, new InitOptions().objectFormat(format))) {
  repository.addRemote("origin", "https://example.com/old.git").close();
  repository.remoteSetUrl("origin", url);
  repository.addRemote("backup", url).close();
  repository.remoteDelete("backup");

  assertThat(repository.remotes()).containsExactly("origin");
  try (Remote origin = repository.findRemote("origin")) {
    origin.fetch(new FetchOptions().prune(true));
  }
}
```

### Pull

`git.pull()` pulls in one call. By hand with the `Repository` API, as in
git2-rs's `pull` example, fetch, then fast-forward or merge as `mergeAnalysis`
says. Here the clone is
first reset one commit behind, so the pull fast-forwards. A merge with
conflicts is not committed and stays in progress, as with `git pull`: resolve
the conflicts in the index, then commit with both parents and call
`stateCleanup()`.

<!-- DocsExamplesIT#pull -->
```java
try (Repository repository = Repository.clone(url, directory)) {
  try (GitObject behind = repository.revParse(commitId)) {
    repository.reset(behind, ResetType.HARD);
  }

  try (Remote origin = repository.findRemote("origin")) {
    origin.fetch();
  }
  try (Reference head = repository.head();
      AnnotatedCommit theirs = repository.annotatedCommitFromRevspec("refs/remotes/origin/main")) {
    MergeAnalysisResult analysis = repository.mergeAnalysis(List.of(theirs));
    if (analysis.analysis().contains(MergeAnalysis.FASTFORWARD)) {
      try (GitObject target = repository.revParse(theirs.id().toString())) {
        repository.checkoutTree(target);
      }
      head.setTarget(theirs.id(), "pull: Fast-forward").close();
    } else if (analysis.analysis().contains(MergeAnalysis.NORMAL)) {
      repository.merge(List.of(theirs), new MergeOptions(), new CheckoutOptions());
      try (Index index = repository.index()) {
        if (!index.hasConflicts()) {
          Signature me = Signature.now("Jane Doe", "jane@example.com");
          List<Oid> parents = List.of(head.target().orElseThrow(), theirs.id());
          repository.commit("HEAD", me, me, "Merge origin/main", index.writeTree(), parents);
          repository.stateCleanup();
        }
      }
    }
  }
}
assertThat(directory.resolve("three")).exists();
```

### Checkout

A custom refspec fetches any ref, such as a pull request's head, which can
then be checked out.

<!-- DocsExamplesIT#fetchACustomRefspecAndCheckItOut -->
```java
try (Repository repository = Repository.clone(url, directory);
    Remote origin = repository.findRemote("origin")) {
  origin.fetch(List.of("+refs/heads/feature:refs/remotes/origin/review"));

  try (GitObject review = repository.revParse("refs/remotes/origin/review")) {
    repository.checkoutTree(review);
    repository.setHeadDetached(review.id());
  }
}
assertThat(directory.resolve("feature")).exists();
```

<!-- DocsExamplesIT#checkOutACommitDetached -->
```java
try (Repository repository = Repository.clone(url, directory);
    GitObject commit = repository.revParse(commitId)) {
  repository.checkoutTree(commit);
  repository.setHeadDetached(commit.id());

  try (Reference head = repository.head()) {
    assertThat(head.name()).isEqualTo("HEAD");
  }
}
assertThat(directory.resolve("three")).doesNotExist();
```

### Commit, branch and tag

`Repository.commit` names its author and committer: it reads no `user.*`
config, runs no hooks and signs nothing, so the same files, signatures and
message give the same commit id. `"HEAD"` moves the branch HEAD names,
creating it on an unborn branch; `null` moves no reference.

<!-- DocsExamplesIT#stageAndCommit -->
```java
InitOptions options = new InitOptions().objectFormat(format).initialBranch("main");
Signature author = new Signature("Jane Doe", "jane@example.com", OffsetDateTime.parse("2026-01-02T03:04:05Z"));

try (Repository repository = Repository.init(directory, options);
    Index index = repository.index()) {
  Files.writeString(directory.resolve("README.md"), "# Hello\n");
  index.addAll();
  index.write();

  Oid commit = repository.commit("HEAD", author, author, "Add README", index.writeTree(), List.of());

  try (Reference head = repository.head()) {
    assertThat(head.name()).isEqualTo("refs/heads/main");
    assertThat(head.target()).contains(commit);
  }
}
```

`Commit.amend` is `git commit --amend`: a new commit with the same parents,
keeping whatever is passed as `null`. Pass the committer, since a `null` one
keeps the old committer and time.

<!-- DocsExamplesIT#amendACommit -->
```java
Signature committer = new Signature("Jane Doe", "jane@example.com", OffsetDateTime.parse("2026-01-02T03:04:05Z"));

try (Repository repository = Repository.clone(url, directory);
    Index index = repository.index();
    Reference head = repository.head();
    Commit tip = head.peelToCommit()) {
  Files.writeString(directory.resolve("three"), "three, fixed\n");
  index.addPath("three");
  index.write();

  Oid amended = tip.amend("HEAD", null, committer, "three, fixed\n", index.writeTree());

  try (Commit commit = repository.findCommit(amended)) {
    assertThat(commit.parentIds()).isEqualTo(tip.parentIds());
    assertThat(commit.author()).isEqualTo(tip.author());
    assertThat(commit.summary()).isEqualTo("three, fixed");
  }
}
```

Signing is the caller's: libgit4j holds no keys. `commitCreateBuffer` returns
the commit object `commit` would write; sign it with your tool (`sshSign` here
runs `ssh-keygen -Y sign -n git` with an ed25519 key). `commitSigned` writes the
commit with the signature in git's header, `gpgsig`, or `gpgsig-sha256` in a
SHA-256 repository, and moves no reference. `extractSignature` returns the
signature and the bytes it signs, for your tool to verify.

<!-- DocsExamplesIT#signACommit -->
```java
Signature author = Signature.now("Jane Doe", "jane@example.com");

try (Repository repository = Repository.clone(url, directory);
    Reference head = repository.head();
    Commit tip = head.peelToCommit()) {
  String content = repository.commitCreateBuffer(author, author, "Signed\n", tip.treeId(), List.of(tip.id()));
  Oid signed = repository.commitSigned(content, sshSign(content));

  CommitSignature signature = repository.extractSignature(signed).orElseThrow();
  assertThat(signature.signedData()).isEqualTo(content.getBytes(StandardCharsets.UTF_8));
  assertThat(sshVerifies(signature)).isTrue();
}
```

`Index.entries()` is `git ls-files --stage`; `add(IndexEntry)` stages an id
directly, like `git update-index --cacheinfo`, and `remove(path, stage)` drops
one stage.

<!-- DocsExamplesIT#readAndChangeIndexEntries -->
```java
try (Repository repository = Repository.clone(url, directory);
    Index index = repository.index()) {
  assertThat(index.entries()).extracting(IndexEntry::path).containsExactly("one", "three", "two");
  IndexEntry three = index.entry("three").orElseThrow();

  index.add(new IndexEntry("copy-of-three", three.id(), FileMode.BLOB_EXECUTABLE));
  index.remove("one", 0);
  index.write();

  assertThat(index.entry("copy-of-three").map(IndexEntry::id)).contains(three.id());
  assertThat(index.entryCount()).isEqualTo(3);
}
```

<!-- DocsExamplesIT#createABranchAndTags -->
```java
Signature tagger = Signature.now("Jane Doe", "jane@example.com");

try (Repository repository = Repository.clone(url, directory);
    GitObject tip = repository.revParse("HEAD");
    Reference branch = repository.branch("release", tip.id(), false)) {
  repository.tagLightweight("latest", tip.id(), true);
  Oid tag = repository.tag("release-1.0", tip.id(), tagger, "Release 1.0\n", false);

  assertThat(branch.name()).isEqualTo("refs/heads/release");
  try (GitObject annotated = repository.revParse("release-1.0")) {
    assertThat(annotated.id()).isEqualTo(tag);
    assertThat(annotated.type()).isEqualTo(ObjectType.TAG);
  }
}
```

A `TreeBuilder` writes a tree from blobs without an index or a work tree, as
in a bare repository. It also writes entries the index refuses, such as a
symlink named `.gitmodules`.

<!-- DocsExamplesIT#commitATreeWithoutAWorkTree -->
```java
Signature author = Signature.now("Jane Doe", "jane@example.com");

try (Repository repository = Repository.init(directory, new InitOptions().bare(true).objectFormat(format));
    TreeBuilder tree = repository.treeBuilder()) {
  Oid readme = repository.blob("# Hello\n".getBytes(StandardCharsets.UTF_8));
  tree.insert("README.md", readme, FileMode.BLOB);

  Oid commit = repository.commit("HEAD", author, author, "Add README", tree.write(), List.of());

  try (Reference head = repository.head()) {
    assertThat(head.target()).contains(commit);
  }
}
```

### Status and history

`Repository.statuses` lists what `git status --porcelain --untracked-files=all`
lists, one `StatusEntry` per path; `StatusOptions` adds ignored files, rename
detection or pathspecs.

<!-- DocsExamplesIT#readTheStatus -->
```java
try (Repository repository = Repository.clone(url, directory)) {
  Files.writeString(directory.resolve("notes.txt"), "draft\n");

  assertThat(repository.statuses()).containsExactly(new StatusEntry("notes.txt", null, Set.of(Status.WORKTREE_NEW)));
  assertThat(repository.statusFile("notes.txt")).containsExactly(Status.WORKTREE_NEW);
}
```

A `Revwalk` is `git rev-list`: push the commits to start from, hide the ones
to leave out, pick a `Sort`, then iterate the ids.

<!-- DocsExamplesIT#walkTheHistory -->
```java
List<String> log = new ArrayList<>();

try (Repository repository = Repository.clone(url, directory);
    Revwalk walk = repository.revwalk().pushHead().sorting(EnumSet.of(Sort.TOPOLOGICAL))) {
  for (Oid id : walk) {
    try (Commit commit = repository.findCommit(id)) {
      log.add(commit.summary() + " by " + commit.author().name() + ", " + commit.parentIds().size() + " parent(s)");
    }
  }
}

assertThat(log).containsExactly("three by libgit4j, 1 parent(s)", "two by libgit4j, 1 parent(s)", "one by libgit4j, 0 parent(s)");
```

`Revwalk.paths` is `git log -- <path>`: only the commits that change one of
the paths, with git's history simplification.

<!-- DocsExamplesIT#logThePathsACommitChanged -->
```java
List<String> log = new ArrayList<>();

try (Repository repository = Repository.clone(url, directory);
    Revwalk walk = repository.revwalk().pushHead().paths(List.of("two"))) {
  for (Oid id : walk) {
    try (Commit commit = repository.findCommit(id)) {
      log.add(commit.summary());
    }
  }
}

assertThat(log).containsExactly("two");
```

`git show` is a commit's fields and its diff to the first parent; `shortId()`
is `git rev-parse --short`, and `rawHeader()`, `messageRaw()` and
`headerField(name)` read the commit as `git cat-file commit` prints it.

<!-- DocsExamplesIT#showACommit -->
```java
try (Repository repository = Repository.clone(url, directory);
    GitObject head = repository.revParse("HEAD");
    Commit commit = head.peelToCommit();
    Commit parent = commit.parent(0);
    Diff diff = repository.diffTreeToTree(parent.treeId(), commit.treeId(), new DiffOptions())) {
  String shown =
      "commit " + head.shortId() + "\nAuthor: " + commit.author().name() + "\n\n    " + commit.summary()
          + "\n\n" + diff.toText(DiffFormat.PATCH);

  assertThat(shown).startsWith("commit " + commit.id().abbrev(7) + "\nAuthor: libgit4j\n\n    three\n");
  assertThat(shown).contains("+three\n");
  assertThat(commit.body()).isEmpty();
  assertThat(commit.rawHeader()).startsWith("tree " + commit.treeId() + "\n");
}
```

Git stores only parents, so finding a commit's children means walking every
reference, as `git rev-list --all --children` does.

<!-- DocsExamplesIT#findTheChildrenOfACommit -->
```java
Oid two = Oid.fromString(commitId);
List<Oid> children = new ArrayList<>();

try (Repository repository = Repository.clone(url, directory);
    Revwalk everyReference = repository.revwalk().pushGlob("*")) {
  for (Oid id : everyReference) {
    try (Commit commit = repository.findCommit(id)) {
      if (commit.parentIds().contains(two)) {
        children.add(id);
      }
    }
  }
}

assertThat(children).hasSize(2);
```

`git tag --merged main` keeps the tags whose commit `main` reaches.

<!-- DocsExamplesIT#listTheTagsABranchReaches -->
```java
List<String> reachable = new ArrayList<>();

try (Repository repository = Repository.clone(url, directory);
    GitObject main = repository.revParse("refs/remotes/origin/main");
    GitObject feature = repository.revParse("refs/remotes/origin/feature")) {
  repository.tagLightweight("v2", Oid.fromString(commitId), false);
  repository.tagLightweight("feature-1", feature.id(), false);

  for (String tag : repository.tagNames(null)) {
    try (GitObject tagged = repository.revParse("refs/tags/" + tag + "^{commit}")) {
      if (repository.graphReachableFromAny(tagged.id(), List.of(main.id()))) {
        reachable.add(tag);
      }
    }
  }
}

assertThat(reachable).containsExactly("v2");
```

`repository.commitGraphWriter()` writes `objects/info/commit-graph`, like
`git commit-graph write --reachable` when given a walk of every reference.
libgit2 marks every commit-graph it writes as SHA-1, so a SHA-256 repository
fails with `NOT_SUPPORTED`; `CommitGraphIT` checks the file with
`git commit-graph verify`.

<!-- DocsExamplesIT#writeACommitGraph -->
```java
try (Repository repository = Repository.clone(url, directory)) {
  if (repository.objectFormat() == ObjectFormat.SHA256) {
    assertThatThrownBy(repository::commitGraphWriter)
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
  } else {
    try (CommitGraphWriter writer = repository.commitGraphWriter();
        Revwalk walk = repository.revwalk().pushGlob("*")) {
      writer.addRevwalk(walk).write();
    }
    assertThat(repository.gitDir().resolve("objects/info/commit-graph")).isRegularFile();
  }
}
```

A `Diff` compares two trees, a tree and the index, or the index and the work
tree. `findSimilar()` pairs renames as `git diff` does; `toText` prints it in
any of `git diff`'s formats.

<!-- DocsExamplesIT#diffTwoCommits -->
```java
try (Repository repository = Repository.clone(url, directory);
    GitObject head = repository.revParse("HEAD");
    Commit newer = head.peelToCommit();
    Commit older = repository.findCommit(newer.parentIds().getFirst());
    Diff diff = repository.diffTreeToTree(older.treeId(), newer.treeId(), new DiffOptions()).findSimilar()) {
  assertThat(diff.toText(DiffFormat.NAME_STATUS)).isEqualTo("A\tthree\n");
  assertThat(diff.stats()).isEqualTo(new DiffStats(1, 1, 0));
  assertThat(diff.toText(DiffFormat.PATCH)).contains("+three\n");
}
```

A `Patch` is one file of a diff, read hunk by hunk and line by line, like
JGit's `FileHeader` and `EditList`.

<!-- DocsExamplesIT#readADiffHunkByHunkAndLineByLine -->
```java
try (Repository repository = Repository.clone(url, directory);
    GitObject head = repository.revParse("HEAD");
    Commit newer = head.peelToCommit();
    Commit older = repository.findCommit(newer.parentIds().getFirst());
    Diff diff = repository.diffTreeToTree(older.treeId(), newer.treeId(), new DiffOptions());
    Patch patch = Patch.fromDiff(diff, 0).orElseThrow()) {
  assertThat(patch.delta().newFile().path()).isEqualTo("three");
  assertThat(patch.hunk(0).header()).isEqualTo("@@ -0,0 +1 @@\n");
  DiffLine line = patch.lineInHunk(0, 0);
  assertThat(line.type()).isEqualTo(DiffLineType.ADDITION);
  assertThat(line.newLineNumber()).isEqualTo(1);
  assertThat(line.content()).isEqualTo("three\n");
}
```

`Patch.fromBuffers` diffs two contents without a repository, and
`Patch.fromBlobs` and `Patch.fromBlobAndBuffer` diff blobs.

<!-- DocsExamplesIT#diffTwoBuffers -->
```java
byte[] before = "one\ntwo\n".getBytes(StandardCharsets.UTF_8);
byte[] after = "one\n2\n".getBytes(StandardCharsets.UTF_8);

try (Patch patch = Patch.fromBuffers(before, "file.txt", after, "file.txt", new DiffOptions())) {
  List<String> lines = new ArrayList<>();
  for (int i = 0; i < patch.lineCountInHunk(0); i++) {
    DiffLine line = patch.lineInHunk(0, i);
    lines.add(line.type().origin() + line.content());
  }
  assertThat(lines).containsExactly(" one\n", "-two\n", "+2\n");
  assertThat(patch.lineStats()).isEqualTo(new DiffLineStats(1, 1, 1));
}
```

`archive` is `git archive`: a tar, tar.gz or zip of a commit or tree, written to
any `OutputStream`.

<!-- DocsExamplesIT#archiveACommit -->
```java
ByteArrayOutputStream zip = new ByteArrayOutputStream();

try (Repository repository = Repository.clone(url, directory);
    GitObject head = repository.revParse("HEAD")) {
  repository.archive(head, zip, new ArchiveOptions().format(ArchiveFormat.ZIP).prefix("project/"));
}

List<String> names = new ArrayList<>();
try (ZipInputStream entries = new ZipInputStream(new ByteArrayInputStream(zip.toByteArray()))) {
  for (ZipEntry entry = entries.getNextEntry(); entry != null; entry = entries.getNextEntry()) {
    names.add(entry.getName());
  }
}
assertThat(names).containsExactly("project/", "project/one", "project/three", "project/two");
```

`Repository.diffFromBuffer` reads a patch as `git diff` or `git format-patch`
writes it, and `apply` is `git apply`: `WORK_TREE`, `INDEX` (`--cached`) or
`BOTH` (`--index`). Nothing changes unless every hunk applies.

<!-- DocsExamplesIT#applyAPatch -->
```java
byte[] patch =
    """
    diff --git a/two b/two
    --- a/two
    +++ b/two
    @@ -1 +1 @@
    -two
    +2
    """
        .getBytes(StandardCharsets.UTF_8);

try (Repository repository = Repository.clone(url, directory);
    Diff diff = repository.diffFromBuffer(patch)) {
  repository.apply(diff, ApplyLocation.BOTH);

  assertThat(Files.readString(directory.resolve("two"))).isEqualTo("2\n");
  assertThat(repository.statusFile("two")).containsExactly(Status.INDEX_MODIFIED);
}
```

A rebase steps through the commits like `git rebase -i`: `commit` with a
message rewords one, and `squash` folds a commit into the one before it, here
with git's default message. Reordering and dropping commits aren't possible:
libgit2 replays them in their original order.

<!-- DocsExamplesIT#squashTheLastTwoCommits -->
```java
Signature committer = Signature.now("Jane Doe", "jane@example.com");

try (Repository repository = Repository.clone(url, directory);
    AnnotatedCommit upstream = repository.annotatedCommitFromRevspec("HEAD~2");
    Rebase rebase = repository.rebase(null, upstream, null)) {
  rebase.next();
  rebase.commit(null, committer, "two, reworded\n");
  rebase.next();
  Oid squashed = rebase.squash(committer, null);
  rebase.finish(null);

  try (Commit commit = repository.findCommit(squashed);
      GitObject head = repository.revParse("HEAD")) {
    assertThat(commit.message()).isEqualTo("two, reworded\n\nthree\n");
    assertThat(head.id()).isEqualTo(squashed);
  }
}
```

### Push

A push destination is a full reference name. Until a libgit2 release sends
git's `object-format` capability on push
([libgit2#7568](https://github.com/libgit2/libgit2/pull/7568)), a SHA-256
repository pushes only to a local path or a `file://` URL, and libgit4j fails
any other push with `NOT_SUPPORTED` before connecting.

<!-- DocsExamplesIT#forcePushToALocalBareRepository -->
```java
Path origin = directory.resolve("origin.git");

try (Repository bare = Repository.init(origin, new InitOptions().bare(true).objectFormat(format));
    Repository repository = Repository.clone(url, directory.resolve("work"));
    Remote remote = repository.remoteAnonymous(origin.toString())) {
  remote.push(List.of("+refs/heads/main:refs/heads/main"));

  try (GitObject pushed = bare.revParse("main");
      GitObject local = repository.revParse("main")) {
    assertThat(pushed.id()).isEqualTo(local.id());
  }
}
```

A push negotiation runs once the push knows which references it updates and
before it sends anything, like git's `pre-push` hook. Throwing from it aborts
the push.

<!-- DocsExamplesIT#runWorkBeforeAPushSendsItsReferences -->
```java
Path origin = directory.resolve("origin.git");
List<PushUpdate> updates = new ArrayList<>();

try (Repository bare = Repository.init(origin, new InitOptions().bare(true).objectFormat(format));
    Repository repository = Repository.clone(url, directory.resolve("work"));
    Remote remote = repository.remoteAnonymous(origin.toString());
    GitObject main = repository.revParse("main")) {
  remote.push(
      List.of("refs/heads/main:refs/heads/main"),
      new FetchOptions().pushNegotiation(updates::addAll));

  assertThat(updates)
      .singleElement()
      .satisfies(
          update -> {
            assertThat(update.destinationRefname()).isEqualTo("refs/heads/main");
            assertThat(update.oldId().isZero()).isTrue();
            assertThat(update.newId()).isEqualTo(main.id());
          });
}
```

### Filters

A filter is git's `filter.<name>.clean` and `smudge` written in Java. It runs,
in every repository of the process, on the files whose gitattributes say
`filter=<name>`, until its registration is closed. libgit2 never runs the
commands of `filter.<name>.*` config.

<!-- DocsExamplesIT#filterFilesOnAddAndCheckout -->
```java
Filter shout =
    new Filter() {
      @Override
      public void clean(FilterSource source, InputStream input, OutputStream output)
          throws IOException {
        output.write(new String(input.readAllBytes(), UTF_8).toLowerCase(ROOT).getBytes(UTF_8));
      }

      @Override
      public void smudge(FilterSource source, InputStream input, OutputStream output)
          throws IOException {
        output.write(new String(input.readAllBytes(), UTF_8).toUpperCase(ROOT).getBytes(UTF_8));
      }
    };
Files.writeString(directory.resolve(".gitattributes"), "*.txt filter=shout\n");
Files.writeString(directory.resolve("a.txt"), "Hello\n");

try (FilterRegistration registration = Libgit4j.registerFilter("shout", shout);
    Repository repository = Repository.init(directory, new InitOptions().objectFormat(format));
    Index index = repository.index()) {
  index.addPath("a.txt");
  index.write();
  Files.delete(directory.resolve("a.txt"));
  repository.checkoutIndex(index, new CheckoutOptions().force(true));

  assertThat(Files.readString(directory.resolve("a.txt"))).isEqualTo("HELLO\n");
}
```

### Submodules

<!-- DocsExamplesIT#updateSubmodules -->
```java
try (Repository superproject = Repository.clone(superprojectUrl, directory)) {
  for (Submodule submodule : superproject.submodules()) {
    submodule.update();

    assertThat(submodule.workTreeId()).isEqualTo(submodule.headId());
  }
}
```

<!-- DocsExamplesIT#updateASubmoduleShallow -->
```java
try (Repository superproject = Repository.clone(superprojectUrl, directory)) {
  Submodule lib = superproject.submodules().getFirst();

  lib.update(new FetchOptions().depth(1));

  try (Repository submodule = Repository.open(directory.resolve(lib.path()))) {
    assertThat(submodule.isShallow()).isTrue();
  }
}
```

Like git since 2.38.1, a submodule from a local path or a `file://` URL needs
an opt-in.

<!-- DocsExamplesIT#allowASubmoduleFromALocalPath -->
```java
try (Repository superproject = Repository.clone(superprojectUrl, directory);
    Config config = superproject.config()) {
  config.set("submodule.lib.url", localSubmodule.toString());
  Submodule lib = superproject.submodules().getFirst();

  lib.update(new FetchOptions().allowFileProtocol(true));

  assertThat(lib.workTreeId()).isEqualTo(lib.headId());
}
```

`addSubmodule` clones the submodule and stages it with `.gitmodules`, like
`git submodule add`; a commit records it. The same opt-in applies to a local
URL.

<!-- DocsExamplesIT#addASubmoduleAndCommitIt -->
```java
try (Repository superproject = Repository.init(directory, new InitOptions().objectFormat(format));
    Index index = superproject.index()) {
  Submodule lib = superproject.addSubmodule(url, "lib");
  Signature author = Signature.now("Jane Doe", "jane@example.com");

  superproject.commit("HEAD", author, author, "Add lib", index.writeTree(), List.of());

  assertThat(lib.headId()).isEqualTo(lib.workTreeId());
}
```

`sync()` copies a changed `.gitmodules` URL into the config, and `deinit` empties
the working tree and unregisters the submodule, like `git submodule sync` and
`git submodule deinit`. The git directory stays in `.git/modules`, so the next
update checks out again without cloning.

<!-- DocsExamplesIT#syncAndDeinitASubmodule -->
```java
try (Repository superproject = Repository.clone(superprojectUrl, directory)) {
  Submodule lib = superproject.submodules().getFirst();
  lib.update();
  lib.sync();

  lib.deinit(false);
  assertThat(lib.workTreeId()).isEmpty();
  assertThat(directory.resolve(lib.path())).isEmptyDirectory();

  lib.update();
  assertThat(lib.workTreeId()).isEqualTo(lib.headId());
}
```

### Pack references and objects

`packRefs()` is `git pack-refs --all`. A `PackBuilder` writes the objects it is
given into one pack, like `git repack -a`; libgit2 cannot delete loose objects
or old packs, so there is no `gc`.

<!-- DocsExamplesIT#packReferencesAndObjects -->
```java
try (Repository repository = Repository.clone(url, directory);
    PackBuilder pack = repository.packBuilder();
    Revwalk everyReference = repository.revwalk().pushGlob("*")) {
  repository.packRefs();
  pack.insertWalk(everyReference).write();

  assertThat(directory.resolve(".git/refs/remotes/origin/main")).doesNotExist();
  assertThat(directory.resolve(".git/objects/pack/pack-" + pack.name().orElseThrow() + ".pack")).exists();
  assertThat(pack.written()).isEqualTo(pack.objectCount());
}
```

### Errors and version

Every failure is an unchecked `GitException` with an `ErrorCode`.

<!-- DocsExamplesIT#handleErrors -->
```java
Path missing = directory.resolve("missing");

assertThatThrownBy(() -> Repository.open(missing))
    .isInstanceOfSatisfying(
        GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
```

<!-- DocsExamplesIT#readTheLibgit2Version -->
```java
Libgit4j.Version version = Libgit4j.version();

assertThat(version.major()).isGreaterThanOrEqualTo(2);
```
