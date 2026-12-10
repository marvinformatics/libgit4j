package com.marvinformatics.libgit4j;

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
 *     .depth(1)
 *     .fetchOptions(new FetchOptions().credentials("x-access-token", token))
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
  private int depth;
  private FetchOptions fetchOptions = new FetchOptions();

  /** Creates a builder for a full, non-bare clone of the remote's default branch. */
  public CloneBuilder() {}

  /** Clones without a working directory, like {@code git clone --bare}. */
  public CloneBuilder bare(boolean bare) {
    this.bare = bare;
    return this;
  }

  /** Checks out this branch instead of the remote's default branch, like {@code git clone --branch <name>}. */
  public CloneBuilder branch(String branch) {
    this.branch = Objects.requireNonNull(branch, "branch");
    return this;
  }

  /**
   * Checks out this revision with a detached HEAD, like {@code git clone --revision <rev>}.
   *
   * <p>A full commit id (40 or 64 hex characters) is fetched on its own, so the clone downloads only
   * that commit's history (only the commit itself with {@code depth(1)}) and the repository gets the
   * id's object format. The server must allow fetching the id; see {@link Remote#fetch(List,
   * FetchOptions)}.
   *
   * <p>Anything else (a branch, a tag, an abbreviated id) runs a normal clone and resolves the
   * revision with {@link Repository#revParse}, trying {@code origin/<rev>} too so non-default
   * branches work. An abbreviated id is only found if the clone's depth reaches it.
   */
  public CloneBuilder revision(String revision) {
    this.revision = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /**
   * Limits history to {@code depth} commits, like {@code git clone --depth <depth>}. {@code 0}, the
   * default, clones full history. Overrides the depth of {@link #fetchOptions}.
   */
  public CloneBuilder depth(int depth) {
    if (depth < 0) {
      throw new IllegalArgumentException("depth must not be negative: " + depth);
    }
    this.depth = depth;
    return this;
  }

  /** Sets credentials, tag handling and other fetch options for the clone. */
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
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the revision does not exist, {@link
   *     ErrorCode#EXISTS} if {@code path} is not empty, {@link ErrorCode#AUTH} if credentials are
   *     rejected; see {@link GitException#isNetwork()} and {@link GitException#isCancelled()}
   */
  public Repository clone(String url, Path path) {
    FetchOptions fetch = new FetchOptions(fetchOptions);
    if (depth > 0) {
      fetch.depth(depth);
    }
    Oid commit = revision != null && Oid.isHex(revision) ? Oid.fromString(revision) : null;
    Operation operation =
        new Operation(
            Operation.Kind.CLONE,
            url,
            revision,
            commit == null ? null : commit.format(),
            fetch.depth(),
            null);
    return Reporting.run(
        operation,
        fetch,
        reporting ->
            commit != null
                ? cloneCommit(url, path, commit, fetch, reporting)
                : cloneRevision(url, path, fetch, reporting),
        () -> Reporting.deleteContents(path));
  }

  private Repository cloneRevision(String url, Path path, FetchOptions fetch, Reporting reporting) {
    Repository repository = Repository.cloneWith(url, path, bare, branch, fetch, reporting);
    if (revision == null) {
      return repository;
    }
    try {
      repository.checkoutDetached(resolve(repository, revision));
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
      repository.checkoutDetached(commit);
      return repository;
    } catch (RuntimeException e) {
      repository.close();
      throw e;
    }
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
