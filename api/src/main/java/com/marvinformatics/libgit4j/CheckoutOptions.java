package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * Options for {@link Repository#checkoutTree}. By default checkout is safe: it writes new and
 * changed files but refuses to overwrite local modifications, like {@code git checkout}.
 *
 * <p>Corresponds to libgit2's {@code git_checkout_options} and git2-rs {@code build::CheckoutBuilder}.
 */
public final class CheckoutOptions {

  private boolean force;

  /** Creates options for a safe checkout. */
  public CheckoutOptions() {}

  /**
   * Overwrites local modifications and untracked files in the way, like {@code git checkout --force}.
   *
   * @param force whether to overwrite local changes
   * @return these options
   */
  public CheckoutOptions force(boolean force) {
    this.force = force;
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git2().git_checkout_options$allocate(arena);
    Libgit2Calls.throwIfError(
        git2().git_checkout_options_init(options, git2().GIT_CHECKOUT_OPTIONS_VERSION()));
    git2().git_checkout_options$checkout_strategy(
        options, force ? git2().GIT_CHECKOUT_FORCE() : git2().GIT_CHECKOUT_SAFE());
    return options;
  }
}
