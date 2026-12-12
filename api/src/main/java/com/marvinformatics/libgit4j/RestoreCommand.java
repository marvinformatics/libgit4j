package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * {@code git restore}, from {@link Git#restore()}: set it up, then {@link #call()}. Without options it
 * discards the unstaged changes to the {@link #paths}, restoring them from the index.
 */
public final class RestoreCommand {

  private final Git git;
  private final List<String> paths = new ArrayList<>();
  private String source;
  private boolean staged;
  private boolean worktree;

  RestoreCommand(Git git) {
    this.git = git;
  }

  /** {@code <pathspec>...} to restore. */
  public RestoreCommand paths(String... pathspecs) {
    paths.addAll(List.of(pathspecs));
    return this;
  }

  /** {@code --source=<tree>}: restores from this revision instead of the index, or HEAD with {@link #staged()}. */
  public RestoreCommand source(String revision) {
    this.source = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /** {@code --staged}: restores the index, unstaging the changes, instead of the working tree. */
  public RestoreCommand staged() {
    staged = true;
    return this;
  }

  /** {@code --worktree}: with {@link #staged()}, restores the working tree too. */
  public RestoreCommand worktree() {
    worktree = true;
    return this;
  }

  /**
   * Restores the paths; changes to them in what it restores are lost.
   *
   * @throws GitException {@link ErrorCode#INVALID} if there are no {@link #paths}; {@link
   *     ErrorCode#NOT_FOUND} if the source matches nothing; {@link ErrorCode#BARE_REPO} in a bare
   *     repository
   */
  public RestoreResult call() {
    if (paths.isEmpty()) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.CHECKOUT, "you must specify path(s) to restore");
    }
    Repository repository = git.repo();
    git.reloadIndex();
    boolean restoresWorktree = worktree || !staged;
    if (staged) {
      unstage(repository);
    }
    if (restoresWorktree) {
      CheckoutOptions options = new CheckoutOptions().force(true).paths(paths);
      if (source == null || staged) {
        repository.checkoutIndex(null, options);
      } else {
        try (GitObject tree = repository.revParse(source)) {
          repository.checkoutTree(tree, options.keepIndex());
        }
      }
    }
    return new RestoreResult(GitCommandLine.git(arguments()), paths);
  }

  private void unstage(Repository repository) {
    String from = source != null ? source : git.headCommit().map(Oid::toString).orElse(null);
    if (from == null) {
      repository.resetDefault(null, paths);
      return;
    }
    try (GitObject object = repository.revParse(from)) {
      repository.resetDefault(object, paths);
    }
  }

  private List<String> arguments() {
    List<String> arguments = new ArrayList<>(List.of("restore"));
    if (source != null) {
      arguments.add("--source=" + source);
    }
    if (staged) {
      arguments.add("--staged");
    }
    if (staged && worktree) {
      arguments.add("--worktree");
    }
    arguments.add("--");
    arguments.addAll(paths);
    return arguments;
  }
}
