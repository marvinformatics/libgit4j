package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;

/**
 * Options for the {@code Repository.diff*} methods ({@code git_diff_options}, git2-rs {@code
 * DiffOptions}). By default it is {@code git diff}: three lines of context, no untracked or ignored
 * files, and {@code a/} and {@code b/} prefixes.
 */
public final class DiffOptions {

  private List<String> pathspecs = List.of();
  private Integer contextLines;
  private Integer interhunkLines;
  private boolean includeUntracked;
  private boolean includeIgnored;
  private boolean reverse;
  private boolean ignoreWhitespace;
  private boolean ignoreWhitespaceChange;
  private boolean ignoreWhitespaceEol;
  private boolean ignoreSubmodules;

  /** {@code git diff -- <pathspec>...}: only paths matching these. */
  public DiffOptions pathspecs(List<String> pathspecs) {
    this.pathspecs = List.copyOf(pathspecs);
    return this;
  }

  /** {@code -U<n>}: lines of context around each change. */
  public DiffOptions contextLines(int contextLines) {
    this.contextLines = contextLines;
    return this;
  }

  /** {@code --inter-hunk-context=<n>}: merges hunks at most this many lines apart. */
  public DiffOptions interhunkLines(int interhunkLines) {
    this.interhunkLines = interhunkLines;
    return this;
  }

  /** Lists every untracked file of the working tree as {@link Delta#UNTRACKED}. */
  public DiffOptions includeUntracked(boolean includeUntracked) {
    this.includeUntracked = includeUntracked;
    return this;
  }

  /** Lists every ignored file of the working tree as {@link Delta#IGNORED}. */
  public DiffOptions includeIgnored(boolean includeIgnored) {
    this.includeIgnored = includeIgnored;
    return this;
  }

  /** {@code -R}: swaps the old and new sides. */
  public DiffOptions reverse(boolean reverse) {
    this.reverse = reverse;
    return this;
  }

  /** {@code -w}. */
  public DiffOptions ignoreWhitespace(boolean ignoreWhitespace) {
    this.ignoreWhitespace = ignoreWhitespace;
    return this;
  }

  /** {@code -b}. */
  public DiffOptions ignoreWhitespaceChange(boolean ignoreWhitespaceChange) {
    this.ignoreWhitespaceChange = ignoreWhitespaceChange;
    return this;
  }

  /** {@code --ignore-space-at-eol}. */
  public DiffOptions ignoreWhitespaceEol(boolean ignoreWhitespaceEol) {
    this.ignoreWhitespaceEol = ignoreWhitespaceEol;
    return this;
  }

  /** {@code --ignore-submodules}. */
  public DiffOptions ignoreSubmodules(boolean ignoreSubmodules) {
    this.ignoreSubmodules = ignoreSubmodules;
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git2().git_diff_options$allocate(arena);
    Native.check(git2().git_diff_options_init(options, git2().GIT_DIFF_OPTIONS_VERSION()));
    int flags = git2().GIT_DIFF_NORMAL();
    if (includeUntracked) {
      flags |= git2().GIT_DIFF_INCLUDE_UNTRACKED() | git2().GIT_DIFF_RECURSE_UNTRACKED_DIRS();
    }
    if (includeIgnored) {
      flags |= git2().GIT_DIFF_INCLUDE_IGNORED() | git2().GIT_DIFF_RECURSE_IGNORED_DIRS();
    }
    if (reverse) {
      flags |= git2().GIT_DIFF_REVERSE();
    }
    if (ignoreWhitespace) {
      flags |= git2().GIT_DIFF_IGNORE_WHITESPACE();
    }
    if (ignoreWhitespaceChange) {
      flags |= git2().GIT_DIFF_IGNORE_WHITESPACE_CHANGE();
    }
    if (ignoreWhitespaceEol) {
      flags |= git2().GIT_DIFF_IGNORE_WHITESPACE_EOL();
    }
    if (ignoreSubmodules) {
      flags |= git2().GIT_DIFF_IGNORE_SUBMODULES();
    }
    git2().git_diff_options$flags(options, flags);
    if (contextLines != null) {
      git2().git_diff_options$context_lines(options, contextLines);
    }
    if (interhunkLines != null) {
      git2().git_diff_options$interhunk_lines(options, interhunkLines);
    }
    if (!pathspecs.isEmpty()) {
      git2().git_diff_options$pathspec(options, Native.allocateGitStrarrayOrNull(arena, pathspecs));
    }
    return options;
  }
}
