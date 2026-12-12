package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;

/**
 * One file of an index, as {@code git ls-files --stage} prints it ({@code git_index_entry}, git2-rs
 * {@code IndexEntry}).
 *
 * @param path relative to the work tree, with {@code /} as separator
 * @param id the staged blob, or commit for a submodule
 * @param mode such as {@link FileMode#BLOB}
 */
public record IndexEntry(String path, Oid id, FileMode mode) {

  static IndexEntry fromNativeOrNull(MemorySegment entry) {
    if (entry.equals(MemorySegment.NULL)) {
      return null;
    }
    MemorySegment fields = entry.reinterpret(git2().git_index_entry$sizeof());
    return new IndexEntry(
        Native.readCStringOrNull(git2().git_index_entry$path(fields)),
        Native.toOidOrNull(git2().git_index_entry$id(fields)),
        FileMode.fromLibgit2(git2().git_index_entry$mode(fields)));
  }
}
