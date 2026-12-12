package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * The operation a repository is in the middle of, as {@code git status} reports it ({@code
 * git_repository_state_t}, git2-rs {@code RepositoryState}).
 */
public enum RepositoryState {
  CLEAN,
  MERGE,
  REVERT,
  REVERT_SEQUENCE,
  CHERRY_PICK,
  CHERRY_PICK_SEQUENCE,
  BISECT,
  REBASE,
  REBASE_INTERACTIVE,
  REBASE_MERGE,
  APPLY_MAILBOX,
  APPLY_MAILBOX_OR_REBASE;

  int libgit2Value() {
    return switch (this) {
      case CLEAN -> git2().GIT_REPOSITORY_STATE_NONE();
      case MERGE -> git2().GIT_REPOSITORY_STATE_MERGE();
      case REVERT -> git2().GIT_REPOSITORY_STATE_REVERT();
      case REVERT_SEQUENCE -> git2().GIT_REPOSITORY_STATE_REVERT_SEQUENCE();
      case CHERRY_PICK -> git2().GIT_REPOSITORY_STATE_CHERRYPICK();
      case CHERRY_PICK_SEQUENCE -> git2().GIT_REPOSITORY_STATE_CHERRYPICK_SEQUENCE();
      case BISECT -> git2().GIT_REPOSITORY_STATE_BISECT();
      case REBASE -> git2().GIT_REPOSITORY_STATE_REBASE();
      case REBASE_INTERACTIVE -> git2().GIT_REPOSITORY_STATE_REBASE_INTERACTIVE();
      case REBASE_MERGE -> git2().GIT_REPOSITORY_STATE_REBASE_MERGE();
      case APPLY_MAILBOX -> git2().GIT_REPOSITORY_STATE_APPLY_MAILBOX();
      case APPLY_MAILBOX_OR_REBASE -> git2().GIT_REPOSITORY_STATE_APPLY_MAILBOX_OR_REBASE();
    };
  }

  static RepositoryState fromLibgit2(int state) {
    for (RepositoryState value : values()) {
      if (value.libgit2Value() == state) {
        return value;
      }
    }
    throw new IllegalArgumentException("Unknown libgit2 repository state " + state);
  }
}
