package org.eclipse.jgit.lib;

import static java.nio.charset.StandardCharsets.US_ASCII;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.nio.ByteBuffer;
import java.util.Arrays;
import org.eclipse.jgit.errors.InvalidObjectIdException;

public class ObjectId extends AnyObjectId implements Serializable {

  private static final long serialVersionUID = 1L;

  private static final ObjectId ZERO_ID = new ObjectId(0, 0, 0, 0, 0);

  private static final String ZERO_ID_STRING = ZERO_ID.name();

  public static final ObjectId zeroId() {
    return ZERO_ID;
  }

  public static final boolean isId(String id) {
    return id != null && Hex.isIdLength(id.length()) && Hex.isHex(id);
  }

  public static final String toString(ObjectId i) {
    return i != null ? i.name() : ZERO_ID_STRING;
  }

  public static boolean equals(byte[] firstBuffer, int fi, byte[] secondBuffer, int si) {
    return Arrays.equals(
        firstBuffer, fi, fi + Hex.SHA1_LENGTH, secondBuffer, si, si + Hex.SHA1_LENGTH);
  }

  public static final ObjectId fromRaw(byte[] bs) {
    return fromRaw(bs, 0);
  }

  public static final ObjectId fromRaw(byte[] bs, int p) {
    if (p < 0 || bs.length - p < Hex.SHA1_LENGTH) {
      throw new ArrayIndexOutOfBoundsException(p + Hex.SHA1_LENGTH - 1);
    }
    return new ObjectId(Arrays.copyOfRange(bs, p, p + Hex.SHA1_LENGTH));
  }

  public static final ObjectId fromRaw(ByteBuffer bb) {
    byte[] raw = new byte[Hex.SHA1_LENGTH];
    bb.get(raw);
    return new ObjectId(raw);
  }

  public static final ObjectId fromRaw(int[] is) {
    return fromRaw(is, 0);
  }

  public static final ObjectId fromRaw(int[] is, int p) {
    return new ObjectId(is[p], is[p + 1], is[p + 2], is[p + 3], is[p + 4]);
  }

  public static final ObjectId fromString(byte[] buf, int offset) {
    if (offset < 0 || buf.length - offset < 2 * Hex.SHA1_LENGTH) {
      throw new InvalidObjectIdException(buf, offset, 2 * Hex.SHA1_LENGTH);
    }
    String hex = new String(buf, offset, 2 * Hex.SHA1_LENGTH, US_ASCII);
    if (!Hex.isHex(hex)) {
      throw new InvalidObjectIdException(buf, offset, 2 * Hex.SHA1_LENGTH);
    }
    return new ObjectId(Hex.decode(hex));
  }

  public static ObjectId fromString(String str) {
    if (!Hex.isIdLength(str.length())) {
      throw new InvalidObjectIdException(str);
    }
    return new ObjectId(Hex.decode(str));
  }

  public ObjectId(int new_1, int new_2, int new_3, int new_4, int new_5) {
    this(Hex.fromWords(new_1, new_2, new_3, new_4, new_5));
  }

  protected ObjectId(AnyObjectId src) {
    this(src.raw);
  }

  ObjectId(byte[] raw) {
    this.raw = raw;
  }

  @Override
  public ObjectId toObjectId() {
    return this;
  }

  private void writeObject(ObjectOutputStream os) throws IOException {
    os.writeByte(raw.length);
    os.write(raw);
  }

  private void readObject(ObjectInputStream ois) throws IOException {
    raw = new byte[ois.readUnsignedByte()];
    ois.readFully(raw);
  }
}
