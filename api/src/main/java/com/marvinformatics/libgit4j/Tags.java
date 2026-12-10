package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;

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
      case AUTO -> git2().GIT_REMOTE_DOWNLOAD_TAGS_AUTO();
      case NONE -> git2().GIT_REMOTE_DOWNLOAD_TAGS_NONE();
      case ALL -> git2().GIT_REMOTE_DOWNLOAD_TAGS_ALL();
    };
  }
}
