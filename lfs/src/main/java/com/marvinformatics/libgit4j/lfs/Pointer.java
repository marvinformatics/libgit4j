package com.marvinformatics.libgit4j.lfs;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A Git LFS pointer file, what the repository stores in place of a large file: the SHA-256 and size
 * of its content, in the format of the Git LFS pointer specification.
 */
record Pointer(String oid, long size) {

  static final String VERSION = "https://git-lfs.github.com/spec/v1";
  static final int MAX_SIZE = 1024;

  private static final Pattern OID = Pattern.compile("sha256:[0-9a-f]{64}");
  private static final Pattern SIZE = Pattern.compile("0|[1-9][0-9]{0,18}");
  private static final Pattern KEY = Pattern.compile("[a-z0-9.-]+");
  private static final List<String> LEGACY_VERSIONS = List.of(VERSION, "https://hawser.github.com/spec/v1");

  /** The pointer {@code content} holds, or empty if it is not one. */
  static Optional<Pointer> parse(byte[] content) {
    if (content.length == 0 || content.length >= MAX_SIZE || content[content.length - 1] != '\n') {
      return Optional.empty();
    }
    String text = new String(content, StandardCharsets.UTF_8);
    String[] lines = text.substring(0, text.length() - 1).split("\n", -1);
    if (!lines[0].startsWith("version ") || !LEGACY_VERSIONS.contains(lines[0].substring("version ".length()))) {
      return Optional.empty();
    }
    String oid = null;
    String size = null;
    String previousKey = "";
    for (int i = 1; i < lines.length; i++) {
      int space = lines[i].indexOf(' ');
      if (space <= 0) {
        return Optional.empty();
      }
      String key = lines[i].substring(0, space);
      String value = lines[i].substring(space + 1);
      if (!KEY.matcher(key).matches() || key.compareTo(previousKey) <= 0) {
        return Optional.empty();
      }
      previousKey = key;
      switch (key) {
        case "oid" -> oid = value;
        case "size" -> size = value;
        default -> {}
      }
    }
    if (oid == null || size == null || !OID.matcher(oid).matches() || !SIZE.matcher(size).matches()) {
      return Optional.empty();
    }
    try {
      return Optional.of(new Pointer(oid.substring("sha256:".length()), Long.parseLong(size)));
    } catch (NumberFormatException overLongMaxValue) {
      return Optional.empty();
    }
  }

  byte[] toBytes() {
    return ("version " + VERSION + "\noid sha256:" + oid + "\nsize " + size + "\n").getBytes(StandardCharsets.UTF_8);
  }
}
