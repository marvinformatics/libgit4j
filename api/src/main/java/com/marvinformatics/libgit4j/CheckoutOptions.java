package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * Options for {@link Repository#checkoutTree} ({@code git_checkout_options}, git2-rs {@code
 * build::CheckoutBuilder}). By default checkout is safe and refuses to overwrite local changes, like
 * {@code git checkout}.
 */
public final class CheckoutOptions {

  private boolean force;

  /** {@code git checkout --force}: overwrites local changes and untracked files in the way. */
  public CheckoutOptions force(boolean force) {
    this.force = force;
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git2().git_checkout_options$allocate(arena);
    Native.check(
        git2().git_checkout_options_init(options, git2().GIT_CHECKOUT_OPTIONS_VERSION()));
    git2().git_checkout_options$checkout_strategy(
        options, force ? git2().GIT_CHECKOUT_FORCE() : git2().GIT_CHECKOUT_SAFE());
    return options;
  }
}
