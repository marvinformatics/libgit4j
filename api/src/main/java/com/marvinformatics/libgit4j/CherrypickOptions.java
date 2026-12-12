package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * Options for {@link Repository#cherrypick} ({@code git_cherrypick_options}, git2-rs {@code
 * CherrypickOptions}). By default it picks a commit with one parent, with {@link MergeOptions} and
 * {@link CheckoutOptions} defaults, like {@code git cherry-pick --no-commit}.
 */
public final class CherrypickOptions {

  private int mainline;
  private MergeOptions mergeOptions = new MergeOptions();
  private CheckoutOptions checkoutOptions = new CheckoutOptions();

  /**
   * {@code -m <parent>}: for a merge commit, the 1-based number of the parent whose side the pick
   * keeps; {@code 0}, the default, for a commit that is not a merge.
   *
   * @throws IllegalArgumentException if {@code parent} is negative
   */
  public CherrypickOptions mainline(int parent) {
    this.mainline = Mainline.check(parent);
    return this;
  }

  /** How to merge the commit's changes, such as {@code -X theirs} with {@link FileFavor#THEIRS}. */
  public CherrypickOptions mergeOptions(MergeOptions mergeOptions) {
    this.mergeOptions = mergeOptions;
    return this;
  }

  /** How to update the work tree. */
  public CherrypickOptions checkoutOptions(CheckoutOptions checkoutOptions) {
    this.checkoutOptions = checkoutOptions;
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git2().git_cherrypick_options$allocate(arena);
    Native.check(git2().git_cherrypick_options_init(options, git2().GIT_CHERRYPICK_OPTIONS_VERSION()));
    git2().git_cherrypick_options$mainline(options, mainline);
    git2().git_cherrypick_options$merge_opts(options, mergeOptions.toNative(arena));
    git2().git_cherrypick_options$checkout_opts(options, checkoutOptions.toNative(arena));
    return options;
  }
}
