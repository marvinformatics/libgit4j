package com.marvinformatics.libgit4j.lfs;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * The repository's Git LFS objects, under {@code <git dir>/lfs/objects/<oid[0:2]>/<oid[2:4]>/<oid>}
 * like git-lfs keeps them, written through a temporary file in {@code <git dir>/lfs/tmp} so a reader
 * never sees half an object.
 */
final class LocalStore {

  private static final Pattern OID = Pattern.compile("[0-9a-f]{64}");

  private final Path lfsDir;

  LocalStore(Path gitDir) {
    this.lfsDir = gitDir.resolve("lfs");
  }

  /**
   * Where the object of {@code oid} is kept.
   *
   * @throws IllegalArgumentException unless {@code oid} is 64 lowercase hex digits, so no oid, such
   *     as one a server sends, can name a path outside the store
   */
  Path path(String oid) {
    if (oid == null || !OID.matcher(oid).matches()) {
      throw new IllegalArgumentException("not a Git LFS SHA-256 object id: " + oid);
    }
    return lfsDir.resolve("objects").resolve(oid.substring(0, 2)).resolve(oid.substring(2, 4)).resolve(oid);
  }

  boolean contains(Pointer pointer) throws IOException {
    Path object = path(pointer.oid());
    return Files.isRegularFile(object) && Files.size(object) == pointer.size();
  }

  /** Stores {@code content} and returns its pointer. */
  Pointer insert(InputStream content) throws IOException {
    Path temporary = temporaryFile();
    try {
      Pointer pointer;
      try (OutputStream out = Files.newOutputStream(temporary)) {
        pointer = copyHashing(content, out);
      }
      moveIntoPlace(temporary, pointer);
      return pointer;
    } finally {
      Files.deleteIfExists(temporary);
    }
  }

  /**
   * Stores what {@code download} writes, once its SHA-256 and size match {@code expected}.
   *
   * @throws IOException if they do not
   */
  void insert(Pointer expected, Download download) throws IOException {
    Path temporary = temporaryFile();
    try {
      Pointer received;
      try (OutputStream out = Files.newOutputStream(temporary)) {
        received = download.writeTo(out);
      }
      if (!received.equals(expected)) {
        throw new IOException(
            "Git LFS object " + expected.oid() + " of " + expected.size() + " bytes arrived as "
                + received.oid() + " of " + received.size() + " bytes");
      }
      moveIntoPlace(temporary, expected);
    } finally {
      Files.deleteIfExists(temporary);
    }
  }

  static Pointer copyHashing(InputStream in, OutputStream out) throws IOException {
    MessageDigest sha256 = sha256();
    long size;
    try (DigestOutputStream hashing = new DigestOutputStream(nonClosing(out), sha256)) {
      size = in.transferTo(hashing);
    }
    return new Pointer(HexFormat.of().formatHex(sha256.digest()), size);
  }

  /**
   * Copies {@code expected}'s object from {@code in}, reading at most one byte past its size.
   *
   * @throws IOException as soon as {@code in} holds more than {@code expected.size()} bytes
   */
  static Pointer copyHashing(InputStream in, OutputStream out, Pointer expected) throws IOException {
    MessageDigest sha256 = sha256();
    byte[] buffer = new byte[64 * 1024];
    long size = 0;
    try (DigestOutputStream hashing = new DigestOutputStream(nonClosing(out), sha256)) {
      int read;
      while ((read = in.read(buffer, 0, (int) Math.min(buffer.length, expected.size() + 1 - size))) > 0) {
        size += read;
        if (size > expected.size()) {
          throw new IOException(
              "Git LFS server sent more than the " + expected.size() + " bytes of object " + expected.oid());
        }
        hashing.write(buffer, 0, read);
      }
    }
    return new Pointer(HexFormat.of().formatHex(sha256.digest()), size);
  }

  private Path temporaryFile() throws IOException {
    Path tmp = Files.createDirectories(lfsDir.resolve("tmp"));
    return Files.createTempFile(tmp, "object", "");
  }

  private void moveIntoPlace(Path temporary, Pointer pointer) throws IOException {
    Path object = path(pointer.oid());
    Files.createDirectories(object.getParent());
    try {
      Files.move(temporary, object, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } catch (AtomicMoveNotSupportedException e) {
      Files.move(temporary, object, StandardCopyOption.REPLACE_EXISTING);
    }
  }

  private static OutputStream nonClosing(OutputStream out) {
    return new OutputStream() {
      @Override
      public void write(int b) throws IOException {
        out.write(b);
      }

      @Override
      public void write(byte[] bytes, int offset, int length) throws IOException {
        out.write(bytes, offset, length);
      }
    };
  }

  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("every Java platform has SHA-256", e);
    }
  }

  /** Writes an object's content and returns the pointer of what it wrote. */
  @FunctionalInterface
  interface Download {
    Pointer writeTo(OutputStream out) throws IOException;
  }
}
