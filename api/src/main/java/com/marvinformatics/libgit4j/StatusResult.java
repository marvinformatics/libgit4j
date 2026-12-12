package com.marvinformatics.libgit4j;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What {@code git status} found.
 *
 * @param command such as {@code git status}
 * @param branch the current branch, such as {@code main}, or {@code HEAD} when detached
 * @param entries one per changed, untracked or, if asked for, ignored path
 */
public record StatusResult(String command, String branch, List<StatusEntry> entries) implements GitResult {

  private static final Set<Status> STAGED = Set.of(
      Status.INDEX_NEW, Status.INDEX_MODIFIED, Status.INDEX_DELETED, Status.INDEX_RENAMED, Status.INDEX_TYPECHANGE);
  private static final Set<Status> UNSTAGED = Set.of(
      Status.WORKTREE_MODIFIED, Status.WORKTREE_DELETED, Status.WORKTREE_RENAMED, Status.WORKTREE_TYPECHANGE);

  /** Copies {@code entries}. */
  public StatusResult {
    entries = List.copyOf(entries);
  }

  /** Whether nothing is staged, changed, untracked or conflicted: {@code nothing to commit, working tree clean}. */
  public boolean isClean() {
    return entries.stream().allMatch(entry -> entry.status().equals(Set.of(Status.IGNORED)));
  }

  /** The paths with changes staged for the next commit. */
  public List<String> staged() {
    return pathsWithAny(STAGED);
  }

  /** The tracked paths changed in the working tree but not staged. */
  public List<String> unstaged() {
    return pathsWithAny(UNSTAGED);
  }

  /** The paths git does not track. */
  public List<String> untracked() {
    return pathsWithAny(Set.of(Status.WORKTREE_NEW));
  }

  /** The paths with merge conflicts. */
  public List<String> conflicted() {
    return pathsWithAny(Set.of(Status.CONFLICTED));
  }

  /**
   * {@code ## <branch>} and a line per path, as {@code git status --short --branch} prints them:
   * tracked paths first, then untracked, then ignored.
   */
  @Override
  public String output() {
    return "## " + branch + entries.stream()
        .map(entry -> shortStatus(entry.status()) + " " + entry.path())
        .sorted(Comparator.comparingInt(line -> line.startsWith("!!") ? 2 : line.startsWith("??") ? 1 : 0))
        .map(line -> "\n" + line)
        .collect(Collectors.joining());
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }

  private List<String> pathsWithAny(Set<Status> wanted) {
    return entries.stream()
        .filter(entry -> entry.status().stream().anyMatch(wanted::contains))
        .map(StatusEntry::path)
        .toList();
  }

  private static String shortStatus(Set<Status> status) {
    if (status.contains(Status.CONFLICTED)) {
      return "UU";
    }
    if (status.contains(Status.IGNORED)) {
      return "!!";
    }
    if (status.contains(Status.WORKTREE_NEW)) {
      return "??";
    }
    char index = status.contains(Status.INDEX_NEW) ? 'A'
        : status.contains(Status.INDEX_MODIFIED) ? 'M'
        : status.contains(Status.INDEX_DELETED) ? 'D'
        : status.contains(Status.INDEX_RENAMED) ? 'R'
        : status.contains(Status.INDEX_TYPECHANGE) ? 'T' : ' ';
    char workTree = status.contains(Status.WORKTREE_MODIFIED) ? 'M'
        : status.contains(Status.WORKTREE_DELETED) ? 'D'
        : status.contains(Status.WORKTREE_TYPECHANGE) ? 'T'
        : status.contains(Status.WORKTREE_RENAMED) ? 'R' : ' ';
    return "" + index + workTree;
  }
}
