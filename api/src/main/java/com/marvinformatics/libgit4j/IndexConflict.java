package com.marvinformatics.libgit4j;

import java.util.Optional;

/**
 * The three sides of a conflicted file, stages 1 to 3 of {@code git ls-files --unmerged} (git2-rs
 * {@code IndexConflict}). A side is empty when that commit has no such file, as when one side
 * deleted it.
 *
 * @param ancestor stage 1, the merge base's version
 * @param ours stage 2, our version
 * @param theirs stage 3, their version
 */
public record IndexConflict(Optional<IndexEntry> ancestor, Optional<IndexEntry> ours, Optional<IndexEntry> theirs) {

  /** The path of the conflicted file, from whichever side has it. */
  public String path() {
    return ours.or(() -> theirs).or(() -> ancestor).map(IndexEntry::path).orElseThrow();
  }
}
