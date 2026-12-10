package com.marvinformatics.libgit4j;

import com.marvinformatics.libgit4j.internal.ffi.git2_h;

/**
 * Which tags a fetch downloads, like {@code git fetch}'s default tag following, {@code --no-tags}
 * and {@code --tags}. Corresponds to libgit2's {@code git_remote_autotag_option_t}.
 */
public enum Tags {
  /** Download tags that point at fetched commits; git's default. */
  AUTO,
  /** Download no tags, like {@code --no-tags}. */
  NONE,
  /** Download every tag, like {@code --tags}. */
  ALL;

  int libgit2Value() {
    return switch (this) {
      case AUTO -> git2_h.GIT_REMOTE_DOWNLOAD_TAGS_AUTO();
      case NONE -> git2_h.GIT_REMOTE_DOWNLOAD_TAGS_NONE();
      case ALL -> git2_h.GIT_REMOTE_DOWNLOAD_TAGS_ALL();
    };
  }
}
