package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * What {@code git branch} created, deleted or listed.
 *
 * @param command such as {@code git branch topic origin/main}
 * @param branches the branch created or deleted, or the local branches listed, sorted by name
 * @param current the branch HEAD is on, such as {@code main}, or {@code HEAD} when detached
 * @param id the commit the created branch points to, or the deleted branch pointed to; empty for a
 *     listing
 * @param deleted whether the branch was deleted
 */
public record BranchResult(String command, List<String> branches, String current, Optional<Oid> id, boolean deleted)
    implements GitResult {

  /** Copies {@code branches}. */
  public BranchResult {
    branches = List.copyOf(branches);
  }

  /**
   * {@code Deleted branch topic (was 1a2b3c4).} after a delete, a line per branch with {@code *} on
   * the current one after a listing, and nothing after a create, as git prints them.
   */
  @Override
  public String output() {
    if (deleted) {
      return "Deleted branch " + branches.getFirst() + " (was " + GitCommandLine.shortId(id.orElseThrow()) + ").";
    }
    if (id.isPresent()) {
      return "";
    }
    return branches.stream()
        .map(branch -> (branch.equals(current) ? "* " : "  ") + branch)
        .collect(Collectors.joining("\n"));
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
