package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * The operation a repository is in the middle of, as {@code git status} reports it ({@code
 * git_repository_state_t}, git2-rs {@code RepositoryState}).
 */
public enum RepositoryState {
  /** No operation in progress. */
  CLEAN,
  /** A merge stopped before its commit: {@code MERGE_HEAD} exists. */
  MERGE,
  /** {@code git revert} of one commit stopped: {@code REVERT_HEAD} exists. */
  REVERT,
  /** {@code git revert} of several commits stopped, with more in the sequencer. */
  REVERT_SEQUENCE,
  /** {@code git cherry-pick} of one commit stopped: {@code CHERRY_PICK_HEAD} exists. */
  CHERRY_PICK,
  /** {@code git cherry-pick} of several commits stopped, with more in the sequencer. */
  CHERRY_PICK_SEQUENCE,
  /** {@code git bisect} is running: {@code BISECT_LOG} exists. */
  BISECT,
  /** A {@code git rebase} of the apply backend stopped: {@code rebase-apply/rebasing} exists. */
  REBASE,
  /** {@code git rebase -i} stopped: {@code rebase-merge/interactive} exists. */
  REBASE_INTERACTIVE,
  /** A {@code git rebase} of the merge backend stopped, as libgit2's rebase leaves it: {@code rebase-merge} exists. */
  REBASE_MERGE,
  /** {@code git am} stopped: {@code rebase-apply/applying} exists. */
  APPLY_MAILBOX,
  /** {@code git am} or a rebase stopped in {@code rebase-apply} and it is unclear which. */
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
