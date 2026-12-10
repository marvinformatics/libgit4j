package org.eclipse.jgit.lib;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

public enum ObjectFormat {
  SHA1(
      "sha1",
      Hex.SHA1_LENGTH,
      1,
      "SHA-1",
      "e69de29bb2d1d6434b8b29ae775ad8c2e48c5391",
      "4b825dc642cb6eb9a060e54bf8d69288fbee4904"),
  SHA256(
      "sha256",
      Hex.SHA256_LENGTH,
      2,
      "SHA-256",
      "473a0f4c3be8a93681a267e3b1e9a7dcda1185436fe141f7749120a303721813",
      "6ef19b41225c5369f1c104d45d8d85efa9b057b53b14b4b9b939dd74decc5321");

  private final String key;
  private final int numBytes;
  private final int algorithmIndex;
  private final String digestAlgorithm;
  private final String emptyBlobId;
  private final String emptyTreeId;

  ObjectFormat(
      String key,
      int numBytes,
      int algorithmIndex,
      String digestAlgorithm,
      String emptyBlobId,
      String emptyTreeId) {
    this.key = key;
    this.numBytes = numBytes;
    this.algorithmIndex = algorithmIndex;
    this.digestAlgorithm = digestAlgorithm;
    this.emptyBlobId = emptyBlobId;
    this.emptyTreeId = emptyTreeId;
  }

  public ObjectId getEmptyBlobId() {
    return ObjectId.fromString(emptyBlobId);
  }

  public ObjectId getEmptyTreeId() {
    return ObjectId.fromString(emptyTreeId);
  }

  public ObjectId zeroId() {
    return this == SHA1 ? ObjectId.zeroId() : new ObjectId(new byte[numBytes]);
  }

  public String getKey() {
    return key;
  }

  public int getStringLength() {
    return 2 * numBytes;
  }

  public int getNumBytes() {
    return numBytes;
  }

  public int getAlgorithmIndex() {
    return algorithmIndex;
  }

  public MessageDigest newMessageDigest() {
    try {
      return MessageDigest.getInstance(digestAlgorithm);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  public MessageDigest newObjectDigest() {
    return newMessageDigest();
  }

  public static ObjectFormat forStringLength(int length) {
    for (ObjectFormat format : values()) {
      if (format.getStringLength() == length) {
        return format;
      }
    }
    return null;
  }

  public static ObjectFormat fromKey(String key) {
    for (ObjectFormat format : values()) {
      if (key != null && format.key.equals(key.toLowerCase(Locale.ROOT))) {
        return format;
      }
    }
    throw new IllegalArgumentException("Unknown object format " + key);
  }
}
