package com.marvinformatics.libgit4j;

import java.util.List;

/**
 * The changes {@code git diff} found.
 *
 * @param command such as {@code git diff --cached}
 * @param deltas one per changed file
 * @param stats how many files, insertions and deletions
 * @param patch the changes as {@code git diff} prints them, empty when nothing changed
 */
public record DiffResult(String command, List<DiffDelta> deltas, DiffStats stats, String patch)
    implements GitResult {

  /** Copies {@code deltas}. */
  public DiffResult {
    deltas = List.copyOf(deltas);
  }

  /** The patch, as {@code git diff} prints it. */
  @Override
  public String output() {
    return patch.stripTrailing();
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
