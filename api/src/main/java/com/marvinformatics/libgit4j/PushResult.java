package com.marvinformatics.libgit4j;

import java.util.List;

/**
 * What {@code git push} updated on the remote.
 *
 * @param command such as {@code git push}
 * @param url where it pushed, without a password or token
 * @param updates each remote reference the push updated, with its old and new ids; a zero old id
 *     is a new reference, a zero new id a deleted one
 */
public record PushResult(String command, String url, List<PushUpdate> updates) implements GitResult {

  /** Copies {@code updates}. */
  public PushResult {
    updates = List.copyOf(updates);
  }

  /** {@code To <url>} and a line per reference, as git prints them. */
  @Override
  public String output() {
    if (updates.isEmpty()) {
      return "Everything up-to-date";
    }
    StringBuilder output = new StringBuilder("To " + url);
    for (PushUpdate update : updates) {
      String source = GitCommandLine.shortName(update.sourceRefname());
      String destination = GitCommandLine.shortName(update.destinationRefname());
      output.append('\n');
      if (update.newId().isZero()) {
        output.append(" - [deleted]         ").append(destination);
      } else if (update.oldId().isZero()) {
        String kind = update.destinationRefname().startsWith("refs/tags/") ? "[new tag]   " : "[new branch]";
        output.append(" * ").append(kind).append("      ").append(source).append(" -> ").append(destination);
      } else {
        String range = GitCommandLine.shortId(update.oldId()) + ".." + GitCommandLine.shortId(update.newId());
        output.append("   ").append(range).append("  ").append(source).append(" -> ").append(destination);
      }
    }
    return output.toString();
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
