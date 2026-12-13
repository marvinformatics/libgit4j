---
title: Coming from JGit
nav_order: 2.6
---

# Coming from JGit
{: .no_toc }

1. TOC
{:toc}

---

libgit4j is not a drop-in replacement for JGit: its API follows git2-rs and the
git command line, and it covers what a clone-and-checkout consumer needs. This
page maps the JGit calls for the tasks it covers. JGit's porcelain (`Git`
and its commands) maps to libgit4j's `Git`, with tested examples on the
[Examples]({{ site.baseurl }}{% link examples.md %}) page. JGit's lower-level
API (`Repository`, `RevWalk`, `DirCache`, `ObjectInserter`) maps to
`git.repo()`, on the
[Going deeper]({{ site.baseurl }}{% link advanced.md %}) page.

## Mapping

| Task | JGit | libgit4j |
|------|------|----------|
| Init | `Git.init().setDirectory(dir).call()` | `Repository.init(path)` |
| Init bare, SHA-256, initial branch | `Git.init().setBare(true).setInitialBranch("trunk")` | `Repository.init(path, new InitOptions().bare(true).objectFormat(ObjectFormat.SHA256).initialBranch("trunk"))` |
| Porcelain commands | `Git.open(dir)`, then `git.add()`, `commit()`, `push()`, ... with `call()` | `Git.local().open(path)`, then `git.addAll()`, `git.commit().message(m).call()` or `git.commit(m)`, `git.push()`; each returns a result that prints as the git command ([example]({{ site.baseurl }}{% link examples.md %}#set-up-a-git)) |
| Open | `Git.open(dir)`, `new FileRepositoryBuilder().setGitDir(...).build()` | `Git.local().open(path)`, or `Repository.open(path)` |
| Clone | `Git.cloneRepository().setURI(url).setDirectory(dir).call()` | `Git.local().clone(url, dir)`, or `Repository.clone(url, path)` |
| Clone a branch | `.setBranch("feature")` | `new CloneBuilder().branch("feature")` |
| Clone one commit | `.setDepth(1)`, then check out the commit | `new CloneBuilder().revision(id).fetchOptions(new FetchOptions().depth(1))` |
| Clone bare | `.setBare(true)` | `new CloneBuilder().bare(true)` |
| Clone SHA-256 | not supported | nothing to set; detected from the server |
| Credentials | `.setCredentialsProvider(new UsernamePasswordCredentialsProvider(user, password))` | `Git.local().withCredentials(user, password)`, or `new FetchOptions().credentials(user, password)` |
| Credentials git's helpers hold | not supported; a `CredentialsProvider` of your own | `Git.local()` asks them over HTTPS when no credentials are given, as `git credential fill` does; `Git.builder().withCredentialHelper()` opts in ([example]({{ site.baseurl }}{% link examples.md %}#set-up-a-git)) |
| SSH key | `.setTransportConfigCallback(...)` with an `SshSessionFactory` | `new FetchOptions().sshKey(SshKey.fromFile(path).passphrase(p))`; by default the ssh-agent, `~/.ssh/id_ed25519` and `~/.ssh/id_ecdsa` |
| SSH host key check | `ServerKeyDatabase` of the `SshSessionFactory` | `new FetchOptions().hostKeyCheck(hostKey -> ...)`; by default `~/.ssh/known_hosts` |
| Progress | `.setProgressMonitor(monitor)` | `new FetchOptions().logger(logger)` |
| Timeouts | `.setTimeout(seconds)` per command | `Libgit4j.setServerConnectTimeout(...)`, `Libgit4j.setServerTimeout(...)`, process-wide |
| Retries | none | `new FetchOptions().retryer(new Retryer.Default(...))` |
| Resolve a revision | `repository.resolve("HEAD~1")`, `null` if missing | `repository.revParse("HEAD~1")`, `NOT_FOUND` if missing |
| Read a commit | `repository.parseCommit(id).getFullMessage()`, `getShortMessage()` | `repository.findCommit(id).message()`, `summary()` |
| Author, committer, parents | `commit.getAuthorIdent()`, `getCommitterIdent()`, `getParents()` | `commit.author()`, `committer()`, `parentIds()` |
| List a commit's or tag's files | `TreeWalk` over `commit.getTree()` | `try (Tree tree = commit.tree())`, or `object.peelToTree()` for a tag, then `tree.entries()` |
| Walk a tree | `TreeWalk` with `setRecursive(true)` | `tree.walk(TreeWalkMode.PRE_ORDER, (root, entry) -> TreeWalkResult.OK)` |
| File modes | `treeWalk.getFileMode()` | `entry.mode()`, such as `FileMode.BLOB_EXECUTABLE` or `FileMode.LINK` |
| A path in a tree | `TreeWalk.forPath(repository, path, tree)` | `tree.getPath("src/main.c")`, `NOT_FOUND` if missing |
| A file's contents at a commit | `TreeWalk.forPath(...)`, then `repository.open(walk.getObjectId(0)).getBytes()` | `try (GitObject file = repository.revParse("HEAD:src/main.c"); Blob blob = file.peelToBlob())`, then `blob.content()`; or `repository.findBlob(entry.id())` ([example]({{ site.baseurl }}{% link advanced.md %}#revisions)) |
| An object's size and type | `reader.getObjectSize(id, OBJ_ANY)`, `reader.open(id).getType()` | `try (Odb odb = repository.odb())`, then `odb.readHeader(id)`, an `ObjectHeader(size, type)` |
| Log | `git.log().add(id).not(other).call()` | `git.log().from(rev).maxCount(n).call().entries()`, or `repository.revwalk().push(id).hide(other)`, then iterate |
| Log of paths | `git.log().addPath("src").call()` | `repository.revwalk().pushHead().paths(List.of("src"))`, with git's history simplification ([example]({{ site.baseurl }}{% link advanced.md %}#status-and-history)) |
| Status | `git.status().call().getModified()`, `getUntracked()`, ... | `repository.statuses()`, a `Set<Status>` per path |
| Describe a commit | `git.describe().setTarget(id).setTags(true).call()` | `repository.describe(id, new DescribeOptions().tags(true))` |
| Name a commit | `git.nameRev().add(id).addPrefix("refs/tags/").call().get(id)` | `repository.nameRev(id, new NameRevOptions().tags(true))`, an `Optional` |
| Archive | `ArchiveCommand.registerFormat("zip", new ZipFormat())`, then `git.archive().setTree(id).setFormat("zip").setOutputStream(out).call()` | `repository.archive(treeish, out, new ArchiveOptions().format(ArchiveFormat.ZIP))`, no format to register |
| Notes | `git.notesAdd().setObjectId(commit).setMessage(m).call()`, `notesShow()`, `notesList()`, `notesRemove()` | `repository.note(null, author, committer, id, m, false)`, `findNote`, `notes`, `noteDelete` |
| Diff two commits | `git.diff().setOldTree(oldIter).setNewTree(newIter).call()`, `DiffFormatter` | `repository.diffTreeToTree(old.treeId(), new.treeId(), options).deltas()`, `toText(DiffFormat.PATCH)` |
| Diff the work tree | `git.diff().call()`, `.setCached(true)` | `git.diff().call()`, `git.diff().cached().call()`, or `repository.diffIndexToWorkTree(options)`, `diffTreeToIndex(tree, options)` |
| Renames in a diff | `RenameDetector` | `diff.findSimilar()` |
| Diff hunks and lines | `DiffFormatter.toFileHeader(entry).toEditList()`, `Edit` | `Patch.fromDiff(diff, i)`, then `hunk(h)` and `lineInHunk(h, l)` |
| Diff two blobs or buffers | `DiffFormatter` with `RawText`, `DiffAlgorithm.diff(comparator, a, b)` | `Patch.fromBlobs(old, path, new, path, options)`, `Patch.fromBlobAndBuffer(...)`, `Patch.fromBuffers(...)` |
| Blame | `git.blame().setFilePath(path).call()`, `getSourceCommit(line)` | `repository.blameFile(path).hunkByLine(line)` |
| Is a path ignored | `git.status().call().getIgnoredNotInIndex()` | `repository.statusShouldIgnore(path)` |
| HEAD | `repository.exactRef("HEAD")`, `repository.getFullBranch()` | `repository.head().name()` |
| Read config | `repository.getConfig().getString("remote", "origin", "url")` | `repository.config().get("remote.origin.url")` |
| Write config | `config.setString(...)`, then `config.save()` | `config.set("core.autocrlf", "false")`, written at once |
| Read a config file | `new FileBasedConfig(file, FS.DETECTED)`, then `load()` | `Config.open(path)` |
| Ignore the user's config | a custom `SystemReader` | `Libgit4j.ignoreSystemConfig()`, `Libgit4j.setConfigSearchPath(...)`, and `Libgit4j.setHomeDirectory(path)` for `~` and `~/.ssh` |
| Add a remote | `git.remoteAdd().setName("origin").setUri(new URIish(url)).call()` | `git.remote("origin", url)`, or `repository.addRemote("origin", url)` |
| Look up a remote | `new RemoteConfig(config, "origin")` | `repository.findRemote("origin")` |
| Fetch | `git.fetch().setRemote("origin").call()` | `remote.fetch()`, or `git.fetch()` for the current branch's remote |
| Fetch refspecs, no tags | `.setRefSpecs(...).setTagOpt(TagOpt.NO_TAGS)` | `remote.fetch(refspecs, new FetchOptions().tags(Tags.NONE))` |
| Shallow fetch | `.setDepth(1)` | `remote.fetch(refspecs, new FetchOptions().depth(1))` |
| Fetch with prune | `.setRemoveDeletedRefs(true)` | `remote.fetch(new FetchOptions().prune(true))`; by default `remote.<name>.prune` and `fetch.prune` decide |
| List remotes | `git.remoteList().call()` | `git.remote().call().remotes()`, or `repository.remotes()`, then `findRemote(name)` for its `url()`, `fetchRefspecs()` and `pushRefspecs()` |
| Remove a remote | `git.remoteRemove().setRemoteName("origin").call()` | `git.remote().remove().name("origin").call()`, or `repository.remoteDelete("origin")` |
| Change a remote's URL | `git.remoteSetUrl().setRemoteName("origin").setRemoteUri(uri).call()`, `.setUriType(PUSH)` | `repository.remoteSetUrl("origin", url)`, `repository.remoteSetPushUrl("origin", url)` |
| Rename a remote | edit `StoredConfig` and rename the refs yourself | `git.remote().rename().name("origin").newName("upstream").call()`, or `repository.remoteRename("origin", "upstream")` |
| Pull | `git.pull().call()` | `git.pull()`, which fast-forwards, or merges diverged branches when `pull.rebase=false` ([example]({{ site.baseurl }}{% link examples.md %}#fetch-and-pull)); by hand, `remote.fetch()`, then `repository.mergeAnalysis(...)` and a fast-forward or `merge`; see [Pull]({{ site.baseurl }}{% link advanced.md %}#pull) |
| Check out a commit, detached | `git.checkout().setName(id).call()` | `git.checkout(id)`, `git.checkout().detach().name(rev).call()`, or `repository.checkoutTree(object)`, then `repository.setHeadDetached(object.id())` |
| Check out a branch | `git.checkout().setName("feature").call()`, `.setCreateBranch(true)` | `git.checkout("feature")`, `git.checkout().create().name("feature").startPoint(rev).call()`, or `repository.checkoutTree(object)`, then `repository.setHead("refs/heads/feature")`; `repository.branch(...)` first to create it |
| Discard local changes | `git.checkout().addPath(path).call()` | `git.restore(path)`, or `repository.checkoutHead(new CheckoutOptions().force(true).paths(List.of(path)))` |
| Clean untracked files | `git.clean().call()` | `repository.checkoutHead(new CheckoutOptions().removeUntracked(true))`, without `force`, which would also discard changes to tracked files; add `removeIgnored(true)` for `setIgnore(false)` |
| Reset | `git.reset().setMode(ResetType.HARD).setRef("HEAD~1").call()` | `git.reset().hard().target("HEAD~1").call()`, or `repository.reset(repository.revParse("HEAD~1"), ResetType.HARD)`, closing the `GitObject` |
| Unstage changes to a path | `git.reset().addPath(path).call()` | `git.restore().staged().paths(path).call()`, `git.reset().paths(path).call()`, or `repository.resetDefault(headCommit, List.of(path))` |
| Merge base | `RevFilter.MERGE_BASE` on a `RevWalk` | `repository.mergeBase(a, b)`, `mergeBases(a, b)`, `mergeBaseMany(ids)`, `mergeBaseOctopus(ids)` |
| Merge | `git.merge().include(ref).call()`, then `getMergeStatus()` | `git.merge(ref)`, then `outcome()`; `git.merge().noFastForward().revision(ref).call()` for `--no-ff`; by hand, `repository.mergeAnalysis(List.of(theirs))`; on `NORMAL`, `repository.merge(List.of(theirs), new MergeOptions(), new CheckoutOptions())`, then commit with both parents and `stateCleanup()`; on `FASTFORWARD`, `checkoutTree` and move the branch |
| Merge strategy options | `.setStrategy(MergeStrategy.RECURSIVE)`, `.setContentMergeStrategy(ContentMergeStrategy.OURS)` | `new MergeOptions().fileFavor(FileFavor.OURS)`, `findRenames(false)`, `failOnConflict(true)` |
| Merge without a work tree | `MergeStrategy.RECURSIVE.newMerger(repository, true).merge(a, b)` | `repository.mergeCommits(ours, theirs, options)` or `mergeTrees(...)`, an in-memory `Index` |
| Apply a patch | `git.apply().setPatch(in).call()` | `try (Diff diff = repository.diffFromBuffer(bytes))`, then `repository.apply(diff, ApplyLocation.WORK_TREE)`; `INDEX` or `BOTH` for `--cached` or `--index`, `applyToTree(tree, diff, options)` in memory ([example]({{ site.baseurl }}{% link advanced.md %}#status-and-history)) |
| Cherry-pick | `git.cherryPick().include(id).call()` | `git.cherryPick(rev)`, or `git.cherryPick().commits(a, b).call()` and `resume()` after a conflict; by hand, `repository.cherrypick(id, new CherrypickOptions())`, then commit with `message()` and `stateCleanup()`; `mainline(1)` for a merge commit; `cherrypickCommit(id, onto, 0, options)` in memory |
| Revert | `git.revert().include(id).call()` | `git.revert(rev)`; by hand, `repository.revert(id, new RevertOptions())`, then commit with `message()` and `stateCleanup()`; `revertCommit(id, onto, 0, options)` in memory |
| Rebase | `git.rebase().setUpstream("main").call()`, `RebaseResult.Status` | `git.rebase("main")`, then `outcome()`; `git.rebase().resume().call()`, `skip()` or `abort()` after a conflict; by hand, `try (Rebase rebase = repository.rebase(null, upstream, null))`, then `while (rebase.next().isPresent()) rebase.commit(null, committer, null);` and `rebase.finish(null)`; on a conflict resolve and `commit`, or `abort()`; `openRebase()` resumes; `RebaseOptions.inMemory(true)` without a work tree |
| Interactive rebase | `git.rebase().runInteractively(handler)` with `RebaseTodoLine.Action` `REWORD`, `EDIT`, `SQUASH`, `FIXUP` | The same loop: `rebase.commit(null, committer, message)` rewords, changing the index before `commit` edits, `rebase.squash(committer, null)` and `rebase.fixup(committer)` fold into the previous commit ([example]({{ site.baseurl }}{% link advanced.md %}#status-and-history)) |
| Stash | `git.stashCreate().call()`, `stashList()`, `stashApply()`, `stashDrop()` | `git.stash().call()`, `git.stash().list().call()`, `pop()`, `apply()`, `drop()`; by hand, `repository.stashSave(stasher)` (empty `Optional` when nothing changed), `stashes()`, `stashApply(0)`, `stashPop(0)`, `stashDrop(0)`; `StashSaveOptions` for `-m`, `--keep-index`, `-u` and paths, `StashApplyOptions.reinstateIndex(true)` for `--index` |
| Reflog | `git.reflog().setRef("HEAD").call()`, `ReflogReader` | `try (Reflog reflog = repository.reflog("HEAD"))`, then `reflog.entries()`, newest first; `append`, `remove` and `write` to change it; `reflogRename`, `reflogDelete` |
| Conflicts | `MergeResult.getConflicts()`, `DirCache` stages | `index.hasConflicts()`, `index.conflicts()`, `index.conflict(path)`; resolve with `index.addPath(path)`, or drop the conflict without staging with `index.conflictRemove(path)` |
| Repository state | `repository.getRepositoryState()` | `repository.state()`, `repository.message()` for `MERGE_MSG` |
| List submodules | `git.submoduleStatus().call()` | `repository.submodules()` |
| Update submodules | `git.submoduleInit().call()`, then `git.submoduleUpdate().call()` | `git.submoduleUpdate()`, or `submodule.update()` for each |
| Change a submodule's URL | `StoredConfig.setString("submodule", name, "url", url)` after `submoduleInit` | `submodule.setUrl(url)` |
| Shallow submodule update | not supported | `submodule.update(new FetchOptions().depth(1))` |
| Add a submodule | `git.submoduleAdd().setPath("lib").setURI(url).call()` | `repository.addSubmodule(url, "lib")`, then commit |
| Deinit, sync a submodule | `git.submoduleDeinit().addPath("lib").setForce(true).call()`, `git.submoduleSync().call()` | `submodule.deinit(true)`, `submodule.sync()` |
| Pack references | `git.packRefs().setAll(true).call()` | `repository.packRefs()` |
| Write a pack | `PackWriter.preparePack(...)`, `writePack(...)` | `try (PackBuilder pack = repository.packBuilder(); Revwalk walk = repository.revwalk().pushGlob("*"))`, then `pack.insertWalk(walk).write()` |
| Stage files | `git.add().addFilepattern(".").call()` | `git.add(".")`, or `index.addAll(pathspecs)`, then `index.write()` |
| Remove files | `git.rm().addFilepattern(path).call()` | `git.rm(path)`, from the index and the work tree; `git.rm().recursive().paths(dir).call()` for a directory |
| Move a file | `DirCache` edits and a file move; JGit has no `mv` | `git.mv(source, destination)`, or `git.mv().paths(a, b).to(directory).call()` |
| Unstage a file | `git.rm().setCached(true).addFilepattern(path).call()` | `git.rm().cached().paths(path).call()`, or `index.removePath(path)` |
| Stage tracked changes | `git.add().setUpdate(true).addFilepattern(".").call()` | `index.updateAll(List.of())`, then `index.write()` |
| Index entries | `DirCache.getEntryCount()`, `getEntry(path)`, `DirCacheEditor` with a `PathEdit` | `index.entries()`, `entry(path)`, `entry(path, stage)`; `add(new IndexEntry(path, id, mode))`, `remove(path, stage)`, then `index.write()` ([example]({{ site.baseurl }}{% link advanced.md %}#commit-branch-and-tag)) |
| Identity | `new PersonIdent(name, email, instant, zone)` | `new Signature(name, email, offsetDateTime)`, `Signature.now(name, email)` |
| Commit | `git.commit().setMessage(m).setAuthor(p).setCommitter(p).call()` | `git.commit(m)`, as the configured or given identity, with `CommitOptions` for `all()`, `signOff()`, `author(p)` and `allowEmpty()`; or `repository.commit("HEAD", author, committer, m, index.writeTree(), parents)` |
| Amend | `git.commit().setAmend(true).setMessage(m).call()` | `git.commit().amend().message(m).call()` ([example]({{ site.baseurl }}{% link examples.md %}#commit)), or `head.amend("HEAD", null, committer, m, index.writeTree())` on the `Commit` HEAD peels to; `null` keeps the old value ([example]({{ site.baseurl }}{% link advanced.md %}#commit-branch-and-tag)) |
| Sign a commit | `git.commit().setSign(true).setSigningKey(key).call()` with a `GpgSigner` | `Git.local().withSigner(Signer.ssh(key)).open(path)`, then `git.commit().signed().message(m).call()` ([example]({{ site.baseurl }}{% link examples.md %}#set-up-a-git)); by hand, `repository.commitCreateBuffer(author, committer, m, tree, parents)`, sign it with your tool, then `repository.commitSigned(content, signature)` ([example]({{ site.baseurl }}{% link advanced.md %}#signing-by-hand)) |
| Verify a commit's signature | `git.verifySignature().addName(id).call()` with a `GpgSignatureVerifier` | `repository.extractSignature(id)` gives the signature and the signed bytes for your tool, such as `ssh-keygen -Y verify` |
| Write a tree without the index | `ObjectInserter`, `TreeFormatter` | `repository.blob(bytes)`, `repository.treeBuilder()` |
| Create a branch | `git.branchCreate().setName("feature").setStartPoint(id).call()` | `git.branch().name("feature").startPoint(rev).call()`, or `repository.branch("feature", id, false)` |
| List branches | `git.branchList().setListMode(ListMode.ALL).call()` | `git.branch().list().call().branches()` for local ones, or `repository.branches(null)`, or `BranchType.LOCAL`, `BranchType.REMOTE` |
| Rename, delete a branch | `git.branchRename().setOldName(a).setNewName(b).call()`, `git.branchDelete().setBranchNames(b).setForce(true).call()` | `try (Branch old = repository.findBranch(a, BranchType.LOCAL); Branch renamed = old.rename(b, false))`; `git.branch().delete().force().name(b).call()`, or `branch.delete()` |
| Upstream tracking | `BranchConfig`, `StoredConfig.setString("branch", name, "merge", ...)` | `branch.upstream()`, `branch.setUpstream("origin/main")`, `repository.branchUpstreamName(ref)` |
| Ahead/behind | `BranchTrackingStatus.of(repository, "main")` | `repository.graphAheadBehind(local, upstream)` |
| Is a commit merged | `RevWalkUtils`, `walk.isMergedInto(commit, tip)` | `repository.graphReachableFromAny(commit, List.of(tip))`, true when `commit` is `tip` as in JGit; `graphDescendantOf(tip, commit)` is false then |
| Tags a branch reaches | `git.tagList().setContains(...)`, or `RevWalkUtils.findBranchesReachableFrom` per tag | For each of `repository.tagNames(null)`, `repository.graphReachableFromAny(tagCommit, List.of(branchTip))`, as `git tag --merged` |
| Show an object | `revWalk.parseCommit(id)`, `getRawBuffer()`, `RevCommit.getFullMessage()`, `reader.abbreviate(id)` | `commit.rawHeader()`, `messageRaw()`, `body()`, `headerField(name)`, `object.shortId()`, plus a `Diff` to `commit.parent(0)` |
| Children of a commit | `RevWalk` over every ref, checking `getParents()` | `repository.revwalk().pushGlob("*")`, keeping the commits whose `parentIds()` contain it |
| Ancestors | `commit.getParent(n)`, `repository.resolve("HEAD~3")` | `commit.parent(n)`, `commit.nthGenAncestor(3)` |
| Write a commit-graph | `GC` with `gc.writeCommitGraph` | `try (CommitGraphWriter writer = repository.commitGraphWriter(); Revwalk walk = repository.revwalk().pushGlob("*"))`, then `writer.addRevwalk(walk).write()` |
| Look up a ref | `repository.exactRef("refs/heads/main")`, `findRef("main")` | `repository.findReference("refs/heads/main")`, `resolveReferenceFromShortName("main")` |
| List refs | `repository.getRefDatabase().getRefsByPrefix("refs/tags/")` | `repository.referenceNames("refs/tags/*")` |
| Point HEAD at a branch | `RefUpdate.link("refs/heads/main")` | `repository.setHead("refs/heads/main")` |
| Update a ref | `repository.updateRef("refs/heads/main").update()` | `repository.reference("refs/heads/main", id, true, null)`, `reference.setTarget(id, null)`, `referenceSymbolic(...)` |
| Create a tag | `git.tag().setName("v1").setObjectId(commit).call()` | `git.tag().name("v1").target(rev).message(m).call()`, `git.tag("v1")`, or `repository.tag("v1", id, tagger, message, false)`, `repository.tagLightweight("v1", id, false)` |
| List tags | `git.tagList().call()`, filtering the returned `List<Ref>` yourself for a pattern | `git.tag().list().pattern("v1.*").call().tags()`, or `repository.tagNames(null)`, `repository.tagNames("v1.*")` |
| Delete a tag | `git.tagDelete().setTags("v1").call()` | `git.tag().delete().name("v1").call()`, or `repository.tagDelete("v1")` |
| Read an annotated tag | `revWalk.parseTag(id).getFullMessage()`, `getTaggerIdent()`, `getObject()` | `try (Tag tag = repository.findTag(id))`, then `tag.message()`, `tagger()`, `targetId()`, `peel()` |
| Push | `git.push().setRemote(url).setRefSpecs(new RefSpec("+main:main")).call()` | `git.push()` for the current branch to its upstream, else to `origin` under its own name; `git.push(new PushOptions().force().refspecs("main"))`; `repository.remoteAnonymous(url).push(List.of("+refs/heads/main:refs/heads/main"))` for any refspec |
| Push options | `.setPushOptions(List.of("ci.skip"))` | `remote.push(refspecs, new FetchOptions().pushOptions(List.of("ci.skip")))` |
| Pre-push hook | `PrePushHook`, run from `.git/hooks/pre-push` | `remote.push(refspecs, new FetchOptions().pushNegotiation(updates -> ...))`, in Java; no hook script runs |
| Clean and smudge filters | `filter.<name>.clean` commands, or Java ones registered with `FilterCommandRegistry.register` and named `jgit://builtin/...` in that config | `Libgit4j.registerFilter(name, filter)` with a `Filter` in Java; no filter command runs |
| Git LFS | `org.eclipse.jgit.lfs`: `BuiltinLFS.register()`, then `lfs.install` or `filter.lfs.*` config | the `libgit4j-lfs` dependency; nothing to call or configure ([Git LFS]({{ site.baseurl }}{% link lfs.md %})) |
| Extend every push | `PrePushHook` subclasses installed per repository | `Extension.beforePush(push)`, found by `ServiceLoader` or `Libgit4j.registerExtension(extension)` |
| ls-remote | `git.lsRemote().setRemote(url).call()`, `Ref.getObjectId()` | `repository.remoteAnonymous(url).list()`, each a `RemoteHead(name, id, symrefTarget)` |
| Errors | `RepositoryNotFoundException`, `TransportException`, `RefNotFoundException`, ... | `GitException` with `code()`, `errorClass()`, `isTransientNetworkFailure()` |

## Behaviour differences

- **Repository ownership.** Like git, opening a repository owned by another
  user fails with `OWNER` ("detected dubious ownership"); add it to
  `safe.directory` in the git config to allow it.
- **Symlinked `.gitmodules`.** Like git, a checkout refuses a tree whose
  `.gitmodules` is a symlink: the clone fails with "invalid path
  '.gitmodules'".
- **Local submodule URLs.** Like git since 2.38.1, a submodule update from a
  local path or a `file://` URL fails with `NOT_SUPPORTED` unless
  `FetchOptions.allowFileProtocol(true)` is set.
- **Two ways to commit.** `Git.commit` reads `user.*` as git does, unless
  `withIdentity` sets them, and signs only when asked with `signed()`, through
  the `GitBuilder`'s `Signer`; `commit.gpgSign` is not read yet. Like git,
  it refuses a commit that changes nothing; JGit allows it. `Repository.commit` takes its author and
  committer and never reads `user.*`, runs no hooks and signs nothing. Neither
  runs hooks, so neither needs JGit's `setNoVerify(true)`.
- **Push destinations.** A push refspec's destination is a full reference
  name, such as `+refs/heads/main:refs/heads/main`; `+main:main` fails.
- **SHA-256 push.** libgit2 doesn't send git's `object-format` capability on
  push yet. A fix is proposed upstream in
  [libgit2#7568](https://github.com/libgit2/libgit2/pull/7568); until a
  libgit2 release includes it, a SHA-256 repository pushes only to a local
  path or a `file://` URL.
- **Pull follows git.** `git.pull()` fast-forwards. On diverged branches it
  merges only when `pull.rebase=false` or `pull.ff=false` is set, and fails
  otherwise, as git does; JGit merges. `pull.rebase=true` fails with
  `NOT_SUPPORTED`; rebase with `Repository.rebase` instead.
- **SSH is libssh2.** Unlike JGit's SSH transports, libgit4j reads no
  `~/.ssh/config`, so host aliases, `ProxyJump` and
  `IdentityFile` do not apply; FIDO (`sk-`) keys are not supported. Host keys
  are checked against `~/.ssh/known_hosts` only, and a server that signs only
  with SHA-1 `ssh-rsa` is refused. See
  [SSH]({{ site.baseurl }}{% link planned-api.md %}#ssh).
- **Renaming some remotes.** libgit2 fails halfway through renaming a remote
  that has its default fetch refspec and others, and writes the remote's
  config values unescaped, breaking `.git/config` when one holds a backslash,
  as a Windows path does, a double quote or a control character.
  `remoteRename` refuses both with `NOT_SUPPORTED` before changing anything.
- **Archives are git's.** `repository.archive` writes what `git archive`
  writes: the tar byte for byte, `.gitattributes` filters and `export-ignore`
  applied, where JGit's `ArchiveCommand` writes the blobs as stored. Formats
  are tar, tar.gz and zip, all with the JDK alone; JGit's tar.bz2 and tar.xz
  need Commons Compress, which libgit4j does not depend on.
- **One exception type.** Every failure is an unchecked `GitException`.
  Instead of JGit's exception types, check `code()`: a missing repository,
  revision or remote is `NOT_FOUND`. A missing config key is an empty
  `Optional`.
- **Handles hold native memory.** `Repository`, `Reference`, `GitObject`,
  `Commit`, `Tree`, `Blob`, `Remote`, `Config`, `Index`, `TreeBuilder`, `Revwalk`, `CommitGraphWriter`, `PackBuilder`, `Diff`, `Patch` and `Blame` own libgit2 handles. Open them in try-with-resources; the garbage collector does not
  free them in time, and a leak is only logged.
- **Native access.** libgit4j calls libgit2 through the Foreign Function &
  Memory API, so the JVM needs `--enable-native-access` (see
  [Introduction]({{ site.baseurl }}{% link introduction.md %})). JGit is pure
  Java and needs none.
- **One `Repository` per thread.** Do not share a `Repository` between
  threads.

## Not supported

These JGit tasks have no libgit4j API because libgit2 cannot do them:

- Clone into memory: libgit2 clones only into a directory on disk.
- External diff and merge tools: libgit2 runs no external programs to diff or
  merge.
- Interactive rebase's `exec`: libgit2's rebase has no step that runs a
  command.
- Interactive rebase's reordering and `drop`: libgit2 replays a branch's
  commits in their original order and has no way to leave one out.
- Stash untracked or ignored files of some paths only: libgit2 stashes every
  untracked or ignored file, whatever the paths.
- Serve repositories (daemon, smart HTTP, upload-pack, receive-pack):
  libgit2 is a client and has no server side.
- Draw the history graph (`PlotWalk`, `PlotCommitList` lanes): libgit2 has no
  graph-layout API; walk the commits with a `Revwalk` and lay them out
  yourself.
- Write a commit-graph in a SHA-256 repository: libgit2 marks every
  commit-graph it writes as SHA-1, so git refuses the file.
- Garbage collection (`git.gc()`): libgit2 cannot delete loose objects, old
  packs or unreachable objects. `repository.packRefs()` and a `PackBuilder`
  pack references and objects, like `git pack-refs --all` and `git repack -a`
  without `-d`.
