package org.eclipse.jgit.lib;

import static java.nio.charset.StandardCharsets.US_ASCII;

import com.marvinformatics.libgit4j.jgit.Sha256UnsupportedException;
import java.io.IOException;
import java.io.OutputStream;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.util.Arrays;

public abstract class AnyObjectId implements Comparable<AnyObjectId> {

  byte[] raw;

  public static boolean isEqual(AnyObjectId firstObjectId, AnyObjectId secondObjectId) {
    return firstObjectId == secondObjectId
        || Arrays.equals(firstObjectId.raw, secondObjectId.raw);
  }

  public final int getFirstByte() {
    return raw[0] & 0xff;
  }

  public final int getByte(int index) {
    return raw[index] & 0xff;
  }

  @Override
  public final int compareTo(AnyObjectId other) {
    int words = Math.min(raw.length, other.raw.length) / 4;
    for (int i = 0; i < words; i++) {
      int cmp = Hex.compareUInt32(Hex.word(raw, i), Hex.word(other.raw, i));
      if (cmp != 0) {
        return cmp;
      }
    }
    return Integer.compare(raw.length, other.raw.length);
  }

  public final int compareTo(byte[] bs, int p) {
    requireSha1("AnyObjectId.compareTo(byte[], int)");
    if (p < 0 || bs.length - p < Hex.SHA1_LENGTH) {
      throw new ArrayIndexOutOfBoundsException(p + Hex.SHA1_LENGTH - 1);
    }
    for (int i = 0; i < Hex.SHA1_LENGTH / 4; i++) {
      int cmp = Hex.compareUInt32(Hex.word(raw, i), Hex.wordAt(bs, p + i * 4));
      if (cmp != 0) {
        return cmp;
      }
    }
    return 0;
  }

  public final int compareTo(int[] bs, int p) {
    requireSha1("AnyObjectId.compareTo(int[], int)");
    for (int i = 0; i < Hex.SHA1_LENGTH / 4; i++) {
      int cmp = Hex.compareUInt32(Hex.word(raw, i), bs[p + i]);
      if (cmp != 0) {
        return cmp;
      }
    }
    return 0;
  }

  public boolean startsWith(AbbreviatedObjectId abbr) {
    return abbr.prefixCompare(this) == 0;
  }

  @Override
  public final int hashCode() {
    return Hex.word(raw, 1);
  }

  public final boolean equals(AnyObjectId other) {
    return other != null && isEqual(this, other);
  }

  @Override
  public final boolean equals(Object o) {
    return o instanceof AnyObjectId other && equals(other);
  }

  public void copyRawTo(ByteBuffer w) {
    requireSha1("AnyObjectId.copyRawTo(ByteBuffer)");
    w.put(raw);
  }

  public void copyRawTo(byte[] b, int o) {
    requireSha1("AnyObjectId.copyRawTo(byte[], int)");
    System.arraycopy(raw, 0, b, o, Hex.SHA1_LENGTH);
  }

  public void copyRawTo(int[] w, int o) {
    requireSha1("AnyObjectId.copyRawTo(int[], int)");
    for (int i = 0; i < Hex.SHA1_LENGTH / 4; i++) {
      w[o + i] = Hex.word(raw, i);
    }
  }

  public void copyRawTo(OutputStream w) throws IOException {
    requireSha1("AnyObjectId.copyRawTo(OutputStream)");
    w.write(raw);
  }

  public void copyTo(OutputStream w) throws IOException {
    w.write(name().getBytes(US_ASCII));
  }

  public void copyTo(byte[] b, int o) {
    requireSha1("AnyObjectId.copyTo(byte[], int)");
    byte[] hex = name().getBytes(US_ASCII);
    System.arraycopy(hex, 0, b, o, hex.length);
  }

  public void copyTo(ByteBuffer b) {
    requireSha1("AnyObjectId.copyTo(ByteBuffer)");
    b.put(name().getBytes(US_ASCII));
  }

  public void copyTo(Writer w) throws IOException {
    w.write(name());
  }

  public void copyTo(char[] tmp, Writer w) throws IOException {
    w.write(tmp, 0, fill(tmp, "AnyObjectId.copyTo(char[], Writer)"));
  }

  public void copyTo(char[] tmp, StringBuilder s) {
    s.append(tmp, 0, fill(tmp, "AnyObjectId.copyTo(char[], StringBuilder)"));
  }

  @Override
  public String toString() {
    return "AnyObjectId[" + name() + "]";
  }

  public final String name() {
    return Hex.encode(raw);
  }

  public final String getName() {
    return name();
  }

  public AbbreviatedObjectId abbreviate(int len) {
    return AbbreviatedObjectId.prefixOf(raw, len);
  }

  public final ObjectId copy() {
    if (getClass() == ObjectId.class) {
      return (ObjectId) this;
    }
    return new ObjectId(this);
  }

  public abstract ObjectId toObjectId();

  private int fill(char[] tmp, String method) {
    String name = name();
    if (raw.length != Hex.SHA1_LENGTH && tmp.length < name.length()) {
      throw new Sha256UnsupportedException(method + " with a " + tmp.length + "-char buffer", name);
    }
    name.getChars(0, name.length(), tmp, 0);
    return name.length();
  }

  private void requireSha1(String method) {
    if (raw.length != Hex.SHA1_LENGTH) {
      throw new Sha256UnsupportedException(method, name());
    }
  }
}
