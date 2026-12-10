package org.eclipse.jgit.lib;

import static java.nio.charset.StandardCharsets.US_ASCII;

import com.marvinformatics.libgit4j.jgit.Sha256UnsupportedException;
import java.io.Serializable;
import java.util.Arrays;

public final class AbbreviatedObjectId implements Serializable {

  private static final long serialVersionUID = 1L;

  private static final int MAX_NIBBLES = 2 * Hex.SHA256_LENGTH;

  private final int nibbles;
  private final byte[] prefix;
  private final int idLength;

  private AbbreviatedObjectId(int nibbles, byte[] prefix, int idLength) {
    this.nibbles = nibbles;
    this.prefix = prefix;
    this.idLength = idLength;
  }

  public static final boolean isId(String id) {
    return id.length() >= 2 && id.length() <= MAX_NIBBLES && Hex.isHex(id);
  }

  public static final AbbreviatedObjectId fromString(byte[] buf, int offset, int end) {
    if (end - offset > MAX_NIBBLES) {
      throw new IllegalArgumentException("Invalid id length " + (end - offset));
    }
    return fromString(new String(buf, offset, end - offset, US_ASCII));
  }

  public static final AbbreviatedObjectId fromObjectId(AnyObjectId id) {
    return prefixOf(id.raw, 2 * id.raw.length);
  }

  public static final AbbreviatedObjectId fromString(String str) {
    if (str.length() > MAX_NIBBLES) {
      throw new IllegalArgumentException("Invalid id length " + str.length());
    }
    int idLength = str.length() > 2 * Hex.SHA1_LENGTH ? Hex.SHA256_LENGTH : Hex.SHA1_LENGTH;
    return new AbbreviatedObjectId(str.length(), Hex.decode(str), idLength);
  }

  static AbbreviatedObjectId prefixOf(byte[] raw, int len) {
    int nibbles = Math.clamp(len, 0, 2 * raw.length);
    byte[] prefix = Arrays.copyOf(raw, (nibbles + 1) / 2);
    if (nibbles % 2 == 1) {
      prefix[prefix.length - 1] &= (byte) 0xf0;
    }
    return new AbbreviatedObjectId(nibbles, prefix, raw.length);
  }

  public int length() {
    return nibbles;
  }

  public boolean isComplete() {
    return nibbles == 2 * idLength;
  }

  public ObjectId toObjectId() {
    return isComplete() ? new ObjectId(prefix) : null;
  }

  public final int prefixCompare(AnyObjectId other) {
    return prefixCompare(other.raw, 0, other.raw.length);
  }

  public final int prefixCompare(byte[] bs, int p) {
    requireSha1Prefix("AbbreviatedObjectId.prefixCompare(byte[], int)");
    return prefixCompare(bs, p, Hex.SHA1_LENGTH);
  }

  public final int prefixCompare(int[] bs, int p) {
    requireSha1Prefix("AbbreviatedObjectId.prefixCompare(int[], int)");
    return prefixCompare(Hex.fromWords(Arrays.copyOfRange(bs, p, p + 5)), 0, Hex.SHA1_LENGTH);
  }

  public final int getFirstByte() {
    return prefix.length == 0 ? 0 : prefix[0] & 0xff;
  }

  @Override
  public int hashCode() {
    return Hex.word(prefix, 0);
  }

  @Override
  public boolean equals(Object o) {
    return o instanceof AbbreviatedObjectId other
        && nibbles == other.nibbles
        && Arrays.equals(prefix, other.prefix);
  }

  public final String name() {
    return Hex.encode(prefix).substring(0, nibbles);
  }

  @Override
  public String toString() {
    return "AbbreviatedObjectId[" + name() + "]";
  }

  private int prefixCompare(byte[] other, int offset, int otherLength) {
    byte[] window = Arrays.copyOfRange(other, offset, offset + otherLength);
    int words = Math.max(1, (nibbles + 7) / 8);
    for (int i = 0; i < words; i++) {
      int cmp =
          Hex.compareUInt32(Hex.word(prefix, i), Hex.mask(nibbles, i, Hex.word(window, i)));
      if (cmp != 0) {
        return cmp;
      }
    }
    return 0;
  }

  private void requireSha1Prefix(String method) {
    if (nibbles > 2 * Hex.SHA1_LENGTH) {
      throw new Sha256UnsupportedException(method, name());
    }
  }
}
