package com.marvinformatics.libgit4j;

import java.util.Optional;

/**
 * What {@code git pull} fetched and did with it.
 *
 * @param command {@code git pull}
 * @param fetch what the fetch moved
 * @param outcome whether the branch was up to date, fast-forwarded or merged
 * @param before the commit HEAD pointed to before; empty on an unborn branch
 * @param head the commit HEAD points to now
 */
public record PullResult(String command, FetchResult fetch, Outcome outcome, Optional<Oid> before, Oid head)
    implements GitResult {

  /** What the pull did to the current branch. */
  public enum Outcome {
    /** Nothing: the upstream had no new commits. */
    UP_TO_DATE,
    /** Moved the branch to the upstream's tip. */
    FAST_FORWARD,
    /** Committed a merge of the upstream. */
    MERGE
  }

  /** The fetch's output, then {@code Already up to date.}, {@code Fast-forward} or the merge, as git prints them. */
  @Override
  public String output() {
    String fetched = fetch.output().isEmpty() ? "" : fetch.output() + "\n";
    return fetched + switch (outcome) {
      case UP_TO_DATE -> "Already up to date.";
      case FAST_FORWARD -> before
          .map(id -> "Updating " + GitCommandLine.shortId(id) + ".." + GitCommandLine.shortId(head) + "\n")
          .orElse("") + "Fast-forward";
      case MERGE -> "Merge made by the 'ort' strategy.";
    };
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
