package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/** The mode of a tree entry ({@code git_filemode_t}, git2-rs {@code FileMode}). */
public enum FileMode {
  /** {@code 040000}, a directory. */
  TREE,
  /** {@code 100644}, a regular file. */
  BLOB,
  /** {@code 100755}, an executable file. */
  BLOB_EXECUTABLE,
  /** {@code 120000}, a symbolic link whose blob holds the target path. */
  LINK,
  /** {@code 160000}, a submodule's commit. */
  COMMIT,
  /** {@code 000000}, no file, such as the old side of an added file in a diff. */
  UNREADABLE;

  int libgit2Value() {
    return switch (this) {
      case TREE -> git2().GIT_FILEMODE_TREE();
      case BLOB -> git2().GIT_FILEMODE_BLOB();
      case BLOB_EXECUTABLE -> git2().GIT_FILEMODE_BLOB_EXECUTABLE();
      case LINK -> git2().GIT_FILEMODE_LINK();
      case COMMIT -> git2().GIT_FILEMODE_COMMIT();
      case UNREADABLE -> git2().GIT_FILEMODE_UNREADABLE();
    };
  }

  private static final int GROUP_WRITABLE_BLOB = 0100664;

  static FileMode fromLibgit2(int mode) {
    if (mode == GROUP_WRITABLE_BLOB) {
      return BLOB;
    }
    for (FileMode fileMode : values()) {
      if (fileMode.libgit2Value() == mode) {
        return fileMode;
      }
    }
    throw new IllegalArgumentException("unknown git_filemode_t 0" + Integer.toOctalString(mode));
  }
}
