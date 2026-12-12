package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * {@code git mv}, from {@link Git#mv()}: name the sources and where they go, then {@link #call()}.
 * libgit2 has no move, so this moves the files in the work tree and renames their index entries, as
 * git does.
 */
public final class MvCommand {

  private final Git git;
  private final List<String> sources = new ArrayList<>();
  private String destination;
  private boolean force;

  MvCommand(Git git) {
    this.git = git;
  }

  /** The tracked files or directories to move, relative to the work tree with {@code /} separators. */
  public MvCommand paths(String... sources) {
    this.sources.addAll(List.of(sources));
    return this;
  }

  /** Where they go: a new name for one source, or a directory that exists for one or more. */
  public MvCommand to(String destination) {
    this.destination = Objects.requireNonNull(destination, "destination");
    return this;
  }

  /** {@code -f}: overwrites a destination file that exists. */
  public MvCommand force() {
    force = true;
    return this;
  }

  /**
   * Moves every source, after checking all of them, so a refused move changes nothing.
   *
   * @throws GitException {@link ErrorCode#INVALID} if there is no source or destination, or several
   *     sources and the destination is not a directory; {@link ErrorCode#NOT_FOUND} if a source is
   *     not under version control or the destination's directory does not exist; {@link
   *     ErrorCode#EXISTS} if a destination exists and {@link #force()} is not set, or is a directory
   *     a source would replace; {@link ErrorCode#BARE_REPO} in a bare repository
   */
  public MvResult call() {
    if (sources.isEmpty() || destination == null) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.INDEX, "mv needs a source and a destination");
    }
    Repository repository = git.repo();
    Path workTree = repository.workTree()
        .orElseThrow(() -> Git.error(ErrorCode.BARE_REPO, ErrorClass.REPOSITORY, "mv needs a work tree"));
    boolean intoDirectory = Files.isDirectory(workTree.resolve(destination));
    if (sources.size() > 1 && !intoDirectory) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.INDEX, "destination '" + destination + "' is not a directory");
    }
    try (Index index = git.index()) {
      List<MvResult.Move> moves = new ArrayList<>();
      for (String source : sources) {
        String target = intoDirectory ? join(destination, Path.of(source).getFileName().toString()) : destination;
        moves.add(new MvResult.Move(source, target));
        check(index, workTree, source, target);
      }
      for (MvResult.Move move : moves) {
        move(index, workTree, move);
      }
      index.write();
      List<String> arguments = new ArrayList<>(List.of("mv"));
      if (force) {
        arguments.add("-f");
      }
      arguments.addAll(sources);
      arguments.add(destination);
      return new MvResult(GitCommandLine.git(arguments), moves);
    }
  }

  private void check(Index index, Path workTree, String source, String target) {
    if (tracked(index, source).isEmpty()) {
      throw Git.error(ErrorCode.NOT_FOUND, ErrorClass.INDEX,
          "not under version control, source=" + source + ", destination=" + target);
    }
    Path to = workTree.resolve(target);
    if (!Files.isDirectory(to.toAbsolutePath().getParent())) {
      throw Git.error(ErrorCode.NOT_FOUND, ErrorClass.INDEX,
          "destination directory does not exist, source=" + source + ", destination=" + target);
    }
    if (Files.isDirectory(to) || (Files.exists(to) && !force)) {
      throw Git.error(ErrorCode.EXISTS, ErrorClass.INDEX,
          "destination exists, source=" + source + ", destination=" + target);
    }
  }

  private static void move(Index index, Path workTree, MvResult.Move move) {
    List<IndexEntry> entries = tracked(index, move.source());
    try {
      Files.move(workTree.resolve(move.source()), workTree.resolve(move.destination()),
          StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    index.entry(move.destination()).ifPresent(replaced -> index.remove(replaced.path(), 0));
    for (IndexEntry entry : entries) {
      index.remove(entry.path(), 0);
      String path = move.destination() + entry.path().substring(move.source().length());
      index.add(new IndexEntry(path, entry.id(), entry.mode(), 0, entry.size(), entry.modified()));
    }
  }

  private static List<IndexEntry> tracked(Index index, String source) {
    return index.entries().stream()
        .filter(entry -> entry.stage() == 0)
        .filter(entry -> entry.path().equals(source) || entry.path().startsWith(source + "/"))
        .toList();
  }

  private static String join(String directory, String name) {
    return directory.endsWith("/") ? directory + name : directory + "/" + name;
  }
}
