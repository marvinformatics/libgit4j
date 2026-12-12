package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.charset.StandardCharsets;

/**
 * One line of a {@link DiffHunk} ({@code git_diff_line}, git2-rs {@code DiffLine}).
 *
 * @param type context, addition, deletion, or a note that a side ends without a newline
 * @param oldLineNumber its line in the old side, counted from 1, or {@code -1} for an addition
 * @param newLineNumber its line in the new side, counted from 1, or {@code -1} for a deletion
 * @param lineCount how many newlines {@code content} holds
 * @param contentOffset where {@code content} starts in its side's file, in bytes, or {@code -1}
 * @param content the line decoded as UTF-8, with its {@code \n} if it has one, and without the
 *     {@code +}, {@code -} or space {@code git diff} prints before it
 */
public record DiffLine(
    DiffLineType type, int oldLineNumber, int newLineNumber, int lineCount, long contentOffset, String content) {

  static DiffLine fromNative(MemorySegment line) {
    MemorySegment fields = line.reinterpret(git2().git_diff_line$sizeof());
    long length = git2().git_diff_line$content_len(fields);
    byte[] content =
        length == 0
            ? new byte[0]
            : git2().git_diff_line$content(fields).reinterpret(length).toArray(ValueLayout.JAVA_BYTE);
    return new DiffLine(
        DiffLineType.fromLibgit2(git2().git_diff_line$origin(fields)),
        git2().git_diff_line$old_lineno(fields),
        git2().git_diff_line$new_lineno(fields),
        git2().git_diff_line$num_lines(fields),
        git2().git_diff_line$content_offset(fields),
        new String(content, StandardCharsets.UTF_8));
  }
}
