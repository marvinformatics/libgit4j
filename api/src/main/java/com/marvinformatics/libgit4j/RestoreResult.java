package com.marvinformatics.libgit4j;

import java.util.List;

/**
 * What {@code git restore} restored. git prints nothing.
 *
 * @param command such as {@code git restore --staged -- README.md}
 * @param paths the pathspecs restored
 */
public record RestoreResult(String command, List<String> paths) implements GitResult {

  /** Copies {@code paths}. */
  public RestoreResult {
    paths = List.copyOf(paths);
  }

  /** Nothing, as git prints. */
  @Override
  public String output() {
    return "";
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
