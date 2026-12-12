package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The commits {@code git log} listed, newest first.
 *
 * @param command such as {@code git log --oneline -n 10 main}
 * @param entries one per commit
 */
public record LogResult(String command, List<LogEntry> entries) implements GitResult {

  /** Copies {@code entries}. */
  public LogResult {
    entries = List.copyOf(entries);
  }

  /** A line per commit, its short id and summary, as {@code git log --oneline} prints them. */
  @Override
  public String output() {
    return entries.stream()
        .map(entry -> GitCommandLine.shortId(entry.id()) + " " + entry.summary())
        .collect(Collectors.joining("\n"));
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
