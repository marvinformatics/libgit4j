package com.marvinformatics.libgit4j;

import java.util.List;

/**
 * What {@code git add} did; like git, it prints nothing.
 *
 * @param command such as {@code git add -A}
 * @param pathspecs the pathspecs staged, empty for the whole working tree
 */
public record AddResult(String command, List<String> pathspecs) implements GitResult {

  /** Copies {@code pathspecs}. */
  public AddResult {
    pathspecs = List.copyOf(pathspecs);
  }

  @Override
  public String output() {
    return "";
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
