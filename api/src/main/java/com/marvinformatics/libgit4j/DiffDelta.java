package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;

/**
 * One changed file of a {@link Diff}, a line of {@code git diff --raw} ({@code git_diff_delta},
 * git2-rs {@code DiffDelta}).
 *
 * @param status how it changed
 * @param oldFile the file before the change
 * @param newFile the file after it
 * @param similarity for {@link Delta#RENAMED} and {@link Delta#COPIED}, the percentage of shared
 *     content found by {@link Diff#findSimilar}; else {@code 0}
 */
public record DiffDelta(Delta status, DiffFile oldFile, DiffFile newFile, int similarity) {

  static DiffDelta fromNative(MemorySegment delta) {
    MemorySegment fields = delta.reinterpret(git2().git_diff_delta$sizeof());
    return new DiffDelta(
        Delta.fromLibgit2(git2().git_diff_delta$status(fields)),
        DiffFile.fromNative(git2().git_diff_delta$old_file(fields)),
        DiffFile.fromNative(git2().git_diff_delta$new_file(fields)),
        Short.toUnsignedInt(git2().git_diff_delta$similarity(fields)));
  }
}
