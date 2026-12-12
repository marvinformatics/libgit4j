package com.marvinformatics.libgit4j;

/**
 * Where {@code git switch} or {@code git checkout} left HEAD.
 *
 * @param command such as {@code git switch -c topic origin/main}
 * @param branch the branch HEAD is now on, such as {@code topic}, or {@code HEAD} when detached
 * @param head the commit HEAD now points to
 * @param created whether the branch was created
 * @param summary the first line of that commit's message
 */
public record CheckoutResult(String command, String branch, Oid head, boolean created, String summary)
    implements GitResult {

  /**
   * {@code Switched to branch 'topic'}, {@code Switched to a new branch 'topic'} or {@code HEAD is now
   * at 1a2b3c4 Summary}, as git prints them.
   */
  @Override
  public String output() {
    if (branch.equals("HEAD")) {
      return "HEAD is now at " + GitCommandLine.shortId(head) + " " + summary;
    }
    return (created ? "Switched to a new branch '" : "Switched to branch '") + branch + "'";
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
