package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * The stages {@link Repository#stashApply} and {@link Repository#stashPop} go through ({@code
 * git_stash_apply_progress_t}, git2-rs {@code StashApplyProgress}), reported in this order to
 * {@link StashApplyOptions#progress}.
 */
public enum StashApplyProgress {
  LOADING_STASH,
  ANALYZE_INDEX,
  ANALYZE_MODIFIED,
  ANALYZE_UNTRACKED,
  CHECKOUT_UNTRACKED,
  CHECKOUT_MODIFIED,
  DONE;

  static StashApplyProgress fromLibgit2(int value) {
    for (StashApplyProgress progress : values()) {
      if (progress.libgit2Value() == value) {
        return progress;
      }
    }
    throw new IllegalStateException("Unknown stash apply progress " + value);
  }

  int libgit2Value() {
    return switch (this) {
      case LOADING_STASH -> git2().GIT_STASH_APPLY_PROGRESS_LOADING_STASH();
      case ANALYZE_INDEX -> git2().GIT_STASH_APPLY_PROGRESS_ANALYZE_INDEX();
      case ANALYZE_MODIFIED -> git2().GIT_STASH_APPLY_PROGRESS_ANALYZE_MODIFIED();
      case ANALYZE_UNTRACKED -> git2().GIT_STASH_APPLY_PROGRESS_ANALYZE_UNTRACKED();
      case CHECKOUT_UNTRACKED -> git2().GIT_STASH_APPLY_PROGRESS_CHECKOUT_UNTRACKED();
      case CHECKOUT_MODIFIED -> git2().GIT_STASH_APPLY_PROGRESS_CHECKOUT_MODIFIED();
      case DONE -> git2().GIT_STASH_APPLY_PROGRESS_DONE();
    };
  }
}
