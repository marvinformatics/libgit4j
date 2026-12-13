package com.marvinformatics.libgit4j;

import java.util.List;

/**
 * What {@code git cherry-pick} committed, and where it stopped.
 *
 * @param command such as {@code git cherry-pick topic~1 topic}
 * @param outcome whether every commit was picked, a conflict stopped the sequence, or it was aborted
 * @param commits the commits made, oldest first; empty with {@code -n}
 * @param conflicts the conflicted paths when a conflict stopped the sequence
 */
public record CherryPickResult(String command, Outcome outcome, List<CommitResult> commits, List<String> conflicts)
    implements GitResult {

  /** How the cherry-pick ended. */
  public enum Outcome {
    /** Every commit was applied. */
    PICKED,
    /** A content conflict stopped it; resolve, add and {@link CherryPickCommand#resume()}. */
    CONFLICTS,
    /**
     * A commit came out empty because HEAD already has its changes; the sequence stays in progress,
     * as git leaves it, for {@link CherryPickCommand#skip()} or {@link CherryPickCommand#abort()}.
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
  public CherryPickResult {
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
