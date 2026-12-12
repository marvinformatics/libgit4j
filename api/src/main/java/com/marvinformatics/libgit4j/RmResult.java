package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.stream.Collectors;

/**
 * What {@code git rm} removed.
 *
 * @param command such as {@code git rm -- a.txt}
 * @param removed the paths removed from the index, sorted
 */
public record RmResult(String command, List<String> removed) implements GitResult {

  /** Copies {@code removed}. */
  public RmResult {
    removed = List.copyOf(removed);
  }

  /** {@code rm '<path>'} per path, as git prints it. */
  @Override
  public String output() {
    return removed.stream().map(path -> "rm '" + path + "'").collect(Collectors.joining("\n"));
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
