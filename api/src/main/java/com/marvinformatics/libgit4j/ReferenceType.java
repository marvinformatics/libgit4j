package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * Whether a reference holds an object id or names another reference, as {@code HEAD} usually does
 * ({@code git_reference_t}, git2-rs {@code ReferenceType}).
 */
public enum ReferenceType {
  DIRECT,
  SYMBOLIC;

  static ReferenceType fromLibgit2(int libgit2ReferenceType) {
    if (libgit2ReferenceType == git2().GIT_REFERENCE_DIRECT()) {
      return DIRECT;
    }
    if (libgit2ReferenceType == git2().GIT_REFERENCE_SYMBOLIC()) {
      return SYMBOLIC;
    }
    throw new IllegalArgumentException("Unknown libgit2 reference type " + libgit2ReferenceType);
  }
}
