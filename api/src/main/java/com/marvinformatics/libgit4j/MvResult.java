package com.marvinformatics.libgit4j;

import java.util.List;

/**
 * What {@code git mv} moved.
 *
 * @param command such as {@code git mv a.txt b.txt}
 * @param moves each source and where it went
 */
public record MvResult(String command, List<Move> moves) implements GitResult {

  /**
   * One source moved.
   *
   * @param source where it was, relative to the work tree
   * @param destination where it is now
   */
  public record Move(String source, String destination) {}

  /** Copies {@code moves}. */
  public MvResult {
    moves = List.copyOf(moves);
  }

  /** Nothing, as git prints nothing. */
  @Override
  public String output() {
    return "";
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
