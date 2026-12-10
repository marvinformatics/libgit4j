package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_CHECKOUT_FORCE;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_CHECKOUT_OPTIONS_VERSION;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_CHECKOUT_SAFE;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_checkout_options_init;

import com.marvinformatics.libgit4j.internal.ffi.git_checkout_options;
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

  /** Overwrites local modifications and untracked files in the way, like {@code git checkout --force}. */
  public CheckoutOptions force(boolean force) {
    this.force = force;
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git_checkout_options.allocate(arena);
    Native.check(git_checkout_options_init(options, GIT_CHECKOUT_OPTIONS_VERSION()));
    git_checkout_options.checkout_strategy(options, force ? GIT_CHECKOUT_FORCE() : GIT_CHECKOUT_SAFE());
    return options;
  }
}
