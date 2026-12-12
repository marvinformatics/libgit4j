package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * {@code git reset}, from {@link Git#reset()}: set it up, then {@link #call()}. Without options it is
 * {@code git reset --mixed HEAD}: it unstages everything and keeps the working tree.
 */
public final class ResetCommand {

  private final Git git;
  private final List<String> paths = new ArrayList<>();
  private String target;
  private boolean soft;
  private boolean hard;

  ResetCommand(Git git) {
    this.git = git;
  }

  /** {@code <commit>}: resets to this revision instead of HEAD. */
  public ResetCommand target(String revision) {
    this.target = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /** {@code --soft}: moves HEAD only, keeping the index and working tree. */
  public ResetCommand soft() {
    soft = true;
    return this;
  }

  /** {@code --hard}: also resets the index and working tree, losing their changes. */
  public ResetCommand hard() {
    hard = true;
    return this;
  }

  /** {@code -- <pathspec>...}: resets only these index entries; HEAD and the working tree stay. */
  public ResetCommand paths(String... pathspecs) {
    paths.addAll(List.of(pathspecs));
    return this;
  }

  /**
   * Resets.
   *
   * @throws GitException {@link ErrorCode#INVALID} if {@link #soft()} and {@link #hard()} are both
   *     set or either comes with {@link #paths}; {@link ErrorCode#NOT_FOUND} if the target matches
   *     nothing; {@link ErrorCode#UNBORN_BRANCH} if HEAD has no commit and there is no target
   */
  public ResetResult call() {
    if (soft && hard) {
      throw invalid("--soft and --hard are incompatible");
    }
    if (!paths.isEmpty() && (soft || hard)) {
      throw invalid("cannot do a " + (soft ? "soft" : "hard") + " reset with paths");
    }
    Repository repository = git.repo();
    git.reloadIndex();
    if (!paths.isEmpty() && target == null && git.headCommit().isEmpty()) {
      repository.resetDefault(null, paths);
      return new ResetResult(GitCommandLine.git(arguments()), Optional.empty(), paths, "", false);
    }
    try (GitObject object = repository.revParse(target == null ? "HEAD" : target);
        Commit commit = object.peelToCommit()) {
      if (!paths.isEmpty()) {
        repository.resetDefault(object, paths);
        return new ResetResult(GitCommandLine.git(arguments()), git.headCommit(), paths, "", false);
      }
      repository.reset(object, soft ? ResetType.SOFT : hard ? ResetType.HARD : ResetType.MIXED);
      return new ResetResult(GitCommandLine.git(arguments()), Optional.of(commit.id()), paths, commit.summary(), hard);
    }
  }

  private List<String> arguments() {
    List<String> arguments = new ArrayList<>(List.of("reset"));
    if (soft) {
      arguments.add("--soft");
    }
    if (hard) {
      arguments.add("--hard");
    }
    if (target != null) {
      arguments.add(target);
    }
    if (!paths.isEmpty()) {
      arguments.add("--");
      arguments.addAll(paths);
    }
    return arguments;
  }

  private static GitException invalid(String message) {
    return Git.error(ErrorCode.INVALID, ErrorClass.INVALID, message);
  }
}
