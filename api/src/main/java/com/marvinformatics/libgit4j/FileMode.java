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
  COMMIT;

  int libgit2Value() {
    return switch (this) {
      case TREE -> git2().GIT_FILEMODE_TREE();
      case BLOB -> git2().GIT_FILEMODE_BLOB();
      case BLOB_EXECUTABLE -> git2().GIT_FILEMODE_BLOB_EXECUTABLE();
      case LINK -> git2().GIT_FILEMODE_LINK();
      case COMMIT -> git2().GIT_FILEMODE_COMMIT();
    };
  }
}
