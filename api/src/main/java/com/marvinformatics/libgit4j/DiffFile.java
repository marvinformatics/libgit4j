package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;

/**
 * One side of a {@link DiffDelta} ({@code git_diff_file}, git2-rs {@code DiffFile}).
 *
 * @param id the blob, all zeros when the file does not exist on this side or is not hashed yet
 * @param path relative to the repository root, with {@code /} as separator
 * @param size in bytes, {@code 0} when unknown
 * @param mode {@link FileMode#UNREADABLE} when the file does not exist on this side
 */
public record DiffFile(Oid id, String path, long size, FileMode mode) {

  static DiffFile fromNative(MemorySegment file) {
    return new DiffFile(
        Native.toOidOrNull(git2().git_diff_file$id(file)),
        Native.readCStringOrNull(git2().git_diff_file$path(file)),
        git2().git_diff_file$size(file),
        FileMode.fromLibgit2(Short.toUnsignedInt(git2().git_diff_file$mode(file))));
  }
}
