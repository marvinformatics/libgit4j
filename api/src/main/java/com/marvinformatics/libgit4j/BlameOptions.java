package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * Options for {@link Repository#blameFile(String, BlameOptions)} ({@code git_blame_options},
 * git2-rs {@code BlameOptions}). By default it is {@code git blame HEAD -- <path>}: every line,
 * back to the root commits.
 */
public final class BlameOptions {

  private Oid newestCommit;
  private Oid oldestCommit;
  private long minLine;
  private long maxLine;
  private boolean firstParent;
  private boolean ignoreWhitespace;
  private boolean useMailmap;

  /** {@code git blame <rev>}: blames the file as of this commit instead of {@code HEAD}. */
  public BlameOptions newestCommit(Oid newestCommit) {
    this.newestCommit = newestCommit;
    return this;
  }

  /** {@code git blame <oldest>..}: stops at this commit, marking its lines as {@link BlameHunk#boundary}. */
  public BlameOptions oldestCommit(Oid oldestCommit) {
    this.oldestCommit = oldestCommit;
    return this;
  }

  /** {@code -L <min>,<max>}: only these lines, counted from 1. */
  public BlameOptions lines(long minLine, long maxLine) {
    this.minLine = minLine;
    this.maxLine = maxLine;
    return this;
  }

  /** {@code --first-parent}. */
  public BlameOptions firstParent(boolean firstParent) {
    this.firstParent = firstParent;
    return this;
  }

  /** {@code -w}. */
  public BlameOptions ignoreWhitespace(boolean ignoreWhitespace) {
    this.ignoreWhitespace = ignoreWhitespace;
    return this;
  }

  /** Maps names and emails through {@code .mailmap}, as {@code git blame} does. */
  public BlameOptions useMailmap(boolean useMailmap) {
    this.useMailmap = useMailmap;
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git2().git_blame_options$allocate(arena);
    Native.check(git2().git_blame_options_init(options, git2().GIT_BLAME_OPTIONS_VERSION()));
    int flags = git2().GIT_BLAME_NORMAL();
    if (firstParent) {
      flags |= git2().GIT_BLAME_FIRST_PARENT();
    }
    if (ignoreWhitespace) {
      flags |= git2().GIT_BLAME_IGNORE_WHITESPACE();
    }
    if (useMailmap) {
      flags |= git2().GIT_BLAME_USE_MAILMAP();
    }
    git2().git_blame_options$flags(options, flags);
    if (newestCommit != null) {
      git2().git_blame_options$newest_commit(options, Native.allocateNativeOid(arena, newestCommit));
    }
    if (oldestCommit != null) {
      git2().git_blame_options$oldest_commit(options, Native.allocateNativeOid(arena, oldestCommit));
    }
    git2().git_blame_options$min_line(options, minLine);
    git2().git_blame_options$max_line(options, maxLine);
    return options;
  }
}
