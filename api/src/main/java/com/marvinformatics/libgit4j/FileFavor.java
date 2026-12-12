package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * How a merge settles a file whose changes overlap ({@code git_merge_file_favor_t}, git2-rs {@code
 * FileFavor}).
 */
public enum FileFavor {
  /** Records a conflict in the index and writes conflict markers, as git does by default. */
  NORMAL,
  /** {@code -X ours}: takes our side of each conflicting hunk. */
  OURS,
  /** {@code -X theirs}: takes their side of each conflicting hunk. */
  THEIRS,
  /** {@code git merge-file --union}, as the {@code merge=union} attribute does: keeps the lines of both sides. */
  UNION;

  int libgit2Value() {
    return switch (this) {
      case NORMAL -> git2().GIT_MERGE_FILE_FAVOR_NORMAL();
      case OURS -> git2().GIT_MERGE_FILE_FAVOR_OURS();
      case THEIRS -> git2().GIT_MERGE_FILE_FAVOR_THEIRS();
      case UNION -> git2().GIT_MERGE_FILE_FAVOR_UNION();
    };
  }
}
