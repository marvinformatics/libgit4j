package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * Options for {@link Repository#merge}, {@link Repository#mergeCommits} and {@link
 * Repository#mergeTrees} ({@code git_merge_options}, git2-rs {@code MergeOptions}). By default a
 * merge detects renames and records conflicts, like {@code git merge}.
 */
public final class MergeOptions {

  private boolean findRenames = true;
  private boolean failOnConflict;
  private FileFavor fileFavor = FileFavor.NORMAL;

  /** {@code -X no-renames} when false: treats a renamed file as a delete and an add. */
  public MergeOptions findRenames(boolean on) {
    this.findRenames = on;
    return this;
  }

  /**
   * Stops at the first conflict with {@link ErrorCode#MERGE_CONFLICT} instead of recording it, to
   * test whether a merge is clean.
   */
  public MergeOptions failOnConflict(boolean on) {
    this.failOnConflict = on;
    return this;
  }

  /** How to settle overlapping changes to a file; {@link FileFavor#NORMAL} records a conflict. */
  public MergeOptions fileFavor(FileFavor fileFavor) {
    this.fileFavor = fileFavor;
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git2().git_merge_options$allocate(arena);
    Native.check(git2().git_merge_options_init(options, git2().GIT_MERGE_OPTIONS_VERSION()));
    int flags = 0;
    if (findRenames) {
      flags |= git2().GIT_MERGE_FIND_RENAMES();
    }
    if (failOnConflict) {
      flags |= git2().GIT_MERGE_FAIL_ON_CONFLICT();
    }
    git2().git_merge_options$flags(options, flags);
    git2().git_merge_options$file_favor(options, fileFavor.libgit2Value());
    return options;
  }
}
