package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;

/**
 * Options for {@link Repository#stashSave} ({@code git_stash_save_options}, git2-rs {@code
 * StashSaveOptions}). By default it is {@code git stash push}: it saves staged and unstaged changes to
 * tracked files, with git's {@code WIP on <branch>} message, and resets the index and work tree to
 * HEAD.
 */
public final class StashSaveOptions {

  private String message;
  private boolean keepIndex;
  private boolean includeUntracked;
  private boolean includeIgnored;
  private boolean keepAll;
  private List<String> paths = List.of();

  /** {@code -m <message>}: saved as {@code On <branch>: <message>}. */
  public StashSaveOptions message(String message) {
    this.message = message;
    return this;
  }

  /** {@code --keep-index}: leaves staged changes in the index and work tree. */
  public StashSaveOptions keepIndex(boolean keepIndex) {
    this.keepIndex = keepIndex;
    return this;
  }

  /** {@code --include-untracked}: also saves untracked files, then removes them. */
  public StashSaveOptions includeUntracked(boolean includeUntracked) {
    this.includeUntracked = includeUntracked;
    return this;
  }

  /** Also saves ignored files, then removes them; with {@link #includeUntracked}, {@code --all}. */
  public StashSaveOptions includeIgnored(boolean includeIgnored) {
    this.includeIgnored = includeIgnored;
    return this;
  }

  /** Saves the changes but leaves the index and work tree as they are, like {@code git stash store}. */
  public StashSaveOptions keepAll(boolean keepAll) {
    this.keepAll = keepAll;
    return this;
  }

  /**
   * {@code git stash push -- <pathspec>...}: saves only changes to matching tracked paths and
   * resets only those. Cannot be combined with {@link #includeUntracked} or {@link
   * #includeIgnored}, since libgit2 would stash every such file.
   */
  public StashSaveOptions paths(List<String> paths) {
    this.paths = List.copyOf(paths);
    return this;
  }

  MemorySegment toNative(Arena arena, Signature stasher) {
    if (!paths.isEmpty() && (includeUntracked || includeIgnored)) {
      throw new IllegalArgumentException(
          "libgit2 stashes every untracked or ignored file whatever the paths, so they cannot be combined");
    }
    MemorySegment options = git2().git_stash_save_options$allocate(arena);
    Native.check(git2().git_stash_save_options_init(options, git2().GIT_STASH_SAVE_OPTIONS_VERSION()));
    int flags = git2().GIT_STASH_DEFAULT();
    if (keepIndex) {
      flags |= git2().GIT_STASH_KEEP_INDEX();
    }
    if (includeUntracked) {
      flags |= git2().GIT_STASH_INCLUDE_UNTRACKED();
    }
    if (includeIgnored) {
      flags |= git2().GIT_STASH_INCLUDE_IGNORED();
    }
    if (keepAll || !paths.isEmpty()) {
      flags |= git2().GIT_STASH_KEEP_ALL();
    }
    git2().git_stash_save_options$flags(options, flags);
    git2().git_stash_save_options$stasher(options, stasher.toNativeFreedWith(arena));
    git2().git_stash_save_options$message(options, Native.allocateOrNull(arena, message));
    if (!paths.isEmpty()) {
      git2().git_stash_save_options$paths(options, Native.allocateGitStrarrayOrNull(arena, paths));
    }
    return options;
  }

  void resetStashedPaths(Repository repository) {
    if (paths.isEmpty() || keepAll) {
      return;
    }
    CheckoutOptions reset = new CheckoutOptions().force(true).paths(paths);
    if (keepIndex) {
      repository.checkoutIndex(null, reset);
    } else {
      repository.checkoutHead(reset);
    }
  }
}
