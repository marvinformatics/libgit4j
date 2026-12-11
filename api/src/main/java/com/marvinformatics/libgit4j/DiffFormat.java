package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/** The text {@link Diff#toText} prints ({@code git_diff_format_t}, git2-rs {@code DiffFormat}). */
public enum DiffFormat {
  /** {@code git diff}: headers and hunks. */
  PATCH,
  /** The {@code diff --git} headers only. */
  PATCH_HEADER,
  /** {@code git diff --raw}. */
  RAW,
  /** {@code git diff --name-only}. */
  NAME_ONLY,
  /** {@code git diff --name-status}. */
  NAME_STATUS,
  /** The input of {@code git patch-id}. */
  PATCH_ID;

  int libgit2Value() {
    return switch (this) {
      case PATCH -> git2().GIT_DIFF_FORMAT_PATCH();
      case PATCH_HEADER -> git2().GIT_DIFF_FORMAT_PATCH_HEADER();
      case RAW -> git2().GIT_DIFF_FORMAT_RAW();
      case NAME_ONLY -> git2().GIT_DIFF_FORMAT_NAME_ONLY();
      case NAME_STATUS -> git2().GIT_DIFF_FORMAT_NAME_STATUS();
      case PATCH_ID -> git2().GIT_DIFF_FORMAT_PATCH_ID();
    };
  }
}
