package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Optional;

/**
 * The remote-tracking branches {@code git fetch} moved.
 *
 * @param command such as {@code git fetch}
 * @param url where it fetched from, without a password or token
 * @param updates each remote-tracking branch that is new or moved
 */
public record FetchResult(String command, String url, List<Update> updates) implements GitResult {

  /** Copies {@code updates}. */
  public FetchResult {
    updates = List.copyOf(updates);
  }

  /**
   * One remote-tracking branch the fetch moved.
   *
   * @param name such as {@code refs/remotes/origin/main}
   * @param oldId where it was; empty for a new branch
   * @param newId where it is now
   */
  public record Update(String name, Optional<Oid> oldId, Oid newId) {}

  /** {@code From <url>} and a line per branch, as git prints them; empty when nothing moved. */
  @Override
  public String output() {
    if (updates.isEmpty()) {
      return "";
    }
    StringBuilder output = new StringBuilder("From " + url);
    for (Update update : updates) {
      String tracking = GitCommandLine.shortName(update.name());
      String branch = tracking.substring(tracking.indexOf('/') + 1);
      output.append('\n');
      if (update.oldId().isEmpty()) {
        output.append(" * [new branch]      ").append(branch).append(" -> ").append(tracking);
      } else {
        output.append("   ").append(GitCommandLine.shortId(update.oldId().get())).append("..")
            .append(GitCommandLine.shortId(update.newId())).append("  ").append(branch).append(" -> ").append(tracking);
      }
    }
    return output.toString();
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
