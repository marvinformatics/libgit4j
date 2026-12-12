package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;

/** {@code git add}, from {@link Git#add()}: set it up, then {@link #call()}. */
public final class AddCommand {

  private final Git git;
  private final List<String> pathspecs = new ArrayList<>();
  private boolean all;
  private boolean update;

  AddCommand(Git git) {
    this.git = git;
  }

  /** {@code <pathspec>...}, relative to the working tree, not to the current directory; {@code .} is all of it. */
  public AddCommand paths(String... pathspecs) {
    this.pathspecs.addAll(List.of(pathspecs));
    return this;
  }

  /** {@code -A}: every new, changed and deleted file, of the whole working tree unless paths are given. */
  public AddCommand all() {
    all = true;
    return this;
  }

  /** {@code -u}: changed and deleted tracked files only; new files stay untracked. */
  public AddCommand update() {
    update = true;
    return this;
  }

  /**
   * Stages the files and writes the index.
   *
   * @throws IllegalStateException if neither paths nor {@link #all()} or {@link #update()} are given,
   *     as {@code git add} alone refuses
   * @throws GitException {@link ErrorCode#BARE_REPO} in a bare repository
   */
  public AddResult call() {
    if (pathspecs.isEmpty() && !all && !update) {
      throw new IllegalStateException("Nothing specified, nothing added.");
    }
    try (Index index = git.repo().index()) {
      if (update) {
        index.updateAll(pathspecs);
      } else {
        index.addAll(pathspecs);
      }
      index.write();
    }
    List<String> arguments = new ArrayList<>(List.of("add"));
    if (update) {
      arguments.add("-u");
    } else if (all) {
      arguments.add("-A");
    }
    if (!pathspecs.isEmpty()) {
      arguments.add("--");
      arguments.addAll(pathspecs);
    }
    return new AddResult(GitCommandLine.git(arguments), List.copyOf(pathspecs));
  }
}
