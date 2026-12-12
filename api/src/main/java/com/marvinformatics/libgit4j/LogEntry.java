package com.marvinformatics.libgit4j;

/**
 * One commit {@code git log} lists.
 *
 * @param id the commit
 * @param author who wrote it, and when
 * @param committer who committed it, and when
 * @param message its whole message
 */
public record LogEntry(Oid id, Signature author, Signature committer, String message) {

  /** The first line of the message, as {@code git log --oneline} shows it. */
  public String summary() {
    return message.lines().findFirst().orElse("");
  }
}
