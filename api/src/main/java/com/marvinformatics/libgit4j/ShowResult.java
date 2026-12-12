package com.marvinformatics.libgit4j;

import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * The commit {@code git show} showed and what it changed from its first parent. Only the commit
 * header and that first-parent patch are produced: an annotated tag's own header and a merge's
 * combined diff are not.
 *
 * @param command such as {@code git show v1.0}
 * @param id the commit, a tag peeled to the commit it names
 * @param author who wrote it, and when
 * @param message its whole message
 * @param stats what it changed from its first parent, or from nothing for a root commit
 * @param patch that change as {@code git diff} prints it
 */
public record ShowResult(String command, Oid id, Signature author, String message, DiffStats stats, String patch)
    implements GitResult {

  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE MMM d HH:mm:ss yyyy Z", Locale.ROOT);

  /**
   * The commit header, the indented message and the first-parent patch; no tag header and no
   * combined diff for a merge, which {@code git show} would also print.
   */
  @Override
  public String output() {
    String indented = message.strip().lines().map(line -> "    " + line).collect(Collectors.joining("\n"));
    return "commit " + id + "\nAuthor: " + author.name() + " <" + author.email() + ">\nDate:   "
        + DATE.format(author.when()) + "\n\n" + indented + (patch.isEmpty() ? "" : "\n\n" + patch.stripTrailing());
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
