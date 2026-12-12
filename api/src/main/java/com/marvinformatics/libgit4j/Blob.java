package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;

import java.lang.foreign.MemorySegment;

/** A file's contents read from a repository, owned by it ({@code git_blob}, git2-rs {@code Blob}). */
public final class Blob extends NativeHandle {

  Blob(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_object_free(ptr));
  }

  public Oid id() {
    return Native.toOidOrNull(git2().git_blob_id(requireOpenPointer()));
  }

  /** {@code git cat-file blob <id>}: the bytes as stored, with no filters such as line endings applied. */
  public byte[] content() {
    long size = size();
    return size == 0
        ? new byte[0]
        : git2().git_blob_rawcontent(requireOpenPointer()).reinterpret(size).toArray(JAVA_BYTE);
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
