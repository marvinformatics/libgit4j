package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * {@code git diff}, from {@link Git#diff()}: set it up, then {@link #call()}. Without options it
 * shows the changes in the working tree not yet staged.
 */
public final class DiffCommand {

  private final Git git;
  private final List<String> pathspecs = new ArrayList<>();
  private boolean cached;
  private String revision;

  DiffCommand(Git git) {
    this.git = git;
  }

  /** {@code --cached}: the changes staged in the index, against HEAD or {@link #against}. */
  public DiffCommand cached() {
    cached = true;
    return this;
  }

  /** {@code <revision>}: compares with this commit instead of the index, or of HEAD with {@link #cached()}. */
  public DiffCommand against(String revision) {
    this.revision = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /** {@code -- <pathspec>...}: only the matching files. */
  public DiffCommand paths(String... pathspecs) {
    this.pathspecs.addAll(List.of(pathspecs));
    return this;
  }

  /**
   * Compares, as {@code git diff} does: the index with the working tree; with {@link #cached()},
   * HEAD, or nothing on an unborn branch, with the index; with {@link #against}, that commit with
   * the working tree, or with the index if also {@link #cached()}.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the revision matches nothing; {@link
   *     ErrorCode#BARE_REPO} in a bare repository, unless {@link #cached()}
   */
  public DiffResult call() {
    Repository repository = git.repo();
    git.reloadIndex();
    DiffOptions options = new DiffOptions().pathspecs(pathspecs);
    try (Diff diff = compare(repository, baseTree(repository), options)) {
      diff.findSimilar();
      String patch = diff.toText(DiffFormat.PATCH);
      return new DiffResult(GitCommandLine.git(arguments()), diff.deltas(), diff.stats(), patch);
    }
  }

  private Oid baseTree(Repository repository) {
    if (revision != null) {
      return treeOf(repository, revision);
    }
    if (cached) {
      return git.headCommit().map(head -> treeOf(repository, head.toString())).orElse(null);
    }
    return null;
  }

  private Diff compare(Repository repository, Oid tree, DiffOptions options) {
    if (cached) {
      return repository.diffTreeToIndex(tree, options);
    }
    if (revision != null) {
      return repository.diffTreeToWorkTreeWithIndex(tree, options);
    }
    return repository.diffIndexToWorkTree(options);
  }

  private static Oid treeOf(Repository repository, String revision) {
    try (GitObject object = repository.revParse(revision);
        Tree tree = object.peelToTree()) {
      return tree.id();
    }
  }

  private List<String> arguments() {
    List<String> arguments = new ArrayList<>(List.of("diff"));
    if (cached) {
      arguments.add("--cached");
    }
    if (revision != null) {
      arguments.add(revision);
    }
    if (!pathspecs.isEmpty()) {
      arguments.add("--");
      arguments.addAll(pathspecs);
    }
    return arguments;
  }
}
