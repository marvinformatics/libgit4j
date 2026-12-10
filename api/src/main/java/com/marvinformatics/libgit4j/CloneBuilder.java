package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import com.marvinformatics.libgit4j.internal.ffi.Git2Callbacks;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Clones a repository, like {@code git clone}. The object format (SHA-1 or SHA-256) is detected from
 * the server or from the revision, never chosen by the caller.
 *
 * <pre>{@code
 * try (Repository repo = new CloneBuilder()
 *     .revision(commitId)
 *     .fetchOptions(new FetchOptions().depth(1).credentials("x-access-token", token))
 *     .clone(url, dir)) {
 *   ...
 * }
 * }</pre>
 *
 * <p>Clone never recurses into submodules (use {@link Repository#submodules()} and {@link
 * Submodule#update}) and never runs garbage collection. Corresponds to git2-rs {@code
 * build::RepoBuilder} and libgit2's {@code git_clone}.
 */
public final class CloneBuilder {

  private boolean bare;
  private String branch;
  private String revision;
  private FetchOptions fetchOptions = new FetchOptions();

  /** Creates a builder for a full, non-bare clone of the remote's default branch. */
  public CloneBuilder() {}

  /**
   * Clones without a working tree, like {@code git clone --bare}.
   *
   * @param bare whether to clone without a working tree
   * @return this builder
   */
  public CloneBuilder bare(boolean bare) {
    this.bare = bare;
    return this;
  }

  /**
   * Checks out this branch instead of the remote's default branch, like {@code git clone --branch
   * <name>}. Cannot be combined with {@link #revision}.
   *
   * @param branch the branch name, such as {@code main}
   * @return this builder
   */
  public CloneBuilder branch(String branch) {
    this.branch = Objects.requireNonNull(branch, "branch");
    return this;
  }

  /**
   * Checks out this revision with a detached HEAD, like {@code git clone --revision <rev>}. Cannot be
   * combined with {@link #branch}.
   *
   * <p>If the revision is a full commit id (40 or 64 hex characters), only that commit is fetched.
   * The clone downloads only that commit's history, or only the commit itself with {@link
   * FetchOptions#depth depth 1}. The repository gets the object format of the id. The server must
   * allow fetching the id; see {@link Remote#fetch(List, FetchOptions)}.
   *
   * <p>For anything else (a branch, a tag, an abbreviated id), a normal clone runs. Then the revision
   * is resolved with {@link Repository#revParse}, also as {@code origin/<rev>} so that non-default
   * branches work. An abbreviated id is only found if the clone's depth reaches it.
   *
   * @param revision a full or abbreviated commit id, a branch or a tag
   * @return this builder
   */
  public CloneBuilder revision(String revision) {
    this.revision = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /**
   * Sets depth, credentials, tag handling and other fetch options for the clone.
   *
   * @param fetchOptions the options; new {@link FetchOptions} by default
   * @return this builder
   */
  public CloneBuilder fetchOptions(FetchOptions fetchOptions) {
    this.fetchOptions = Objects.requireNonNull(fetchOptions, "fetchOptions");
    return this;
  }

  /**
   * Clones {@code url} into {@code path}, which must not exist or be an empty directory. On failure
   * nothing is left open; the partially written directory is not removed. Failed attempts run again
   * as the {@link FetchOptions#retryer} decides, after emptying {@code path}.
   *
   * @param url the remote URL, such as {@code https://host/repo.git}
   * @param path the directory to clone into
   * @return the cloned repository, which the caller must close
   * @throws IllegalStateException if both {@link #branch} and {@link #revision} are set
   * @throws GitException {@link ErrorCode#EXISTS} if {@code path} exists and is not an empty
   *     directory, checked before anything is written; {@link ErrorCode#NOT_FOUND} if the revision
   *     does not exist, {@link ErrorCode#AUTH} if credentials are rejected or refused; see {@link
   *     GitException#isTransientNetworkFailure()} and {@link GitException#isCancelled()}
   */
  public Repository clone(String url, Path path) {
    if (branch != null && revision != null) {
      throw new IllegalStateException(
          "branch and revision cannot both be set, like git clone --branch with --revision");
    }
    Directories.requireAbsentOrEmpty(path);
    FetchOptions effectiveFetchOptions = fetchOptions;
    Oid fullCommitId =
        revision != null && Oid.isFullObjectId(revision) ? Oid.fromString(revision) : null;
    return NetworkOperationRunner.runWithRetriesAndLogging(
        new Operation.Clone(url, revision, effectiveFetchOptions.depth()),
        effectiveFetchOptions,
        runner ->
            fullCommitId != null
                ? cloneSingleCommit(url, path, fullCommitId, effectiveFetchOptions, runner)
                : cloneBranchThenDetachAtRevision(url, path, effectiveFetchOptions, runner),
        () -> Directories.deleteContents(path));
  }

  private Repository cloneBranchThenDetachAtRevision(
      String url, Path path, FetchOptions effectiveFetchOptions, NetworkOperationRunner runner) {
    Repository repository = gitClone(url, path, effectiveFetchOptions, runner);
    if (revision == null) {
      return repository;
    }
    try {
      forceCheckoutDetached(repository, resolveCommitIdOrOriginBranch(repository, revision));
      return repository;
    } catch (RuntimeException e) {
      repository.close();
      throw e;
    }
  }

  private Repository cloneSingleCommit(
      String url,
      Path path,
      Oid commitId,
      FetchOptions effectiveFetchOptions,
      NetworkOperationRunner runner) {
    Repository repository =
        Repository.init(path, new InitOptions().bare(bare).objectFormat(commitId.objectFormat()));
    try (Remote origin = repository.addRemote("origin", url)) {
      origin.fetchOnce(List.of(commitId.toString()), effectiveFetchOptions, runner);
      forceCheckoutDetached(repository, commitId);
      return repository;
    } catch (RuntimeException e) {
      repository.close();
      throw e;
    }
  }

  private Repository gitClone(
      String url, Path path, FetchOptions effectiveFetchOptions, NetworkOperationRunner runner) {
    Libgit4j.init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment cloneOptions = git2().git_clone_options$allocate(arena);
      Libgit2Calls.throwIfError(
          git2().git_clone_options_init(cloneOptions, git2().GIT_CLONE_OPTIONS_VERSION()));
      git2().git_clone_options$bare(cloneOptions, bare ? 1 : 0);
      if (branch != null) {
        git2().git_clone_options$checkout_branch(cloneOptions, arena.allocateFrom(branch));
      }
      if (effectiveFetchOptions.depth() > 0) {
        installRepositoryInitCallback(
            cloneOptions, queryRemoteObjectFormat(url, effectiveFetchOptions, runner), arena);
      }
      MemorySegment out = Libgit2Calls.allocateOutPointer(arena);
      try {
        NetworkCall.run(
            effectiveFetchOptions,
            runner,
            url,
            (callArena, callbacks) -> {
              callbacks.fetchOptions(git2().git_clone_options$fetch_opts(cloneOptions));
              callbacks.installCheckoutProgress(git2().git_clone_options$checkout_opts(cloneOptions));
              return git2().git_clone(
                  out, arena.allocateFrom(url), arena.allocateFrom(path.toString()), cloneOptions);
            });
      } catch (RuntimeException e) {
        MemorySegment cloned = Libgit2Calls.readPointer(out);
        if (!cloned.equals(MemorySegment.NULL)) {
          new Repository(cloned).close();
        }
        throw e;
      }
      return new Repository(Libgit2Calls.readPointer(out));
    }
  }

  /*
   * In libgit2 2.0.0-rc.1, a clone loads the shallow file as SHA-1 and only then switches the
   * repository to the remote's object format. So a shallow SHA-256 clone fails with "invalid parent
   * OID". Creating the repository in the remote's format from the start avoids the switch.
   */
  private void installRepositoryInitCallback(
      MemorySegment cloneOptions, ObjectFormat format, Arena arena) {
    MemorySegment initOptions = new InitOptions().bare(bare).objectFormat(format).toNative(arena);
    Git2Callbacks.git_repository_create_cb create =
        (out, path, isBare, payload) -> git2().git_repository_init_ext(out, path, initOptions);
    git2().git_clone_options$repository_cb(
        cloneOptions, git2().git_repository_create_cb$allocate(create, arena));
  }

  private static ObjectFormat queryRemoteObjectFormat(
      String url, FetchOptions fetchOptions, NetworkOperationRunner runner) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment remoteOut = Libgit2Calls.allocateOutPointer(arena);
      Libgit2Calls.throwIfError(git2().git_remote_create_detached(remoteOut, arena.allocateFrom(url)));
      try (Remote remote = new Remote(Libgit2Calls.readPointer(remoteOut), null)) {
        MemorySegment oidType = arena.allocate(JAVA_INT);
        NetworkCall.run(
            fetchOptions,
            runner,
            url,
            (callArena, callbacks) -> {
              MemorySegment nativeFetchOptions =
                  callbacks.fetchOptions(git2().git_fetch_options$allocate(callArena));
              int connected =
                  git2().git_remote_connect(
                      remote.requireOpenPointer(),
                      git2().GIT_DIRECTION_FETCH(),
                      git2().git_fetch_options$callbacks(nativeFetchOptions),
                      MemorySegment.NULL,
                      MemorySegment.NULL);
              if (connected < 0) {
                return connected;
              }
              int result = git2().git_remote_oid_type(oidType, remote.requireOpenPointer());
              int disconnected = git2().git_remote_disconnect(remote.requireOpenPointer());
              return result < 0 ? result : disconnected;
            });
        return ObjectFormat.fromOidType(oidType.get(JAVA_INT, 0));
      }
    }
  }

  private static void forceCheckoutDetached(Repository repository, Oid commit) {
    if (!repository.isBare()) {
      try (GitObject object = repository.revParse(commit.toString())) {
        repository.checkoutTree(object, new CheckoutOptions().force(true));
      }
    }
    repository.setHeadDetached(commit);
  }

  private static Oid resolveCommitIdOrOriginBranch(Repository repository, String revision) {
    try (GitObject object = repository.revParse(revision);
        Commit commit = object.peelToCommit()) {
      return commit.id();
    } catch (GitException notFound) {
      if (notFound.code() != ErrorCode.NOT_FOUND) {
        throw notFound;
      }
      try (GitObject object = repository.revParse("origin/" + revision);
          Commit commit = object.peelToCommit()) {
        return commit.id();
      } catch (GitException alsoNotFound) {
        notFound.addSuppressed(alsoNotFound);
        throw notFound;
      }
    }
  }
}
