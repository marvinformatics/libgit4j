package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;

/**
 * Options for {@link Repository#checkoutTree}, {@link Repository#checkoutHead}, {@link
 * Repository#checkoutIndex} and {@link Repository#reset} ({@code git_checkout_options}, git2-rs
 * {@code build::CheckoutBuilder}). By default checkout is safe and refuses to overwrite local
 * changes, like {@code git checkout}, and covers every path.
 */
public final class CheckoutOptions {

  private int strategy;
  private boolean force;
  private List<String> paths = List.of();
  private Index baselineIndex;

  /** {@code git checkout --force}: overwrites local changes and untracked files in the way. */
  public CheckoutOptions force(boolean force) {
    this.force = force;
    return this;
  }

  /**
   * {@code git checkout -- <pathspec>...}: only these paths, as {@code fnmatch} pathspecs unless
   * {@link #disablePathspecMatch} is set.
   */
  public CheckoutOptions paths(List<String> paths) {
    this.paths = List.copyOf(paths);
    return this;
  }

  CheckoutOptions baselineIndex(Index baselineIndex) {
    this.baselineIndex = baselineIndex;
    return this;
  }

  /** Reads {@link #paths} as exact file paths rather than pathspecs. */
  public CheckoutOptions disablePathspecMatch(boolean on) {
    return flag(git2().GIT_CHECKOUT_DISABLE_PATHSPEC_MATCH(), on);
  }

  /**
   * {@code git clean -f}: also removes untracked files that are not ignored. Leave {@link #force}
   * unset to keep changes to tracked files, as {@code git clean} does.
   */
  public CheckoutOptions removeUntracked(boolean on) {
    return flag(git2().GIT_CHECKOUT_REMOVE_UNTRACKED(), on);
  }

  /** {@code git clean -fX}: also removes ignored files; with {@link #removeUntracked}, {@code -fx}. */
  public CheckoutOptions removeIgnored(boolean on) {
    return flag(git2().GIT_CHECKOUT_REMOVE_IGNORED(), on);
  }

  /** Writes files missing from the work tree even in a safe checkout. */
  public CheckoutOptions recreateMissing(boolean on) {
    return flag(git2().GIT_CHECKOUT_RECREATE_MISSING(), on);
  }

  /**
   * Lets a safe checkout go ahead when local changes are in the way, keeping those files as they are
   * instead of failing with {@link ErrorCode#CONFLICT}.
   */
  public CheckoutOptions allowConflicts(boolean on) {
    return flag(git2().GIT_CHECKOUT_ALLOW_CONFLICTS(), on);
  }

  /** {@code git checkout --ours}: writes our side of conflicted files rather than conflict markers. */
  public CheckoutOptions useOurs(boolean on) {
    return flag(git2().GIT_CHECKOUT_USE_OURS(), on);
  }

  /** {@code git checkout --theirs}: writes their side of conflicted files rather than conflict markers. */
  public CheckoutOptions useTheirs(boolean on) {
    return flag(git2().GIT_CHECKOUT_USE_THEIRS(), on);
  }

  CheckoutOptions keepIndex() {
    return flag(git2().GIT_CHECKOUT_DONT_UPDATE_INDEX(), true);
  }

  private CheckoutOptions flag(int flag, boolean on) {
    strategy = on ? strategy | flag : strategy & ~flag;
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git2().git_checkout_options$allocate(arena);
    Native.check(
        git2().git_checkout_options_init(options, git2().GIT_CHECKOUT_OPTIONS_VERSION()));
    git2().git_checkout_options$checkout_strategy(
        options, strategy | (force ? git2().GIT_CHECKOUT_FORCE() : git2().GIT_CHECKOUT_SAFE()));
    if (!paths.isEmpty()) {
      git2().git_checkout_options$paths(options, Native.allocateGitStrarrayOrNull(arena, paths));
    }
    if (baselineIndex != null) {
      git2().git_checkout_options$baseline_index(options, baselineIndex.requireOpenPointer());
    }
    return options;
  }
}
