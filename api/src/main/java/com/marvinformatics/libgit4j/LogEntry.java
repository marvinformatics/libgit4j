package com.marvinformatics.libgit4j;

import java.util.stream.Collectors;

/**
 * One commit {@code git log} lists.
 *
 * @param id the commit
 * @param author who wrote it, and when
 * @param committer who committed it, and when
 * @param message its whole message
 */
public record LogEntry(Oid id, Signature author, Signature committer, String message) {

  /**
   * The first paragraph of the message on one line, its lines joined by spaces, as {@code git log
   * --oneline} shows it and {@code git_commit_summary} returns it.
   */
  public String summary() {
    return message.strip().lines().takeWhile(line -> !line.isBlank()).map(String::strip)
        .collect(Collectors.joining(" "));
  }
}
