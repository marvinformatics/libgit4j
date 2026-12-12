package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/** Where {@link Repository#apply} applies a patch ({@code git_apply_location_t}, git2-rs {@code ApplyLocation}). */
public enum ApplyLocation {
  /** {@code git apply}: the work tree only. */
  WORK_TREE,
  /** {@code git apply --cached}: the index only. */
  INDEX,
  /** {@code git apply --index}: both, which must agree before the patch applies. */
  BOTH;

  int libgit2Value() {
    return switch (this) {
      case WORK_TREE -> git2().GIT_APPLY_LOCATION_WORKDIR();
      case INDEX -> git2().GIT_APPLY_LOCATION_INDEX();
      case BOTH -> git2().GIT_APPLY_LOCATION_BOTH();
    };
  }
}
