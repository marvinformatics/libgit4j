package com.marvinformatics.libgit4j;

import java.util.Objects;
import java.util.Optional;

/**
 * How {@link GitBuilder#clone} clones: the revision or
 * branch to check out, the depth, {@code --bare} and the {@link FetchOptions}. Each setter returns
 * this object, to chain.
 */
public final class CloneOptions {

  private String branch;
  private String revision;
  private boolean bare;
  private Integer depth;
  private FetchOptions fetchOptions;

  /** {@code --branch <name>}: see {@link CloneBuilder#branch}. */
  public CloneOptions branch(String branch) {
    this.branch = Objects.requireNonNull(branch, "branch");
    return this;
  }

  /**
   * {@code --revision <rev>}: HEAD detached at a full or abbreviated commit id or a branch name; see
   * {@link CloneBuilder#revision}.
   */
  public CloneOptions revision(String revision) {
    this.revision = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /** {@code --bare}. */
  public CloneOptions bare() {
    bare = true;
    return this;
  }

  /** {@code --depth <depth>}, over {@link #fetchOptions}' depth; ignored for a local path, as git does. */
  public CloneOptions depth(int depth) {
    this.depth = depth;
    return this;
  }

  /**
   * Credentials for the URL's origin only, {@code allowFileProtocol}, retries, logging and depth,
   * instead of the {@link GitBuilder}'s; the cloned {@link Git} keeps them for its later network
   * commands.
   */
  public CloneOptions fetchOptions(FetchOptions fetchOptions) {
    this.fetchOptions = Objects.requireNonNull(fetchOptions, "fetchOptions");
    return this;
  }

  Optional<FetchOptions> fetchOptions() {
    return Optional.ofNullable(fetchOptions);
  }

  CloneBuilder toCloneBuilder(FetchOptions network) {
    CloneBuilder clone = new CloneBuilder()
        .bare(bare)
        .fetchOptions(depth == null ? network : network.withoutDepth().depth(depth));
    if (branch != null) {
      clone.branch(branch);
    }
    if (revision != null) {
      clone.revision(revision);
    }
    return clone;
  }
}
