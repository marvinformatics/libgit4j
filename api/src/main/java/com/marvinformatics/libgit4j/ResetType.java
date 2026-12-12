package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * How far {@code git reset} goes ({@code git_reset_t}, git2-rs {@code ResetType}): {@code SOFT}
 * moves the branch only, {@code MIXED} also resets the index, {@code HARD} also the work tree.
 */
public enum ResetType {
  SOFT,
  MIXED,
  HARD;

  int libgit2Value() {
    return switch (this) {
      case SOFT -> git2().GIT_RESET_SOFT();
      case MIXED -> git2().GIT_RESET_MIXED();
      case HARD -> git2().GIT_RESET_HARD();
    };
  }
}
