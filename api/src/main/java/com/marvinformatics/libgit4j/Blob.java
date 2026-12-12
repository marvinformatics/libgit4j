package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;

import java.lang.foreign.MemorySegment;
import java.util.function.Supplier;

/** A file's contents read from a repository, owned by it ({@code git_blob}, git2-rs {@code Blob}). */
public final class Blob extends NativeHandle {

  Blob(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_object_free(ptr));
  }

  public Oid id() {
    return Native.toOidOrNull(git2().git_blob_id(requireOpenPointer()));
  }

  /**
   * {@code git cat-file blob <id>}: the bytes as stored, with no filters such as line endings applied.
   *
   * @throws IllegalStateException if the blob is larger than a Java array can hold ({@code
   *     Integer.MAX_VALUE} bytes); check {@link #size()} first for files that may be that large
   */
  public byte[] content() {
    int size = arrayLength(this::describeOpen, size());
    return size == 0
        ? new byte[0]
        : git2().git_blob_rawcontent(requireOpenPointer()).reinterpret(size).toArray(JAVA_BYTE);
  }

  static int arrayLength(Supplier<String> blob, long size) {
    if (size > Integer.MAX_VALUE) {
      throw new IllegalStateException(
          blob.get() + " is " + size + " bytes, more than the " + Integer.MAX_VALUE + " a byte array can hold");
    }
    return (int) size;
  }

  /** {@code git cat-file -s <id>}: the size in bytes. */
  public long size() {
    return git2().git_blob_rawsize(requireOpenPointer());
  }

  /**
   * Whether libgit2 treats the contents as binary, judging by their first 8000 bytes: a NUL byte, a
   * UTF-16 or UTF-32 byte order mark, or more than one control character per 128 printable ones.
   */
  public boolean isBinary() {
    return git2().git_blob_is_binary(requireOpenPointer()) != 0;
  }

  @Override
  String describeOpen() {
    return "blob " + id();
  }
}
