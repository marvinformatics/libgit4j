package com.marvinformatics.libgit4j;

import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * An immutable object id: the SHA-1 or SHA-256 hash that names a commit, tree, blob or tag.
 *
 * <p>The {@link ObjectFormat} is part of the id, so a SHA-1 id never equals a SHA-256 id. Corresponds
 * to libgit2's {@code git_oid} and git2-rs {@code Oid}.
 */
public final class Oid {

  private static final Pattern FULL_HEX = Pattern.compile("[0-9a-fA-F]{40}|[0-9a-fA-F]{64}");
  private static final HexFormat HEX = HexFormat.of();

  private final ObjectFormat format;
  private final String hex;

  private Oid(ObjectFormat format, String hex) {
    this.format = format;
    this.hex = hex;
  }

  /**
   * Parses a full object id. The object format follows from the length: 40 hex characters are SHA-1,
   * 64 are SHA-256. Abbreviated ids are not accepted here; resolve them with {@link
   * Repository#revParse(String)}.
   *
   * @throws IllegalArgumentException if {@code hex} is not 40 or 64 hex characters
   */
  public static Oid fromString(String hex) {
    if (!isHex(hex)) {
      throw new IllegalArgumentException(
          "Not a full object id (40 or 64 hex characters): " + hex);
    }
    return new Oid(ObjectFormat.fromHexLength(hex.length()), hex.toLowerCase(Locale.ROOT));
  }

  /**
   * Returns whether {@code value} is a full object id: exactly 40 (SHA-1) or 64 (SHA-256) hex
   * characters, in either case. Returns {@code false} for {@code null} and for abbreviated ids.
   */
  public static boolean isHex(String value) {
    return value != null && FULL_HEX.matcher(value).matches();
  }

  /** Returns the object format, which decides the id's length. */
  public ObjectFormat format() {
    return format;
  }

  /** Returns the raw id bytes: 20 for SHA-1, 32 for SHA-256. */
  public byte[] toBytes() {
    return HEX.parseHex(hex);
  }

  /**
   * Returns the first {@code length} hex characters of the id, like {@code git rev-parse
   * --short=<length>} without the uniqueness check.
   *
   * @throws IllegalArgumentException if {@code length} is not between 4 and the full hex length
   */
  public String abbrev(int length) {
    if (length < 4 || length > hex.length()) {
      throw new IllegalArgumentException(
          "Abbreviation length must be between 4 and " + hex.length() + ": " + length);
    }
    return hex.substring(0, length);
  }

  /** Returns the full id as lowercase hex, 40 or 64 characters. */
  @Override
  public String toString() {
    return hex;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof Oid oid && oid.format == format && oid.hex.equals(hex);
  }

  @Override
  public int hashCode() {
    return hex.hashCode();
  }
}
