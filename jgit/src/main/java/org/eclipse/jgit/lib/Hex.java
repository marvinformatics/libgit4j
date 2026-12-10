package org.eclipse.jgit.lib;

import java.util.HexFormat;
import org.eclipse.jgit.errors.InvalidObjectIdException;

final class Hex {

  static final int SHA1_LENGTH = 20;
  static final int SHA256_LENGTH = 32;

  private static final HexFormat FORMAT = HexFormat.of();

  private Hex() {}

  static String encode(byte[] raw) {
    return FORMAT.formatHex(raw);
  }

  static boolean isHex(String s) {
    for (int i = 0; i < s.length(); i++) {
      if (Character.digit(s.charAt(i), 16) < 0) {
        return false;
      }
    }
    return true;
  }

  static boolean isIdLength(int hexLength) {
    return hexLength == 2 * SHA1_LENGTH || hexLength == 2 * SHA256_LENGTH;
  }

  static byte[] decode(String hex) {
    if (!isHex(hex)) {
      throw new InvalidObjectIdException(hex);
    }
    byte[] raw = new byte[(hex.length() + 1) / 2];
    for (int i = 0; i < hex.length(); i++) {
      int nibble = Character.digit(hex.charAt(i), 16);
      raw[i / 2] |= (byte) (i % 2 == 0 ? nibble << 4 : nibble);
    }
    return raw;
  }

  static int word(byte[] raw, int index) {
    return wordAt(raw, index * 4);
  }

  static int wordAt(byte[] raw, int offset) {
    int value = 0;
    for (int i = 0; i < 4; i++) {
      value = (value << 8) | (offset + i < raw.length ? raw[offset + i] & 0xff : 0);
    }
    return value;
  }

  static int compareUInt32(int a, int b) {
    int cmp = (a >>> 1) - (b >>> 1);
    if (cmp != 0) {
      return cmp;
    }
    return (a & 1) - (b & 1);
  }

  static int mask(int nibbles, int wordIndex, int value) {
    int first = wordIndex * 8;
    if (nibbles >= first + 8) {
      return value;
    }
    if (nibbles <= first) {
      return 0;
    }
    int shift = (8 - (nibbles - first)) * 4;
    return (value >>> shift) << shift;
  }

  static byte[] fromWords(int... words) {
    byte[] raw = new byte[words.length * 4];
    for (int i = 0; i < words.length; i++) {
      raw[i * 4] = (byte) (words[i] >>> 24);
      raw[i * 4 + 1] = (byte) (words[i] >>> 16);
      raw[i * 4 + 2] = (byte) (words[i] >>> 8);
      raw[i * 4 + 3] = (byte) words[i];
    }
    return raw;
  }
}
