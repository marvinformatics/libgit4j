package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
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
  private boolean recursive;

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

  /** {@code -r}: lets a pathspec that names a directory remove the files under it. */
  public RmCommand recursive() {
    recursive = true;
    return this;
  }

  /**
   * Removes the matching files from the index and, unless {@link #cached()}, from the working tree
   * with the directories that leaves empty. A file already deleted from the working tree is removed
   * from the index even with staged changes, as {@code rm f; git rm f} does.
   *
   * @throws IllegalArgumentException if no paths are given
   * @throws GitException {@link ErrorCode#NOT_FOUND} if they match no tracked file; {@link
   *     ErrorCode#MODIFIED} if, without {@link #cached()}, a matching file differs from HEAD in the
   *     index or the working tree, or, with it, its staged content differs from both HEAD and the
   *     file, so removing it would lose that content; {@link ErrorCode#INVALID} if, without {@link
   *     #recursive()}, a
   *     pathspec names a directory, as {@code git rm} refuses one without {@code -r}; in each case
   *     nothing is removed. {@link ErrorCode#BARE_REPO} in a bare repository
   */
  public RmResult call() {
    if (pathspecs.isEmpty()) {
      throw new IllegalArgumentException("No pathspec was given. Which files should I remove?");
    }
    Repository repository = git.repo();
    Path workTree = repository.workTree().orElseThrow(
        () -> Git.error(
            ErrorCode.BARE_REPO, ErrorClass.REPOSITORY, "this operation must be run in a work tree"));
    git.reloadIndex();
    if (!cached) {
      repository.statuses(new StatusOptions().pathspecs(pathspecs).includeUntracked(false)).stream()
          .filter(entry -> !entry.status().contains(Status.WORKTREE_DELETED))
          .filter(entry -> !entry.status().equals(Set.of(Status.INDEX_DELETED)))
          .findFirst()
          .ifPresent(changed -> {
            throw Git.error(
                ErrorCode.MODIFIED,
                ErrorClass.INDEX,
                "'" + changed.path() + "' has changes staged in the index or local modifications");
          });
    } else {
      repository.statuses(new StatusOptions().pathspecs(pathspecs).includeUntracked(false)).stream()
          .filter(RmCommand::stagedDiffersFromBothHeadAndFile)
          .findFirst()
          .ifPresent(changed -> {
            throw Git.error(
                ErrorCode.MODIFIED,
                ErrorClass.INDEX,
                "'" + changed.path() + "' has staged content different from both the file and the HEAD");
          });
    }
    Set<String> removed = new TreeSet<>();
    try (Index index = repository.index()) {
      try {
        removeFromIndex(index, removed);
      } catch (RuntimeException | Error failure) {
        Failures.cleanUpAfter(failure, () -> index.read(true));
        throw failure;
      }
    }
    if (!cached) {
      removed.forEach(path -> deleteWithEmptyParents(workTree, workTree.resolve(path)));
    }
    List<String> arguments = new ArrayList<>(List.of("rm"));
    if (cached) {
      arguments.add("--cached");
    }
    if (recursive) {
      arguments.add("-r");
    }
    arguments.add("--");
    arguments.addAll(pathspecs);
    return new RmResult(GitCommandLine.git(arguments), List.copyOf(removed));
  }

  private void removeFromIndex(Index index, Set<String> removed) {
    index.entries().forEach(entry -> removed.add(entry.path()));
    index.removeAll(pathspecs);
    index.entries().forEach(entry -> removed.remove(entry.path()));
    if (removed.isEmpty()) {
      throw Git.error(
          ErrorCode.NOT_FOUND, ErrorClass.INDEX, "pathspec '" + pathspecs.getFirst() + "' did not match any files");
    }
    if (!recursive) {
      for (String pathspec : pathspecs) {
        if (namesADirectory(pathspec, removed)) {
          throw Git.error(
              ErrorCode.INVALID, ErrorClass.INDEX, "not removing '" + pathspec + "' recursively without -r");
        }
      }
    }
    index.write();
  }

  private static boolean stagedDiffersFromBothHeadAndFile(StatusEntry entry) {
    Set<Status> status = entry.status();
    boolean staged = status.contains(Status.INDEX_NEW) || status.contains(Status.INDEX_MODIFIED)
        || status.contains(Status.INDEX_TYPECHANGE) || status.contains(Status.INDEX_RENAMED);
    boolean fileDiffers = status.contains(Status.WORKTREE_MODIFIED) || status.contains(Status.WORKTREE_TYPECHANGE);
    return staged && fileDiffers;
  }

  private static boolean namesADirectory(String pathspec, Set<String> removed) {
    String directory = pathspec.endsWith("/") ? pathspec.substring(0, pathspec.length() - 1) : pathspec;
    if (directory.isEmpty() || directory.equals(".")) {
      return true;
    }
    return !removed.contains(directory) && removed.stream().anyMatch(path -> path.startsWith(directory + "/"));
  }

  private static void deleteWithEmptyParents(Path workTree, Path file) {
    try {
      Files.deleteIfExists(file);
      for (Path directory = file.getParent(); !directory.equals(workTree); directory = directory.getParent()) {
        Files.delete(directory);
      }
    } catch (DirectoryNotEmptyException | NoSuchFileException stillHoldsOtherFilesOrAlreadyGone) {
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
