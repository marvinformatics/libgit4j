package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * The {@code merge.ff} setting a merge analysis reports ({@code git_merge_preference_t}, git2-rs
 * {@code MergePreference}).
 */
public enum MergePreference {
  /** No preference: fast-forward when possible, else merge. */
  NONE,
  /** {@code merge.ff=false}: always create a merge commit. */
  NO_FASTFORWARD,
  /** {@code merge.ff=only}: refuse anything but a fast-forward. */
  FASTFORWARD_ONLY;

  static MergePreference fromLibgit2(int preference) {
    if (preference == git2().GIT_MERGE_PREFERENCE_NO_FASTFORWARD()) {
      return NO_FASTFORWARD;
    }
    if (preference == git2().GIT_MERGE_PREFERENCE_FASTFORWARD_ONLY()) {
      return FASTFORWARD_ONLY;
    }
    return NONE;
  }
}
