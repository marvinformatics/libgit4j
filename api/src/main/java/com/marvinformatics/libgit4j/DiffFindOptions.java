package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * Options for {@link Diff#findSimilar(DiffFindOptions)} ({@code git_diff_find_options}, git2-rs
 * {@code DiffFindOptions}). With nothing set it follows {@code diff.renames}, like {@code git
 * diff}: renames by default, copies when it is {@code copies}.
 */
public final class DiffFindOptions {

  private int flags;
  private Integer renameThreshold;
  private Integer copyThreshold;
  private Long renameLimit;

  /** {@code -M}: pairs deleted and added files with similar content. */
  public DiffFindOptions renames(boolean renames) {
    return flag(git2().GIT_DIFF_FIND_RENAMES(), renames);
  }

  /** {@code -C}: finds copies from files modified in the same diff. */
  public DiffFindOptions copies(boolean copies) {
    return flag(git2().GIT_DIFF_FIND_COPIES(), copies);
  }

  /** {@code --find-copies-harder}: also copies from unmodified files, which the diff must include. */
  public DiffFindOptions copiesFromUnmodified(boolean copiesFromUnmodified) {
    return flag(git2().GIT_DIFF_FIND_COPIES_FROM_UNMODIFIED(), copiesFromUnmodified);
  }

  /** Treats untracked files as rename and copy targets. */
  public DiffFindOptions forUntracked(boolean forUntracked) {
    return flag(git2().GIT_DIFF_FIND_FOR_UNTRACKED(), forUntracked);
  }

  /** {@code -B}: splits heavily rewritten files into a delete and an add. */
  public DiffFindOptions breakRewrites(boolean breakRewrites) {
    return flag(git2().GIT_DIFF_FIND_AND_BREAK_REWRITES(), breakRewrites);
  }

  /** Pairs only files with identical content, without reading any. */
  public DiffFindOptions exactMatchOnly(boolean exactMatchOnly) {
    return flag(git2().GIT_DIFF_FIND_EXACT_MATCH_ONLY(), exactMatchOnly);
  }

  /**
   * {@code -M<n>%}: the similarity a rename needs, {@code 50} by default.
   *
   * @throws IllegalArgumentException unless it is {@code 1} to {@code 100}; libgit2 reads {@code 0} as the default
   */
  public DiffFindOptions renameThreshold(int renameThreshold) {
    this.renameThreshold = percentage("renameThreshold", renameThreshold);
    return this;
  }

  /**
   * {@code -C<n>%}: the similarity a copy needs, {@code 50} by default.
   *
   * @throws IllegalArgumentException unless it is {@code 1} to {@code 100}; libgit2 reads {@code 0} as the default
   */
  public DiffFindOptions copyThreshold(int copyThreshold) {
    this.copyThreshold = percentage("copyThreshold", copyThreshold);
    return this;
  }

  private static int percentage(String name, int value) {
    if (value < 1 || value > 100) {
      throw new IllegalArgumentException(name + " must be 1 to 100, not " + value);
    }
    return value;
  }

  /** {@code -l<n>}: gives up on inexact renames past this many candidates, {@code diff.renameLimit}. */
  public DiffFindOptions renameLimit(long renameLimit) {
    this.renameLimit = renameLimit;
    return this;
  }

  private DiffFindOptions flag(int flag, boolean on) {
    flags = on ? flags | flag : flags & ~flag;
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git2().git_diff_find_options$allocate(arena);
    Native.check(git2().git_diff_find_options_init(options, git2().GIT_DIFF_FIND_OPTIONS_VERSION()));
    git2().git_diff_find_options$flags(options, flags);
    if (renameThreshold != null) {
      git2().git_diff_find_options$rename_threshold(options, renameThreshold.shortValue());
    }
    if (copyThreshold != null) {
      git2().git_diff_find_options$copy_threshold(options, copyThreshold.shortValue());
    }
    if (renameLimit != null) {
      git2().git_diff_find_options$rename_limit(options, renameLimit);
    }
    return options;
  }
}
