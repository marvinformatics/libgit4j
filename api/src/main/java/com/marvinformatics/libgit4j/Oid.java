package com.marvinformatics.libgit4j;

import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * An immutable SHA-1 or SHA-256 object id ({@code git_oid}, git2-rs {@code Oid}). The {@link
 * ObjectFormat} is part of the id, so a SHA-1 id never equals a SHA-256 id.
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
   * Parses 40 (SHA-1) or 64 (SHA-256) hex characters; resolve abbreviations with {@link
   * Repository#revParse(String)}.
   *
   * @throws IllegalArgumentException if {@code hex} is not a full id
   */
  public static Oid fromString(String hex) {
    if (!isFullObjectId(hex)) {
      throw new IllegalArgumentException(
          "Not a full object id (40 or 64 hex characters): " + hex);
    }
    return new Oid(ObjectFormat.fromHexLength(hex.length()), hex.toLowerCase(Locale.ROOT));
  }

  /** Whether {@code candidateHex} is exactly 40 or 64 hex characters; {@code false} for {@code null}. */
  public static boolean isFullObjectId(String candidateHex) {
    return candidateHex != null && FULL_HEX_PATTERN.matcher(candidateHex).matches();
  }

  public ObjectFormat objectFormat() {
    return objectFormat;
  }

  /** 20 bytes for SHA-1, 32 for SHA-256, in a new array. */
  public byte[] toBytes() {
    return HEX_FORMAT.parseHex(hex);
  }

  /**
   * Whether every digit is {@code 0}, the id libgit2 gives to something that is not an object, such
   * as an uncommitted line in a {@link Blame} or a missing side of a {@link DiffDelta} (git2-rs
   * {@code is_zero}).
   */
  public boolean isZero() {
    return hex.chars().allMatch(digit -> digit == '0');
  }

  /**
   * {@code git rev-parse --short=<length>} without the uniqueness check.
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

  /** The full id in lowercase hex. */
  @Override
  public String toString() {
    return hex;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof Oid oid && oid.objectFormat == objectFormat && oid.hex.equals(hex);
  }

  @Override
  public int hashCode() {
    return hex.hashCode();
  }
}
