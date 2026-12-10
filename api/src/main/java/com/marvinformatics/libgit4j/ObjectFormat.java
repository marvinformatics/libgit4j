package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.util.Locale;

/**
 * The hash a repository uses for object ids, as in {@code git init --object-format=<format>} ({@code
 * git_oid_t}). SHA-1, the default for new repositories, has 20-byte ids; SHA-256 has 32-byte ids.
 */
public enum ObjectFormat {
  SHA1(20),
  SHA256(32);

  private final int idByteLength;

  ObjectFormat(int idByteLength) {
    this.idByteLength = idByteLength;
  }

  public int idByteLength() {
    return idByteLength;
  }

  public int hexLength() {
    return idByteLength * 2;
  }

  /** git's name, as in {@code --object-format}: {@code sha1} or {@code sha256}. */
  @Override
  public String toString() {
    return name().toLowerCase(Locale.ROOT);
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
