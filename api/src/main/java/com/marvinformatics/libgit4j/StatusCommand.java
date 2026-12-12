package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;

/** {@code git status}, from {@link Git#status()}: set it up, then {@link #call()}. */
public final class StatusCommand {

  private final Git git;
  private final List<String> pathspecs = new ArrayList<>();
  private boolean untracked = true;
  private boolean ignored;

  StatusCommand(Git git) {
    this.git = git;
  }

  /** {@code -- <pathspec>...}: only paths that match. */
  public StatusCommand paths(String... pathspecs) {
    this.pathspecs.addAll(List.of(pathspecs));
    return this;
  }

  /** {@code --untracked-files=no} when {@code false}. */
  public StatusCommand untracked(boolean untracked) {
    this.untracked = untracked;
    return this;
  }

  /** {@code --ignored}: also lists ignored files. */
  public StatusCommand ignored() {
    ignored = true;
    return this;
  }

  /** Compares HEAD, the index and the working tree. */
  public StatusResult call() {
    git.reloadIndex();
    List<StatusEntry> entries = git.repo().statuses(
        new StatusOptions().pathspecs(pathspecs).includeUntracked(untracked).includeIgnored(ignored));
    List<String> arguments = new ArrayList<>(List.of("status"));
    if (!untracked) {
      arguments.add("--untracked-files=no");
    }
    if (ignored) {
      arguments.add("--ignored");
    }
    if (!pathspecs.isEmpty()) {
      arguments.add("--");
      arguments.addAll(pathspecs);
    }
    String head = git.headTarget();
    return new StatusResult(GitCommandLine.git(arguments), GitCommandLine.shortName(head), entries);
  }
}
