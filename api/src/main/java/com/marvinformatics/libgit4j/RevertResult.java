package com.marvinformatics.libgit4j;

import java.util.List;

/**
 * What {@code git revert} committed, and where it stopped.
 *
 * @param command such as {@code git revert --no-edit HEAD}
 * @param outcome whether every commit was reverted, a conflict stopped the sequence, or it was aborted
 * @param commits the reverting commits made, in order; empty with {@code -n}
 * @param conflicts the conflicted paths when a conflict stopped the sequence
 */
public record RevertResult(String command, Outcome outcome, List<CommitResult> commits, List<String> conflicts)
    implements GitResult {

  /** How the revert ended. */
  public enum Outcome {
    /** Every commit was reverted. */
    REVERTED,
    /** A content conflict stopped it; resolve, add and {@link RevertCommand#resume()}. */
    CONFLICTS,
    /**
     * A revert came out empty because HEAD no longer has the changes; the sequence stays in progress,
     * as git leaves it, for {@link RevertCommand#skip()} or {@link RevertCommand#abort()}.
     */
    EMPTY,
    /** It was aborted. */
    ABORTED,
    /**
     * It was aborted without rewinding, because HEAD moved since the sequence stopped: the sequence
     * is dropped and HEAD, the index and the work tree are left as they are, as git does.
     */
    ABORTED_WITHOUT_REWINDING
  }

  /** Copies the lists. */
  public RevertResult {
    commits = List.copyOf(commits);
    conflicts = List.copyOf(conflicts);
  }

  /** Each commit made as {@link CommitResult#output()} prints it, then a {@code CONFLICT} line per conflicted path. */
  @Override
  public String output() {
    return Sequences.output(commits, conflicts);
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
