package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * What a step of a rebase does ({@code git_rebase_operation_t}, git2-rs {@code RebaseOperationType}),
 * as in a {@code git rebase -i} todo list. A rebase libgit2 plans itself only picks.
 */
public enum RebaseOperationType {
  /** Applies the commit as it is. */
  PICK,
  /** Applies the commit, then lets the caller change its message. */
  REWORD,
  /** Applies the commit, then stops for the caller to amend it. */
  EDIT,
  /** Folds the commit into the previous one, keeping both messages. */
  SQUASH,
  /** Folds the commit into the previous one, dropping its message. */
  FIXUP,
  /** Runs {@link RebaseOperation#exec()} instead of applying a commit. */
  EXEC;

  static RebaseOperationType fromLibgit2(int value) {
    for (RebaseOperationType type : values()) {
      if (type.libgit2Value() == value) {
        return type;
      }
    }
    throw new IllegalStateException("Unknown rebase operation type " + value);
  }

  int libgit2Value() {
    return switch (this) {
      case PICK -> git2().GIT_REBASE_OPERATION_PICK();
      case REWORD -> git2().GIT_REBASE_OPERATION_REWORD();
      case EDIT -> git2().GIT_REBASE_OPERATION_EDIT();
      case SQUASH -> git2().GIT_REBASE_OPERATION_SQUASH();
      case FIXUP -> git2().GIT_REBASE_OPERATION_FIXUP();
      case EXEC -> git2().GIT_REBASE_OPERATION_EXEC();
    };
  }
}
