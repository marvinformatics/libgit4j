package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Optional;

/**
 * Where {@code git reset} left HEAD.
 *
 * @param command such as {@code git reset --hard HEAD~1}
 * @param head the commit HEAD points to after the reset; empty on an unborn branch
 * @param paths the pathspecs whose index entries were reset; empty when HEAD moved
 * @param summary the first line of the message of the commit HEAD moved to; empty for {@link #paths}
 * @param hard whether the working tree was reset too
 */
public record ResetResult(String command, Optional<Oid> head, List<String> paths, String summary, boolean hard)
    implements GitResult {

  /** Copies {@code paths}. */
  public ResetResult {
    paths = List.copyOf(paths);
  }

  /**
   * {@code HEAD is now at 1a2b3c4 Summary} after {@code --hard} and nothing otherwise. The {@code
   * Unstaged changes after reset:} list git prints after a mixed reset is not produced.
   */
  @Override
  public String output() {
    return hard ? "HEAD is now at " + GitCommandLine.shortId(head.orElseThrow()) + " " + summary : "";
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
