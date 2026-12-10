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

  private static final Pattern FULL_HEX_PATTERN = Pattern.compile("[0-9a-fA-F]{40}|[0-9a-fA-F]{64}");
  private static final HexFormat HEX_FORMAT = HexFormat.of();

  private final ObjectFormat objectFormat;
  private final String hex;

  private Oid(ObjectFormat objectFormat, String hex) {
    this.objectFormat = objectFormat;
    this.hex = hex;
  }

  /**
   * Parses a full object id. The object format follows from the length: 40 hex characters are SHA-1,
   * 64 are SHA-256. Abbreviated ids are not accepted here; resolve them with {@link
   * Repository#revParse(String)}.
   *
   * @param hex the id as 40 or 64 hex characters, in either case
   * @return the id
   * @throws IllegalArgumentException if {@code hex} is not 40 or 64 hex characters
   */
  public static Oid fromString(String hex) {
    if (!isFullObjectId(hex)) {
      throw new IllegalArgumentException(
          "Not a full object id (40 or 64 hex characters): " + hex);
    }
    return new Oid(ObjectFormat.fromHexLength(hex.length()), hex.toLowerCase(Locale.ROOT));
  }

  /**
   * Returns whether {@code candidateHex} is a full object id: exactly 40 (SHA-1) or 64 (SHA-256) hex
   * characters, in either case.
   *
   * @param candidateHex the text to check; may be {@code null}
   * @return {@code false} for {@code null}, abbreviated ids and anything else that is not a full id
   */
  public static boolean isFullObjectId(String candidateHex) {
    return candidateHex != null && FULL_HEX_PATTERN.matcher(candidateHex).matches();
  }

  /**
   * Returns the object format, which decides the id's length, like {@code --object-format}.
   *
   * @return {@link ObjectFormat#SHA1} or {@link ObjectFormat#SHA256}
   */
  public ObjectFormat objectFormat() {
    return objectFormat;
  }

  /**
   * Returns the raw id bytes.
   *
   * @return 20 bytes for SHA-1, 32 for SHA-256; a new array
   */
  public byte[] toBytes() {
    return HEX_FORMAT.parseHex(hex);
  }

  /**
   * Returns the first {@code length} hex characters of the id, like {@code git rev-parse
   * --short=<length>} without the uniqueness check.
   *
   * @param length how many hex characters to keep
   * @return the abbreviated id
   * @throws IllegalArgumentException if {@code length} is not between 4 and the full hex length
   */
  public String abbrev(int length) {
    if (length < 4 || length > hex.length()) {
      throw new IllegalArgumentException(
          "Abbreviation length must be between 4 and " + hex.length() + ": " + length);
    }
    return hex.substring(0, length);
  }

  /**
   * Returns the full id.
   *
   * @return the id as lowercase hex, 40 or 64 characters
   */
  @Override
  public String toString() {
    return hex;
  }

  /**
   * Returns whether {@code other} is the same id in the same object format.
   *
   * @param other the object to compare with
   * @return {@code true} for an equal id
   */
  @Override
  public boolean equals(Object other) {
    return other instanceof Oid oid && oid.objectFormat == objectFormat && oid.hex.equals(hex);
  }

  /**
   * Returns a hash code consistent with {@link #equals}.
   *
   * @return the hash code
   */
  @Override
  public int hashCode() {
    return hex.hashCode();
  }
}
