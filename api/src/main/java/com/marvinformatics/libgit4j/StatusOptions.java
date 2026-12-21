package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;

/**
 * Options for {@link Repository#statuses(StatusOptions)} ({@code git_status_options}, git2-rs
 * {@code StatusOptions}). By default it reports like {@code git status --untracked-files=all}:
 * every untracked file, no ignored ones, no rename detection.
 */
public final class StatusOptions {

  private boolean includeUntracked = true;
  private boolean includeIgnored;
  private boolean detectRenames;
  private List<String> pathspecs = List.of();

  /** {@code --untracked-files=no} when {@code false}. */
  public StatusOptions includeUntracked(boolean includeUntracked) {
    this.includeUntracked = includeUntracked;
    return this;
  }

  /** {@code --ignored}: also reports ignored files, each with {@link Status#IGNORED}. */
  public StatusOptions includeIgnored(boolean includeIgnored) {
    this.includeIgnored = includeIgnored;
    return this;
  }

  /**
   * Pairs deleted and added files with similar content as renames, between {@code HEAD} and the
   * index and between the index and the working tree, as {@code git status} does; off by default,
   * as in git2-rs, pygit2 and Rugged, since it reads the content of every such file.
   */
  public StatusOptions detectRenames(boolean detectRenames) {
    this.detectRenames = detectRenames;
    return this;
  }

  /** Limits the report to paths matching these, like {@code git status -- <pathspec>...}. */
  public StatusOptions pathspecs(List<String> pathspecs) {
    this.pathspecs = List.copyOf(pathspecs);
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git2().git_status_options$allocate(arena);
    Native.check(git2().git_status_options_init(options, git2().GIT_STATUS_OPTIONS_VERSION()));
    int flags = includeUntracked
        ? git2().GIT_STATUS_INCLUDE_UNTRACKED() | git2().GIT_STATUS_RECURSE_UNTRACKED_DIRS()
        : git2().GIT_STATUS_EXCLUDE_UNTRACKED();
    if (includeIgnored) {
      flags |= git2().GIT_STATUS_INCLUDE_IGNORED() | git2().GIT_STATUS_RECURSE_IGNORED_DIRS();
    }
    git2().git_status_options$flags(options, flags);
    git2().git_status_options$renames(
        options, detectRenames ? git2().GIT_STATUS_RENAMES_ALL() : git2().GIT_STATUS_RENAMES_NONE());
    git2().git_status_options$show(options, git2().GIT_STATUS_SHOW_INDEX_AND_WORKDIR());
    if (!pathspecs.isEmpty()) {
      git2().git_status_options$pathspec(options, Native.allocateGitStrarrayOrNull(arena, pathspecs));
    }
    return options;
  }
}
