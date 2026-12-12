package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * What {@code git stash} saved, applied, dropped or listed.
 *
 * @param command such as {@code git stash push -m wip} or {@code git stash pop}
 * @param outcome what the command did
 * @param id the stash saved, applied, dropped or conflicting; empty for a listing or nothing saved
 * @param entries the stash saved, dropped or popped, or every stash listed, newest first; empty
 *     otherwise
 * @param conflicts the conflicted paths when applying the stash conflicted
 */
public record StashResult(
    String command, Outcome outcome, Optional<Oid> id, List<StashEntry> entries, List<String> conflicts)
    implements GitResult {

  /** What {@code git stash} did. */
  public enum Outcome {
    /** A push saved the local changes and reset them. */
    SAVED,
    /** A push found no local changes. */
    NOTHING_TO_SAVE,
    /** An apply applied the stash and kept it. */
    APPLIED,
    /** A drop removed the stash, or a pop applied and removed it. */
    DROPPED,
    /** A list listed the stashes. */
    LISTED,
    /** A pop or apply left conflicts and kept the stash. */
    CONFLICTS
  }

  /** Copies the lists. */
  public StashResult {
    entries = List.copyOf(entries);
    conflicts = List.copyOf(conflicts);
  }

  /**
   * The line git prints for a push, a drop or a pop, a line per stash for a list, and a {@code
   * CONFLICT} line per conflicted path; the status git prints after an apply or a pop is not
   * produced.
   */
  @Override
  public String output() {
    return switch (outcome) {
      case SAVED -> "Saved working directory and index state " + entries.getFirst().message();
      case NOTHING_TO_SAVE -> "No local changes to save";
      case APPLIED -> "";
      case DROPPED -> "Dropped refs/stash@{" + entries.getFirst().index() + "} (" + id.orElseThrow() + ")";
      case LISTED -> entries.stream()
          .map(entry -> "stash@{" + entry.index() + "}: " + entry.message())
          .collect(Collectors.joining("\n"));
      case CONFLICTS -> conflicts.stream()
          .map(path -> "CONFLICT (content): Merge conflict in " + path)
          .collect(Collectors.joining("\n"));
    };
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
