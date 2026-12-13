package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code git cherry-pick}, from {@link Git#cherryPick()}: name the commits, then {@link #call()}.
 * A stopped sequence is kept in {@code .git/sequencer} as git keeps it, so {@code git cherry-pick
 * --continue} can finish what this started, and {@link #resume()} what git started.
 */
public final class CherryPickCommand {

  private final Git git;
  private final List<String> revisions = new ArrayList<>();
  private boolean noCommit;
  private Integer mainline;
  private boolean resume;
  private boolean skip;
  private boolean abort;

  CherryPickCommand(Git git) {
    this.git = git;
  }

  /** The commits to apply, oldest first, such as {@code topic~1} and {@code topic}. */
  public CherryPickCommand commits(String... revisions) {
    this.revisions.addAll(List.of(revisions));
    return this;
  }

  /** {@code -n}: applies the changes to the index and the work tree without committing them. */
  public CherryPickCommand noCommit() {
    noCommit = true;
    return this;
  }

  /** {@code -m <parent>}: picks a merge commit's changes relative to that parent, counted from 1. */
  public CherryPickCommand mainline(int parent) {
    mainline = parent;
    return this;
  }

  /**
   * {@code --continue}: commits the resolved commit, keeping its author, and goes on with the rest of
   * the sequence, whether libgit4j or git stopped it. Like git, it refuses a revert in progress with
   * {@link ErrorCode#INVALID}, and staged changes when no commit is pending with {@link
   * ErrorCode#CONFLICT}.
   */
  public CherryPickCommand resume() {
    resume = true;
    return this;
  }

  /**
   * {@code --skip}: drops the stopped commit's changes, as {@code git reset --merge} does, and goes on
   * with the rest of the sequence; the way on after {@link CherryPickResult.Outcome#EMPTY}.
   */
  public CherryPickCommand skip() {
    skip = true;
    return this;
  }

  /**
   * {@code --abort}, which, as in git, also aborts a revert: moves HEAD back to where the sequence
   * started and, as {@code git reset --merge}
   * does, resets only the paths it touched, so a local change to any other file survives. If HEAD
   * moved since the sequence stopped, it only drops the sequence, logs a warning as git does, and
   * ends with {@link CherryPickResult.Outcome#ABORTED_WITHOUT_REWINDING}. It
   * fails with {@link ErrorCode#CONFLICT} and changes nothing if a path it would reset has an
   * unstaged change.
   */
  public CherryPickCommand abort() {
    abort = true;
    return this;
  }

  /**
   * Applies each commit and commits it with its author and message and the {@link Git}'s committer.
   * A content conflict stops the sequence with {@link CherryPickResult.Outcome#CONFLICTS}, leaving
   * the conflicts in the index and the work tree, as git does; a commit whose changes HEAD already
   * has stops it with {@link CherryPickResult.Outcome#EMPTY}, for {@link #skip()} or {@link #abort()}.
   *
   * @throws GitException {@link ErrorCode#INVALID} if the settings contradict each other, such as
   *     commits with {@link #resume()}, or no commits, or {@link #skip()} finds no stopped commit;
   *     {@link ErrorCode#CONFLICT} if local changes would be overwritten, before the commit that hit
   *     them changes anything; {@link ErrorCode#UNMERGED} if {@link #resume()} finds conflicts left;
   *     {@link ErrorCode#NOT_FOUND} if there is nothing to resume, skip or abort
   */
  public CherryPickResult call() {
    List<String> controls = Sequences.controls(resume, skip, abort);
    List<String> arguments = Sequences.arguments(
        Sequencer.Action.PICK, revisions, noCommit, mainline, controls, ErrorClass.CHERRYPICK);
    Sequencer.Outcome outcome = Sequences.run(git, Sequencer.Action.PICK, revisions, noCommit, mainline, controls);
    CherryPickResult.Outcome result = switch (outcome.end()) {
      case DONE -> CherryPickResult.Outcome.PICKED;
      case CONFLICTS -> CherryPickResult.Outcome.CONFLICTS;
      case EMPTY -> CherryPickResult.Outcome.EMPTY;
      case ABORTED -> CherryPickResult.Outcome.ABORTED;
      case ABORTED_WITHOUT_REWINDING -> CherryPickResult.Outcome.ABORTED_WITHOUT_REWINDING;
    };
    return new CherryPickResult(GitCommandLine.git(arguments), result, outcome.commits(), outcome.conflicts());
  }
}
