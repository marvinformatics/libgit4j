package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;

/**
 * The hash algorithm a repository uses for object ids, as chosen by {@code git init
 * --object-format=<format>} and reported by {@code git rev-parse --show-object-format}.
 *
 * <p>Corresponds to libgit2's {@code git_oid_t}.
 */
public enum ObjectFormat {
  /** SHA-1: 20-byte ids written as 40 hex characters. The default for new repositories. */
  SHA1(20),
  /** SHA-256: 32-byte ids written as 64 hex characters. */
  SHA256(32);

  private final int idByteLength;

  ObjectFormat(int idByteLength) {
    this.idByteLength = idByteLength;
  }

  /**
   * Returns the length of an id in bytes.
   *
   * @return 20 for SHA-1, 32 for SHA-256
   */
  public int idByteLength() {
    return idByteLength;
  }

  /**
   * Returns the length of an id in hex characters.
   *
   * @return 40 for SHA-1, 64 for SHA-256
   */
  public int hexLength() {
    return idByteLength * 2;
  }

  int toOidType() {
    return this == SHA1 ? git2().GIT_OID_SHA1() : git2().GIT_OID_SHA256();
  }

  static ObjectFormat fromOidType(int oidType) {
    if (oidType == git2().GIT_OID_SHA1()) {
      return SHA1;
    }
    if (oidType == git2().GIT_OID_SHA256()) {
      return SHA256;
    }
    throw new IllegalArgumentException("Unknown libgit2 object id type " + oidType);
  }

  static ObjectFormat fromHexLength(int hexLength) {
    for (ObjectFormat format : values()) {
      if (format.hexLength() == hexLength) {
        return format;
      }
    }
    throw new IllegalArgumentException(
        "An object id has 40 (SHA-1) or 64 (SHA-256) hex characters, not " + hexLength);
  }
}
