package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code git revert --no-edit}, from {@link Git#revert()}: name the commits, then {@link #call()}.
 * A stopped sequence is kept in {@code .git/sequencer} as git keeps it, so {@code git revert
 * --continue} can finish what this started, and {@link #resume()} what git started.
 */
public final class RevertCommand {

  private final Git git;
  private final List<String> revisions = new ArrayList<>();
  private boolean noCommit;
  private Integer mainline;
  private boolean resume;
  private boolean abort;

  RevertCommand(Git git) {
    this.git = git;
  }

  /** The commits to revert, in the order to revert them, such as {@code HEAD} and {@code HEAD~1}. */
  public RevertCommand commits(String... revisions) {
    this.revisions.addAll(List.of(revisions));
    return this;
  }

  /** {@code -n}: applies the reverse changes to the index and the work tree without committing them. */
  public RevertCommand noCommit() {
    noCommit = true;
    return this;
  }

  /** {@code -m <parent>}: reverts a merge commit relative to that parent, counted from 1. */
  public RevertCommand mainline(int parent) {
    mainline = parent;
    return this;
  }

  /**
   * {@code --continue}: commits the resolved revert and goes on with the rest of the sequence,
   * whether libgit4j or git stopped it.
   */
  public RevertCommand resume() {
    resume = true;
    return this;
  }

  /**
   * {@code --abort}: moves HEAD back to where the sequence started and, as {@code git reset --merge}
   * does, resets only the paths it touched, so a local change to any other file survives. If HEAD
   * moved since the sequence stopped, it only drops the sequence, logs a warning as git does, and
   * ends with {@link RevertResult.Outcome#ABORTED_WITHOUT_REWINDING}. It
   * fails with {@link ErrorCode#CONFLICT} and changes nothing if a path it would reset has an
   * unstaged change.
   */
  public RevertCommand abort() {
    abort = true;
    return this;
  }

  /**
   * Reverts each commit and commits the result as the {@link Git}'s identity, with git's message
   * {@code Revert "<summary>"} and {@code This reverts commit <id>.}. A content conflict stops the
   * sequence with {@link RevertResult.Outcome#CONFLICTS}, leaving the conflicts in the index and the
   * work tree, as git does.
   *
   * @throws GitException {@link ErrorCode#INVALID} if the settings contradict each other, such as
   *     commits with {@link #resume()}, or no commits; {@link ErrorCode#CONFLICT} if local changes
   *     would be overwritten, before the commit that hit them changes anything; {@link
   *     ErrorCode#UNMERGED} if {@link #resume()} finds conflicts left; {@link ErrorCode#NOT_FOUND} if
   *     there is nothing to resume or abort
   */
  public RevertResult call() {
    Sequencer sequencer = new Sequencer(git, Sequencer.Action.REVERT);
    List<String> arguments = Sequences.arguments(
        Sequencer.Action.REVERT, revisions, noCommit, mainline, resume, abort, ErrorClass.REVERT);
    Sequencer.Outcome outcome = resume ? sequencer.resume()
        : abort ? sequencer.abort()
        : sequencer.start(
            Sequences.commits(git, revisions), new Sequencer.Options(noCommit, mainline == null ? 0 : mainline));
    RevertResult.Outcome result = outcome.aborted() && !outcome.rewound()
        ? RevertResult.Outcome.ABORTED_WITHOUT_REWINDING
        : outcome.aborted() ? RevertResult.Outcome.ABORTED
        : outcome.conflicts().isEmpty() ? RevertResult.Outcome.REVERTED
        : RevertResult.Outcome.CONFLICTS;
    return new RevertResult(GitCommandLine.git(arguments), result, outcome.commits(), outcome.conflicts());
  }
}
