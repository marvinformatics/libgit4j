package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;

/**
 * The kind of a git object, as printed by {@code git cat-file -t}. Corresponds to libgit2's {@code
 * git_object_t}.
 */
public enum ObjectType {
  /** A commit. */
  COMMIT,
  /** A tree: a directory listing. */
  TREE,
  /** A blob: file contents. */
  BLOB,
  /** An annotated tag. */
  TAG;

  int libgit2Value() {
    return switch (this) {
      case COMMIT -> git2().GIT_OBJECT_COMMIT();
      case TREE -> git2().GIT_OBJECT_TREE();
      case BLOB -> git2().GIT_OBJECT_BLOB();
      case TAG -> git2().GIT_OBJECT_TAG();
    };
  }

  static ObjectType fromLibgit2(int libgit2ObjectType) {
    for (ObjectType type : values()) {
      if (type.libgit2Value() == libgit2ObjectType) {
        return type;
      }
    }
    throw new IllegalArgumentException("Unknown libgit2 object type " + libgit2ObjectType);
  }
}
