package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** {@code git log}, from {@link Git#log()}: set it up, then {@link #call()}. */
public final class LogCommand {

  private final Git git;
  private final List<String> pathspecs = new ArrayList<>();
  private String revision;
  private Integer maxCount;
  private boolean firstParent;

  LogCommand(Git git) {
    this.git = git;
  }

  /** {@code <revision>}: lists the commits reachable from it instead of from HEAD. */
  public LogCommand from(String revision) {
    this.revision = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /** {@code -n <count>}: lists at most this many commits. */
  public LogCommand maxCount(int count) {
    this.maxCount = count;
    return this;
  }

  /** {@code --first-parent}: follows only the first parent of merge commits. */
  public LogCommand firstParent() {
    firstParent = true;
    return this;
  }

  /** {@code -- <pathspec>...}: lists only the commits that change matching files; renames are not followed. */
  public LogCommand paths(String... pathspecs) {
    this.pathspecs.addAll(List.of(pathspecs));
    return this;
  }

  /**
   * Lists the commits, newest first, as {@code git log} orders them.
   *
   * @throws GitException {@link ErrorCode#INVALID} if the count is negative; {@link
   *     ErrorCode#UNBORN_BRANCH} if HEAD has no commits yet and no revision is given; {@link
   *     ErrorCode#NOT_FOUND} if the revision matches nothing
   */
  public LogResult call() {
    if (maxCount != null && maxCount < 0) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.INVALID, "-n takes a count of zero or more, not " + maxCount);
    }
    Repository repository = git.repo();
    List<LogEntry> entries = new ArrayList<>();
    try (Revwalk walk = repository.revwalk()) {
      walk.push(revision == null ? git.head() : commitOf(repository, revision));
      if (firstParent) {
        walk.firstParentOnly();
      }
      walk.paths(pathspecs);
      for (Oid id : walk) {
        if (maxCount != null && entries.size() == maxCount) {
          break;
        }
        try (Commit commit = repository.findCommit(id)) {
          entries.add(new LogEntry(id, commit.author(), commit.committer(), commit.message()));
        }
      }
    }
    return new LogResult(GitCommandLine.git(arguments()), entries);
  }

  private static Oid commitOf(Repository repository, String revision) {
    try (GitObject object = repository.revParse(revision);
        Commit commit = object.peelToCommit()) {
      return commit.id();
    }
  }

  private List<String> arguments() {
    List<String> arguments = new ArrayList<>(List.of("log", "--oneline"));
    if (maxCount != null) {
      arguments.addAll(List.of("-n", maxCount.toString()));
    }
    if (firstParent) {
      arguments.add("--first-parent");
    }
    if (revision != null) {
      arguments.add(revision);
    }
    if (!pathspecs.isEmpty()) {
      arguments.add("--");
      arguments.addAll(pathspecs);
    }
    return arguments;
  }
}
