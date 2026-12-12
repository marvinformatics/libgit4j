package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * What a {@link DiffLine} is, by the character {@code git diff} starts it with ({@code
 * git_diff_line_t}, git2-rs {@code DiffLineType}).
 */
public enum DiffLineType {
  /** {@code ' '}: unchanged. */
  CONTEXT,
  /** {@code '+'}. */
  ADDITION,
  /** {@code '-'}. */
  DELETION,
  /** {@code '='}: neither side ends with a newline. */
  CONTEXT_EOFNL,
  /** {@code '>'}: only the new side ends without a newline. */
  ADD_EOFNL,
  /** {@code '<'}: only the old side ends without a newline. */
  DEL_EOFNL,
  /** {@code 'F'}: a file header, only in printed output. */
  FILE_HDR,
  /** {@code 'H'}: a hunk header, only in printed output. */
  HUNK_HDR,
  /** {@code 'B'}: a binary file, only in printed output. */
  BINARY;

  /** The character {@code git diff} prints at the start of the line, such as {@code '+'}. */
  public char origin() {
    return (char) libgit2Value();
  }

  int libgit2Value() {
    return switch (this) {
      case CONTEXT -> git2().GIT_DIFF_LINE_CONTEXT();
      case ADDITION -> git2().GIT_DIFF_LINE_ADDITION();
      case DELETION -> git2().GIT_DIFF_LINE_DELETION();
      case CONTEXT_EOFNL -> git2().GIT_DIFF_LINE_CONTEXT_EOFNL();
      case ADD_EOFNL -> git2().GIT_DIFF_LINE_ADD_EOFNL();
      case DEL_EOFNL -> git2().GIT_DIFF_LINE_DEL_EOFNL();
      case FILE_HDR -> git2().GIT_DIFF_LINE_FILE_HDR();
      case HUNK_HDR -> git2().GIT_DIFF_LINE_HUNK_HDR();
      case BINARY -> git2().GIT_DIFF_LINE_BINARY();
    };
  }

  static DiffLineType fromLibgit2(int value) {
    for (DiffLineType type : values()) {
      if (type.libgit2Value() == value) {
        return type;
      }
    }
    throw new IllegalArgumentException("Unknown git_diff_line_t " + value);
  }
}
