package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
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

  /** Clones without a working directory, like {@code git clone --bare}. */
  public CloneBuilder bare(boolean bare) {
    this.bare = bare;
    return this;
  }

  /**
   * Checks out this branch instead of the remote's default branch, like {@code git clone --branch
   * <name>}. Cannot be combined with {@link #revision}.
   */
  public CloneBuilder branch(String branch) {
    this.branch = Objects.requireNonNull(branch, "branch");
    return this;
  }

  /**
   * Checks out this revision with a detached HEAD, like {@code git clone --revision <rev>}. Cannot be
   * combined with {@link #branch}.
   *
   * <p>A full commit id (40 or 64 hex characters) is fetched on its own, so the clone downloads only
   * that commit's history (only the commit itself with {@link FetchOptions#depth depth 1}) and the
   * repository gets the id's object format. The server must allow fetching the id; see {@link
   * Remote#fetch(List, FetchOptions)}.
   *
   * <p>Anything else (a branch, a tag, an abbreviated id) runs a normal clone and resolves the
   * revision with {@link Repository#revParse}, trying {@code origin/<rev>} too so non-default
   * branches work. An abbreviated id is only found if the clone's depth reaches it.
   */
  public CloneBuilder revision(String revision) {
    this.revision = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /** Sets depth, credentials, tag handling and other fetch options for the clone. */
  public CloneBuilder fetchOptions(FetchOptions fetchOptions) {
    this.fetchOptions = Objects.requireNonNull(fetchOptions, "fetchOptions");
    return this;
  }

  /**
   * Clones {@code url} into {@code path}, which must not exist or be an empty directory. On failure
   * nothing is left open; the partially written directory is not removed. Failed attempts run again
   * as the {@link FetchOptions#retryer} decides, after emptying {@code path}.
   *
   * @return the cloned repository, which the caller must close
   * @throws IllegalStateException if both {@link #branch} and {@link #revision} are set
   * @throws GitException {@link ErrorCode#EXISTS} if {@code path} exists and is not an empty
   *     directory, checked before anything is written; {@link ErrorCode#NOT_FOUND} if the revision
   *     does not exist, {@link ErrorCode#AUTH} if credentials are rejected or refused; see {@link
   *     GitException#isNetwork()} and {@link GitException#isCancelled()}
   */
  public Repository clone(String url, Path path) {
    if (branch != null && revision != null) {
      throw new IllegalStateException(
          "branch and revision cannot both be set, like git clone --branch with --revision");
    }
    Directories.requireAbsentOrEmpty(path);
    FetchOptions fetch = fetchOptions;
    Oid commit = revision != null && Oid.isHex(revision) ? Oid.fromString(revision) : null;
    return Reporting.run(
        new Operation.Clone(url, revision, fetch.depth()),
        fetch,
        reporting ->
            commit != null
                ? cloneCommit(url, path, commit, fetch, reporting)
                : cloneRevision(url, path, fetch, reporting),
        () -> Directories.deleteContents(path));
  }

  private Repository cloneRevision(String url, Path path, FetchOptions fetch, Reporting reporting) {
    Repository repository = gitClone(url, path, fetch, reporting);
    if (revision == null) {
      return repository;
    }
    try {
      checkoutDetached(repository, resolve(repository, revision));
      return repository;
    } catch (RuntimeException e) {
      repository.close();
      throw e;
    }
  }

  private Repository cloneCommit(
      String url, Path path, Oid commit, FetchOptions fetch, Reporting reporting) {
    Repository repository =
        Repository.init(path, new InitOptions().bare(bare).objectFormat(commit.format()));
    try (Remote origin = repository.addRemote("origin", url)) {
      origin.fetchOnce(List.of(commit.toString()), fetch, reporting);
      checkoutDetached(repository, commit);
      return repository;
    } catch (RuntimeException e) {
      repository.close();
      throw e;
    }
  }

  private Repository gitClone(String url, Path path, FetchOptions fetch, Reporting reporting) {
    Libgit2.init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment options = git2().git_clone_options$allocate(arena);
      Native.check(git2().git_clone_options_init(options, git2().GIT_CLONE_OPTIONS_VERSION()));
      git2().git_clone_options$bare(options, bare ? 1 : 0);
      if (branch != null) {
        git2().git_clone_options$checkout_branch(options, arena.allocateFrom(branch));
      }
      if (fetch.depth() > 0) {
        createWithRemoteFormat(options, remoteFormat(url, fetch, reporting), arena);
      }
      MemorySegment out = Native.out(arena);
      try {
        NetworkCall.run(
            fetch,
            reporting,
            url,
            (callArena, callbacks) -> {
              callbacks.fetchOptions(git2().git_clone_options$fetch_opts(options));
              callbacks.installCheckoutProgress(git2().git_clone_options$checkout_opts(options));
              return git2().git_clone(
                  out, arena.allocateFrom(url), arena.allocateFrom(path.toString()), options);
            });
      } catch (RuntimeException e) {
        MemorySegment cloned = Native.pointer(out);
        if (!cloned.equals(MemorySegment.NULL)) {
          new Repository(cloned).close();
        }
        throw e;
      }
      return new Repository(Native.pointer(out));
    }
  }

  /*
   * libgit2 2.0.0-rc.1 switches a cloned repository to the remote's object format after loading
   * its shallow file as SHA-1, so a shallow SHA-256 clone fails with "invalid parent OID". Creating
   * the repository in the remote's format up front avoids the switch.
   */
  private void createWithRemoteFormat(MemorySegment cloneOptions, ObjectFormat format, Arena arena) {
    MemorySegment initOptions = new InitOptions().bare(bare).objectFormat(format).toNative(arena);
    Git2Callbacks.git_repository_create_cb create =
        (out, path, isBare, payload) -> git2().git_repository_init_ext(out, path, initOptions);
    git2().git_clone_options$repository_cb(
        cloneOptions, git2().git_repository_create_cb$allocate(create, arena));
  }

  private static ObjectFormat remoteFormat(String url, FetchOptions fetch, Reporting reporting) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.out(arena);
      Native.check(git2().git_remote_create_detached(out, arena.allocateFrom(url)));
      try (Remote remote = new Remote(Native.pointer(out), null)) {
        MemorySegment oidType = arena.allocate(JAVA_INT);
        NetworkCall.run(
            fetch,
            reporting,
            url,
            (callArena, callbacks) -> {
              MemorySegment fetchOptions =
                  callbacks.fetchOptions(git2().git_fetch_options$allocate(callArena));
              int connected =
                  git2().git_remote_connect(
                      remote.pointer(),
                      git2().GIT_DIRECTION_FETCH(),
                      git2().git_fetch_options$callbacks(fetchOptions),
                      MemorySegment.NULL,
                      MemorySegment.NULL);
              if (connected < 0) {
                return connected;
              }
              int result = git2().git_remote_oid_type(oidType, remote.pointer());
              int disconnected = git2().git_remote_disconnect(remote.pointer());
              return result < 0 ? result : disconnected;
            });
        return ObjectFormat.fromOidType(oidType.get(JAVA_INT, 0));
      }
    }
  }

  private static void checkoutDetached(Repository repository, Oid commit) {
    if (!repository.isBare()) {
      try (GitObject object = repository.revParse(commit.toString())) {
        repository.checkoutTree(object, new CheckoutOptions().force(true));
      }
    }
    repository.setHeadDetached(commit);
  }

  private static Oid resolve(Repository repository, String revision) {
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
