package com.marvinformatics.libgit4j;

import com.marvinformatics.libgit4j.internal.ffi.git2_h;

/** The kind of a git object, as printed by {@code git cat-file -t}. Corresponds to libgit2's {@code git_object_t}. */
public enum ObjectType {
  COMMIT,
  TREE,
  BLOB,
  TAG;

  int libgit2Value() {
    return switch (this) {
      case COMMIT -> git2_h.GIT_OBJECT_COMMIT();
      case TREE -> git2_h.GIT_OBJECT_TREE();
      case BLOB -> git2_h.GIT_OBJECT_BLOB();
      case TAG -> git2_h.GIT_OBJECT_TAG();
    };
  }

  static ObjectType fromLibgit2(int value) {
    for (ObjectType type : values()) {
      if (type.libgit2Value() == value) {
        return type;
      }
    }
    throw new IllegalArgumentException("Unknown libgit2 object type " + value);
  }
}
