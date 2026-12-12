package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * Which tags a fetch downloads ({@code git_remote_autotag_option_t}): {@code AUTO}, git's default,
 * follows tags pointing at fetched commits; {@code NONE} is {@code --no-tags}; {@code ALL} is {@code
 * --tags}.
 */
public enum Tags {
  AUTO,
  NONE,
  ALL;

  int libgit2Value() {
    return switch (this) {
      case AUTO -> git2().GIT_REMOTE_DOWNLOAD_TAGS_AUTO();
      case NONE -> git2().GIT_REMOTE_DOWNLOAD_TAGS_NONE();
      case ALL -> git2().GIT_REMOTE_DOWNLOAD_TAGS_ALL();
    };
  }

  static Tags fromLibgit2Value(int value) {
    if (value == git2().GIT_REMOTE_DOWNLOAD_TAGS_NONE()) {
      return NONE;
    }
    return value == git2().GIT_REMOTE_DOWNLOAD_TAGS_ALL() ? ALL : AUTO;
  }
}
