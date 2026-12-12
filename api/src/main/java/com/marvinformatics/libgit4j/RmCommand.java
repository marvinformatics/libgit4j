package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** {@code git rm}, from {@link Git#rm()}: set it up, then {@link #call()}. */
public final class RmCommand {

  private final Git git;
  private final List<String> pathspecs = new ArrayList<>();
  private boolean cached;

  RmCommand(Git git) {
    this.git = git;
  }

  /** {@code <pathspec>...}, relative to the working tree, not to the current directory. */
  public RmCommand paths(String... pathspecs) {
    this.pathspecs.addAll(List.of(pathspecs));
    return this;
  }

  /** {@code --cached}: removes the files from the index only, leaving them in the working tree. */
  public RmCommand cached() {
    cached = true;
    return this;
  }

  /**
   * Removes the matching files from the index and, unless {@link #cached()}, from the working tree
   * with the directories that leaves empty.
   *
   * @throws IllegalArgumentException if no paths are given
   * @throws GitException {@link ErrorCode#NOT_FOUND} if they match no tracked file; {@link
   *     ErrorCode#MODIFIED} if, without {@link #cached()}, a matching file differs from HEAD in the
   *     index or the working tree; either way nothing is removed. {@link ErrorCode#BARE_REPO} in a
   *     bare repository
   */
  public RmResult call() {
    if (pathspecs.isEmpty()) {
      throw new IllegalArgumentException("No pathspec was given. Which files should I remove?");
    }
    Repository repository = git.repo();
    Path workTree = repository.workTree().orElseThrow(
        () -> Git.error(
            ErrorCode.BARE_REPO, ErrorClass.REPOSITORY, "this operation must be run in a work tree"));
    if (!cached) {
      repository.statuses(new StatusOptions().pathspecs(pathspecs).includeUntracked(false)).stream()
          .findFirst()
          .ifPresent(changed -> {
            throw Git.error(
                ErrorCode.MODIFIED,
                ErrorClass.INDEX,
                "'" + changed.path() + "' has changes staged in the index or local modifications");
          });
    }
    Set<String> removed = new TreeSet<>();
    try (Index index = repository.index()) {
      index.entries().forEach(entry -> removed.add(entry.path()));
      index.removeAll(pathspecs);
      index.entries().forEach(entry -> removed.remove(entry.path()));
      if (removed.isEmpty()) {
        throw Git.error(
            ErrorCode.NOT_FOUND, ErrorClass.INDEX, "pathspec '" + pathspecs.getFirst() + "' did not match any files");
      }
      index.write();
    }
    if (!cached) {
      removed.forEach(path -> deleteWithEmptyParents(workTree, workTree.resolve(path)));
    }
    List<String> arguments = new ArrayList<>(List.of("rm"));
    if (cached) {
      arguments.add("--cached");
    }
    arguments.add("--");
    arguments.addAll(pathspecs);
    return new RmResult(GitCommandLine.git(arguments), List.copyOf(removed));
  }

  private static void deleteWithEmptyParents(Path workTree, Path file) {
    try {
      Files.deleteIfExists(file);
      for (Path directory = file.getParent(); !directory.equals(workTree); directory = directory.getParent()) {
        Files.delete(directory);
      }
    } catch (DirectoryNotEmptyException stillHoldsOtherFiles) {
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
