package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/** How a file changed in a {@link Diff}, as {@code git diff --name-status} shows it ({@code git_delta_t}, git2-rs {@code Delta}). */
public enum Delta {
  UNMODIFIED,
  ADDED,
  DELETED,
  MODIFIED,
  RENAMED,
  COPIED,
  IGNORED,
  UNTRACKED,
  TYPECHANGE,
  UNREADABLE,
  CONFLICTED;

  int libgit2Value() {
    return switch (this) {
      case UNMODIFIED -> git2().GIT_DELTA_UNMODIFIED();
      case ADDED -> git2().GIT_DELTA_ADDED();
      case DELETED -> git2().GIT_DELTA_DELETED();
      case MODIFIED -> git2().GIT_DELTA_MODIFIED();
      case RENAMED -> git2().GIT_DELTA_RENAMED();
      case COPIED -> git2().GIT_DELTA_COPIED();
      case IGNORED -> git2().GIT_DELTA_IGNORED();
      case UNTRACKED -> git2().GIT_DELTA_UNTRACKED();
      case TYPECHANGE -> git2().GIT_DELTA_TYPECHANGE();
      case UNREADABLE -> git2().GIT_DELTA_UNREADABLE();
      case CONFLICTED -> git2().GIT_DELTA_CONFLICTED();
    };
  }

  static Delta fromLibgit2(int status) {
    for (Delta delta : values()) {
      if (delta.libgit2Value() == status) {
        return delta;
      }
    }
    throw new IllegalArgumentException("unknown git_delta_t " + status);
  }
}
