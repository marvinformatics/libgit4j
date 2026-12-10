package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import com.marvinformatics.libgit4j.internal.ffi.Git2Callbacks;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * {@code git clone}, with the object format detected from the server or the revision ({@code
 * git_clone}, git2-rs {@code build::RepoBuilder}). Never recurses into submodules (see {@link
 * Submodule#update}) and never runs gc.
 *
 * <pre>{@code
 * try (Repository repo = new CloneBuilder()
 *     .revision(commitId)
 *     .fetchOptions(new FetchOptions().depth(1).credentials("x-access-token", token))
 *     .clone(url, dir)) {
 *   ...
 * }
 * }</pre>
 */
public final class CloneBuilder {

  private boolean bare;
  private String branch;
  private String revision;
  private FetchOptions fetchOptions = new FetchOptions();

  public CloneBuilder bare(boolean bare) {
    this.bare = bare;
    return this;
  }

  /** {@code git clone --branch <name>}; cannot be combined with {@link #revision}. */
  public CloneBuilder branch(String branch) {
    this.branch = Objects.requireNonNull(branch, "branch");
    return this;
  }

  /**
   * {@code git clone --revision <rev>}: a detached HEAD at {@code revision}; cannot be combined with
   * {@link #branch}.
   *
   * <p>A full commit id fetches only that commit and its history, or the commit alone at {@link
   * FetchOptions#depth depth 1}, into a repository of the id's format; the server must allow it (see
   * {@link Remote#fetch(List, FetchOptions)}). 40 hex characters count as a full id only on a SHA-1
   * server; on a SHA-256 server they are an abbreviation. Anything else runs a normal clone and
   * resolves {@code revision}, or {@code origin/<rev>}, with {@link Repository#revParse}; an
   * abbreviated id is found only if the clone's depth reaches it.
   */
  public CloneBuilder revision(String revision) {
    this.revision = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /** Depth, credentials, tags, retries and logging for the clone. */
  public CloneBuilder fetchOptions(FetchOptions fetchOptions) {
    this.fetchOptions = Objects.requireNonNull(fetchOptions, "fetchOptions");
    return this;
  }

  /**
   * Clones {@code url} into {@code path}, which must be absent or an empty directory; the caller
   * closes the result. Logs "HEAD is now at &lt;id&gt; &lt;subject&gt;" for the commit checked out.
   * From a plain local path, a {@link FetchOptions#depth depth} is ignored with git's warning. Failed attempts run again as {@link FetchOptions#retryer} decides, after
   * emptying {@code path}. When the clone fails for good, like {@code git clone}, nothing is left
   * open and {@code path} is emptied, or removed if the clone created it.
   *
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
    Operation operation = new Operation.Clone(url, revision, fetchOptions.depth());
    boolean depthIgnored = fetchOptions.depth() > 0 && Urls.isLocalPath(url);
    if (depthIgnored) {
      NetworkOperationRunner.logWarning(
          operation, fetchOptions, "--depth is ignored in local clones; use file:// instead.");
    }
    FetchOptions effectiveOptions = depthIgnored ? fetchOptions.withoutDepth() : fetchOptions;
    Oid revisionId = revision != null && Oid.isFullObjectId(revision) ? Oid.fromString(revision) : null;
    boolean sha1LengthRevision = revisionId != null && revisionId.objectFormat() == ObjectFormat.SHA1;
    boolean needsRemoteFormat =
        sha1LengthRevision || (revisionId == null && effectiveOptions.depth() > 0);
    boolean pathExisted = Files.exists(path, LinkOption.NOFOLLOW_LINKS);
    try {
      return NetworkOperationRunner.runWithRetriesAndLogging(
          operation,
          effectiveOptions,
          runner -> {
            ObjectFormat remoteFormat =
                needsRemoteFormat ? queryRemoteObjectFormat(url, effectiveOptions, runner) : null;
            boolean revisionIsFullId =
                revisionId != null && (!sha1LengthRevision || remoteFormat == ObjectFormat.SHA1);
            Repository repository =
                revisionIsFullId
                    ? cloneSingleCommit(url, path, revisionId, effectiveOptions, runner)
                    : cloneBranchThenDetachAtRevision(url, path, remoteFormat, effectiveOptions, runner);
            logCheckedOutHead(repository, runner);
            return repository;
          },
          () -> Directories.deleteContents(path));
    } catch (RuntimeException | Error failure) {
      Directories.cleanUpAfter(failure, () -> Directories.removeWhatWasCreated(path, pathExisted));
      throw failure;
    }
  }

  private static void logCheckedOutHead(Repository repository, NetworkOperationRunner runner) {
    try {
      try (Reference head = repository.head();
          Commit commit = head.peelToCommit()) {
        runner.logCheckedOut(commit.id(), commit.summary());
      } catch (GitException e) {
        if (e.code() != ErrorCode.UNBORN_BRANCH) {
          throw e;
        }
      }
    } catch (RuntimeException | Error e) {
      repository.close();
      throw e;
    }
  }

  private Repository cloneBranchThenDetachAtRevision(
      String url,
      Path path,
      ObjectFormat remoteFormat,
      FetchOptions options,
      NetworkOperationRunner runner) {
    Repository repository = gitClone(url, path, remoteFormat, options, runner);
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
      String url, Path path, Oid commitId, FetchOptions options, NetworkOperationRunner runner) {
    Repository repository =
        Repository.init(path, new InitOptions().bare(bare).objectFormat(commitId.objectFormat()));
    try (Remote origin = repository.addRemote("origin", url)) {
      origin.fetchOnce(List.of(commitId.toString()), options, runner);
      forceCheckoutDetached(repository, commitId);
      return repository;
    } catch (RuntimeException e) {
      repository.close();
      throw e;
    }
  }

  private Repository gitClone(
      String url,
      Path path,
      ObjectFormat remoteFormat,
      FetchOptions options,
      NetworkOperationRunner runner) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment cloneOptions = git2().git_clone_options$allocate(arena);
      Native.check(
          git2().git_clone_options_init(cloneOptions, git2().GIT_CLONE_OPTIONS_VERSION()));
      git2().git_clone_options$bare(cloneOptions, bare ? 1 : 0);
      if (branch != null) {
        git2().git_clone_options$checkout_branch(cloneOptions, arena.allocateFrom(branch));
      }
      if (remoteFormat != null) {
        installRepositoryInitCallback(cloneOptions, remoteFormat, arena);
      }
      MemorySegment out = Native.allocateOutPointer(arena);
      try {
        NetworkCall.run(
            options,
            runner,
            url,
            (callArena, callbacks) -> {
              callbacks.fetchOptions(git2().git_clone_options$fetch_opts(cloneOptions));
              callbacks.installCheckoutProgress(git2().git_clone_options$checkout_opts(cloneOptions));
              return git2().git_clone(
                  out, arena.allocateFrom(url), arena.allocateFrom(path.toString()), cloneOptions);
            });
      } catch (RuntimeException e) {
        MemorySegment cloned = Native.readPointer(out);
        if (!cloned.equals(MemorySegment.NULL)) {
          new Repository(cloned).close();
        }
        throw e;
      }
      return new Repository(Native.readPointer(out));
    }
  }

  private void installRepositoryInitCallback(
      MemorySegment cloneOptions, ObjectFormat format, Arena arena) {
    MemorySegment initOptions = new InitOptions().bare(bare).objectFormat(format).toNative(arena);
    Git2Callbacks.git_repository_create_cb create =
        (out, path, isBare, payload) -> git2().git_repository_init_ext(out, path, initOptions);
    git2().git_clone_options$repository_cb(
        cloneOptions, git2().git_repository_create_cb$allocate(create, arena));
  }

  private static ObjectFormat queryRemoteObjectFormat(
      String url, FetchOptions options, NetworkOperationRunner runner) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment remoteOut = Native.allocateOutPointer(arena);
      Native.check(git2().git_remote_create_detached(remoteOut, arena.allocateFrom(url)));
      try (Remote remote = new Remote(Native.readPointer(remoteOut), null)) {
        MemorySegment oidType = arena.allocate(JAVA_INT);
        NetworkCall.run(
            options,
            runner,
            url,
            (callArena, callbacks) -> {
              MemorySegment nativeFetchOptions =
                  callbacks.fetchOptions(git2().git_fetch_options$allocate(callArena));
              MemorySegment connectOptions = git2().git_remote_connect_options$allocate(callArena);
              int initialized =
                  git2().git_remote_connect_options_init(
                      connectOptions, git2().GIT_REMOTE_CONNECT_OPTIONS_VERSION());
              if (initialized < 0) {
                return initialized;
              }
              git2().git_remote_connect_options$callbacks(
                  connectOptions, git2().git_fetch_options$callbacks(nativeFetchOptions));
              git2().git_remote_connect_options$follow_redirects(
                  connectOptions, git2().git_fetch_options$follow_redirects(nativeFetchOptions));
              int connected =
                  git2().git_remote_connect_ext(
                      remote.requireOpenPointer(), git2().GIT_DIRECTION_FETCH(), connectOptions);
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
