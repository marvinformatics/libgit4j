package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * What {@code git merge} did to the current branch.
 *
 * @param command such as {@code git merge --no-ff topic}
 * @param outcome how the merge ended
 * @param before the commit HEAD pointed to before; empty on an unborn branch
 * @param head the commit HEAD points to now; empty on an unborn branch
 * @param conflicts the conflicted paths when the merge stopped on conflicts
 * @param squash whether it was {@code --squash}, which records no merge even when it stops on conflicts
 */
public record MergeResult(
    String command, Outcome outcome, Optional<Oid> before, Optional<Oid> head, List<String> conflicts,
    boolean squash)
    implements GitResult {

  /** A result of a merge that is not a {@code --squash}. */
  public MergeResult(
      String command, Outcome outcome, Optional<Oid> before, Optional<Oid> head, List<String> conflicts) {
    this(command, outcome, before, head, conflicts, false);
  }

  /** How {@code git merge} ended. */
  public enum Outcome {
    /** Nothing to merge: the revision is already in the branch. */
    UP_TO_DATE,
    /** The branch moved to the revision. */
    FAST_FORWARD,
    /** A merge commit was made. */
    MERGED,
    /** With {@code --squash}, the result is staged and nothing recorded as a merge. */
    SQUASHED,
    /** With {@code --no-commit}, the merge is in progress and staged, waiting for a commit. */
    STOPPED_BEFORE_COMMIT,
    /** The merge is in progress with conflicts to resolve. */
    CONFLICTS,
    /** The merge in progress was aborted. */
    ABORTED
  }

  /** Copies {@code conflicts}. */
  public MergeResult {
    conflicts = List.copyOf(conflicts);
  }

  /**
   * git's summary line for the outcome, after a {@code CONFLICT} line per conflicted path and, for a
   * {@code --squash}, git's {@code Squash commit} line; no diffstat.
   */
  @Override
  public String output() {
    return switch (outcome) {
      case UP_TO_DATE -> "Already up to date.";
      case FAST_FORWARD -> before
          .map(id -> "Updating " + GitCommandLine.shortId(id) + ".." + GitCommandLine.shortId(head.orElseThrow()))
          .map(line -> line + "\n")
          .orElse("") + "Fast-forward";
      case MERGED -> "Merge made by the 'ort' strategy.";
      case SQUASHED -> "Squash commit -- not updating HEAD";
      case STOPPED_BEFORE_COMMIT -> "Automatic merge went well; stopped before committing as requested";
      case CONFLICTS -> conflicts.stream()
          .map(path -> "CONFLICT (content): Merge conflict in " + path + "\n")
          .collect(Collectors.joining())
          + (squash ? "Squash commit -- not updating HEAD\n" : "")
          + "Automatic merge failed; fix conflicts and then commit the result.";
      case ABORTED -> "";
    };
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
