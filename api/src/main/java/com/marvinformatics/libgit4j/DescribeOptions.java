package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * Options for {@link Repository#describe(Oid, DescribeOptions)} ({@code git_describe_options} and
 * {@code git_describe_format_options}, git2-rs {@code DescribeOptions} and {@code
 * DescribeFormatOptions}). By default it is {@code git describe}: annotated tags only, failing
 * with {@link ErrorClass#DESCRIBE} when none is reachable.
 */
public final class DescribeOptions {

  private boolean tags;
  private boolean all;
  private String pattern;
  private boolean firstParentOnly;
  private boolean showCommitIdAsFallback;
  private Integer abbreviatedSize;
  private boolean alwaysUseLongFormat;
  private String dirtySuffix;

  /** {@code --tags}: also lightweight tags. */
  public DescribeOptions tags(boolean tags) {
    this.tags = tags;
    return this;
  }

  /** {@code --all}: any reference, such as {@code heads/main}. */
  public DescribeOptions all(boolean all) {
    this.all = all;
    return this;
  }

  /** {@code --match <pattern>}: only tags matching this glob. */
  public DescribeOptions pattern(String pattern) {
    this.pattern = pattern;
    return this;
  }

  /** {@code --first-parent}. */
  public DescribeOptions firstParentOnly(boolean firstParentOnly) {
    this.firstParentOnly = firstParentOnly;
    return this;
  }

  /** {@code --always}: the abbreviated commit id when no tag is reachable. */
  public DescribeOptions showCommitIdAsFallback(boolean showCommitIdAsFallback) {
    this.showCommitIdAsFallback = showCommitIdAsFallback;
    return this;
  }

  /** {@code --abbrev=<n>}; {@code 0} prints only the tag, like {@code --abbrev=0}. */
  public DescribeOptions abbreviatedSize(int abbreviatedSize) {
    this.abbreviatedSize = abbreviatedSize;
    return this;
  }

  /** {@code --long}: {@code <tag>-0-g<id>} even on the tagged commit. */
  public DescribeOptions alwaysUseLongFormat(boolean alwaysUseLongFormat) {
    this.alwaysUseLongFormat = alwaysUseLongFormat;
    return this;
  }

  /** {@code --dirty=<suffix>}: appended when the working tree has changes. */
  public DescribeOptions dirtySuffix(String dirtySuffix) {
    this.dirtySuffix = dirtySuffix;
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git2().git_describe_options$allocate(arena);
    Native.check(git2().git_describe_options_init(options, git2().GIT_DESCRIBE_OPTIONS_VERSION()));
    git2().git_describe_options$describe_strategy(
        options,
        all ? git2().GIT_DESCRIBE_ALL() : tags ? git2().GIT_DESCRIBE_TAGS() : git2().GIT_DESCRIBE_DEFAULT());
    if (pattern != null) {
      git2().git_describe_options$pattern(options, arena.allocateFrom(pattern));
    }
    git2().git_describe_options$only_follow_first_parent(options, firstParentOnly ? 1 : 0);
    git2().git_describe_options$show_commit_oid_as_fallback(options, showCommitIdAsFallback ? 1 : 0);
    return options;
  }

  MemorySegment toNativeFormat(Arena arena) {
    MemorySegment options = git2().git_describe_format_options$allocate(arena);
    Native.check(
        git2().git_describe_format_options_init(options, git2().GIT_DESCRIBE_FORMAT_OPTIONS_VERSION()));
    if (abbreviatedSize != null) {
      git2().git_describe_format_options$abbreviated_size(options, abbreviatedSize);
    }
    git2().git_describe_format_options$always_use_long_format(options, alwaysUseLongFormat ? 1 : 0);
    if (dirtySuffix != null) {
      git2().git_describe_format_options$dirty_suffix(options, arena.allocateFrom(dirtySuffix));
    }
    return options;
  }
}
