package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * Options for {@link Repository#revert} ({@code git_revert_options}, git2-rs {@code RevertOptions}).
 * By default it reverts a commit with one parent, with {@link MergeOptions} and {@link
 * CheckoutOptions} defaults, like {@code git revert --no-commit}.
 */
public final class RevertOptions {

  private int mainline;
  private MergeOptions mergeOptions = new MergeOptions();
  private CheckoutOptions checkoutOptions = new CheckoutOptions();

  /**
   * {@code -m <parent>}: for a merge commit, the 1-based parent the change is reverted relative to;
   * {@code 0}, the default, for a commit that is not a merge.
   *
   * @throws IllegalArgumentException if {@code parent} is negative
   */
  public RevertOptions mainline(int parent) {
    this.mainline = Mainline.check(parent);
    return this;
  }

  /** How to merge the reverse of the commit's changes, such as {@code -X ours} with {@link FileFavor#OURS}. */
  public RevertOptions mergeOptions(MergeOptions mergeOptions) {
    this.mergeOptions = mergeOptions;
    return this;
  }

  /** How to update the work tree. */
  public RevertOptions checkoutOptions(CheckoutOptions checkoutOptions) {
    this.checkoutOptions = checkoutOptions;
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git2().git_revert_options$allocate(arena);
    Native.check(git2().git_revert_options_init(options, git2().GIT_REVERT_OPTIONS_VERSION()));
    git2().git_revert_options$mainline(options, mainline);
    git2().git_revert_options$merge_opts(options, mergeOptions.toNative(arena));
    git2().git_revert_options$checkout_opts(options, checkoutOptions.toNative(arena));
    return options;
  }
}
