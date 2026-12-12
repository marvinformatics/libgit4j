package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.charset.StandardCharsets;

/**
 * One {@code @@ -oldStart,oldLines +newStart,newLines @@} section of a {@link Patch} ({@code
 * git_diff_hunk}, git2-rs {@code DiffHunk}).
 *
 * @param oldStart the first line of the old side, counted from 1, or {@code 0} when it is empty
 * @param oldLines how many lines of the old side it covers
 * @param newStart the first line of the new side, counted from 1, or {@code 0} when it is empty
 * @param newLines how many lines of the new side it covers
 * @param header the {@code @@} line as {@code git diff} prints it, with its {@code \n}
 */
public record DiffHunk(int oldStart, int oldLines, int newStart, int newLines, String header) {

  static DiffHunk fromNative(MemorySegment hunk) {
    MemorySegment fields = hunk.reinterpret(git2().git_diff_hunk$sizeof());
    byte[] header =
        git2().git_diff_hunk$header(fields)
            .asSlice(0, git2().git_diff_hunk$header_len(fields))
            .toArray(ValueLayout.JAVA_BYTE);
    return new DiffHunk(
        git2().git_diff_hunk$old_start(fields),
        git2().git_diff_hunk$old_lines(fields),
        git2().git_diff_hunk$new_start(fields),
        git2().git_diff_hunk$new_lines(fields),
        new String(header, StandardCharsets.UTF_8));
  }
}
