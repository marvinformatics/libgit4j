package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.util.EnumSet;
import java.util.Set;

/**
 * How a file differs, as {@code git status --porcelain} reports it ({@code git_status_t}, git2-rs
 * {@code Status}): {@code INDEX_*} compares {@code HEAD} with the index, {@code WORKTREE_*} the
 * index with the working tree.
 */
public enum Status {
  INDEX_NEW,
  INDEX_MODIFIED,
  INDEX_DELETED,
  INDEX_RENAMED,
  INDEX_TYPECHANGE,
  WORKTREE_NEW,
  WORKTREE_MODIFIED,
  WORKTREE_DELETED,
  WORKTREE_TYPECHANGE,
  WORKTREE_RENAMED,
  WORKTREE_UNREADABLE,
  IGNORED,
  CONFLICTED;

  int libgit2Value() {
    return switch (this) {
      case INDEX_NEW -> git2().GIT_STATUS_INDEX_NEW();
      case INDEX_MODIFIED -> git2().GIT_STATUS_INDEX_MODIFIED();
      case INDEX_DELETED -> git2().GIT_STATUS_INDEX_DELETED();
      case INDEX_RENAMED -> git2().GIT_STATUS_INDEX_RENAMED();
      case INDEX_TYPECHANGE -> git2().GIT_STATUS_INDEX_TYPECHANGE();
      case WORKTREE_NEW -> git2().GIT_STATUS_WORKDIR_NEW();
      case WORKTREE_MODIFIED -> git2().GIT_STATUS_WORKDIR_MODIFIED();
      case WORKTREE_DELETED -> git2().GIT_STATUS_WORKDIR_DELETED();
      case WORKTREE_TYPECHANGE -> git2().GIT_STATUS_WORKDIR_TYPECHANGE();
      case WORKTREE_RENAMED -> git2().GIT_STATUS_WORKDIR_RENAMED();
      case WORKTREE_UNREADABLE -> git2().GIT_STATUS_WORKDIR_UNREADABLE();
      case IGNORED -> git2().GIT_STATUS_IGNORED();
      case CONFLICTED -> git2().GIT_STATUS_CONFLICTED();
    };
  }

  static Set<Status> fromLibgit2(int flags) {
    Set<Status> statuses = EnumSet.noneOf(Status.class);
    for (Status status : values()) {
      if ((flags & status.libgit2Value()) != 0) {
        statuses.add(status);
      }
    }
    return statuses;
  }
}
