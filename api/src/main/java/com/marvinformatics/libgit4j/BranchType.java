package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * Local branches under {@code refs/heads/} or remote-tracking branches under {@code refs/remotes/}
 * ({@code git_branch_t}, git2-rs {@code BranchType}).
 */
public enum BranchType {
  LOCAL,
  REMOTE;

  int libgit2Value() {
    return switch (this) {
      case LOCAL -> git2().GIT_BRANCH_LOCAL();
      case REMOTE -> git2().GIT_BRANCH_REMOTE();
    };
  }

  static int libgit2ValueOrAll(BranchType type) {
    return type == null ? git2().GIT_BRANCH_ALL() : type.libgit2Value();
  }

  static BranchType fromLibgit2(int libgit2BranchType) {
    return libgit2BranchType == git2().GIT_BRANCH_LOCAL() ? LOCAL : REMOTE;
  }
}
