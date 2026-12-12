package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * What {@code git rebase} replayed, and where it stopped.
 *
 * @param command such as {@code git rebase origin/main}
 * @param outcome how the rebase ended
 * @param branch the reference rebased, such as {@code refs/heads/main}, or {@code HEAD} when detached
 * @param head the commit HEAD points to now
 * @param rewrites each commit replayed by this call and the commit it became, in order; a commit the
 *     upstream already has is dropped and not listed
 * @param conflicts the conflicted paths when a conflict stopped the rebase
 */
public record RebaseResult(
    String command, Outcome outcome, String branch, Optional<Oid> head, List<Rewrite> rewrites,
    List<String> conflicts) implements GitResult {

  /** How {@code git rebase} ended. */
  public enum Outcome {
    /** Nothing to replay: the branch already has the upstream. */
    UP_TO_DATE,
    /** The branch had no commits of its own and moved to the upstream. */
    FAST_FORWARD,
    /** Every commit was replayed. */
    REBASED,
    /** A conflict stopped it; resolve, add and {@link RebaseCommand#resume()}. */
    CONFLICTS,
    /** It was aborted. */
    ABORTED
  }

  /**
   * One commit replayed.
   *
   * @param original the commit before the rebase
   * @param rewritten the commit it became
   */
  public record Rewrite(Oid original, Oid rewritten) {}

  /** Copies the lists. */
  public RebaseResult {
    rewrites = List.copyOf(rewrites);
    conflicts = List.copyOf(conflicts);
  }

  /** git's last line for the outcome, after a {@code CONFLICT} line per conflicted path. */
  @Override
  public String output() {
    return switch (outcome) {
      case UP_TO_DATE -> "Current branch " + GitCommandLine.shortName(branch) + " is up to date.";
      case FAST_FORWARD, REBASED -> "Successfully rebased and updated " + branch + ".";
      case CONFLICTS -> conflicts.stream()
          .map(path -> "CONFLICT (content): Merge conflict in " + path)
          .collect(Collectors.joining("\n"));
      case ABORTED -> "";
    };
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
