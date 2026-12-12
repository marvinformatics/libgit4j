package com.marvinformatics.libgit4j;

/**
 * The commit {@code git commit} wrote.
 *
 * @param command such as {@code git commit -a -S -m ABC}
 * @param id the new commit
 * @param branch the branch it moved, such as {@code main}, or {@code HEAD} when detached
 * @param summary the first line of its message
 * @param stats what changed from its first parent, or from nothing for a root commit
 * @param root whether it has no parents
 */
public record CommitResult(String command, Oid id, String branch, String summary, DiffStats stats, boolean root)
    implements GitResult {

  /** How many files the commit changed. */
  public long filesChanged() {
    return stats.filesChanged();
  }

  /** {@code [main 1a2b3c4] ABC} and the change counts, as git prints them. */
  @Override
  public String output() {
    String where = branch.equals("HEAD") ? "detached HEAD" : branch;
    StringBuilder output = new StringBuilder(
        "[" + where + (root ? " (root-commit) " : " ") + GitCommandLine.shortId(id) + "] " + summary);
    output.append("\n ").append(count(stats.filesChanged(), "file")).append(" changed");
    if (stats.insertions() > 0) {
      output.append(", ").append(count(stats.insertions(), "insertion")).append("(+)");
    }
    if (stats.deletions() > 0) {
      output.append(", ").append(count(stats.deletions(), "deletion")).append("(-)");
    }
    return output.toString();
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }

  private static String count(long count, String noun) {
    return count + " " + noun + (count == 1 ? "" : "s");
  }
}
