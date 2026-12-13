package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * {@code git mv}, from {@link Git#mv()}: name the sources and where they go, then {@link #call()}.
 * libgit2 has no move, so this moves the files in the work tree and renames their index entries, as
 * git does.
 */
public final class MvCommand {

  private static final Logger LOG = System.getLogger("com.marvinformatics.libgit4j");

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
   * Moves every source, after checking all of them, so a refused move changes nothing; a move that
   * fails part way puts back the files already moved and the destinations {@link #force()} replaced.
   *
   * @throws GitException {@link ErrorCode#INVALID} if there is no source or destination, several
   *     sources and the destination is not a directory, a path is outside the work tree or under
   *     {@code .git} or beyond a symbolic link, a directory would move into itself, two sources are
   *     the same path or one lies under the other, or two sources would land on one target; {@link
   *     ErrorCode#NOT_FOUND} if a source is not under version control or missing from the work tree,
   *     or the destination's directory does not exist; {@link
   *     ErrorCode#EXISTS} if a destination exists and {@link #force()} is not set, or is a directory
   *     a source would replace; a symbolic link counts as a file, never as the directory it points
   *     to; {@link ErrorCode#BARE_REPO} in a bare repository
   */
  public MvResult call() {
    if (sources.isEmpty() || destination == null) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.INDEX, "mv needs a source and a destination");
    }
    Repository repository = git.repo();
    Path workTree = repository.workTree()
        .orElseThrow(() -> Git.error(ErrorCode.BARE_REPO, ErrorClass.REPOSITORY, "mv needs a work tree"))
        .toAbsolutePath()
        .normalize();
    String to = inWorkTree(workTree, destination);
    boolean caseOnlyRename =
        sources.size() == 1 && caseOnlyRename(workTree.resolve(sources.getFirst()), workTree.resolve(to));
    boolean intoDirectory = !caseOnlyRename
        && (to.isEmpty() || Files.isDirectory(workTree.resolve(to), LinkOption.NOFOLLOW_LINKS));
    if (sources.size() > 1 && !intoDirectory) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.INDEX, "destination '" + destination + "' is not a directory");
    }
    try (Index index = git.index()) {
      List<MvResult.Move> moves = new ArrayList<>();
      Set<String> targets = new HashSet<>();
      for (String typed : sources) {
        String source = inWorkTree(workTree, typed);
        for (MvResult.Move earlier : moves) {
          String other = earlier.source();
          if (other.equals(source) || source.startsWith(other + "/") || other.startsWith(source + "/")) {
            throw Git.error(ErrorCode.INVALID, ErrorClass.INDEX,
                "overlapping sources, source=" + source + ", other source=" + other);
          }
        }
        String name = source.substring(source.lastIndexOf('/') + 1);
        String target = !intoDirectory ? to : to.isEmpty() ? name : to + "/" + name;
        check(index, workTree, source, target);
        if (!targets.add(target)) {
          throw Git.error(ErrorCode.INVALID, ErrorClass.INDEX,
              "multiple sources for the same target, source=" + source + ", destination=" + target);
        }
        moves.add(new MvResult.Move(source, target));
      }
      List<MvResult.Move> done = new ArrayList<>();
      List<Replaced> replaced = new ArrayList<>();
      try {
        for (MvResult.Move move : moves) {
          move(index, workTree, move, replaced);
          done.add(move);
        }
        index.write();
      } catch (RuntimeException | Error failure) {
        Failures.cleanUpAfter(failure, () -> undo(index, workTree, done, replaced));
        throw failure;
      }
      replaced.forEach(file -> deleteOrWarn(file.aside()));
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
    if (source.isEmpty() || tracked(index, source).isEmpty()) {
      throw Git.error(ErrorCode.NOT_FOUND, ErrorClass.INDEX,
          "not under version control, source=" + source + ", destination=" + target);
    }
    if (target.equals(source) || target.startsWith(source + "/")) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.INDEX,
          "can not move directory into itself, source=" + source + ", destination=" + target);
    }
    for (String part : target.split("/")) {
      if (part.equalsIgnoreCase(".git")) {
        throw Git.error(ErrorCode.INVALID, ErrorClass.INDEX, "invalid path '" + target + "'");
      }
    }
    if (!Files.exists(workTree.resolve(source), LinkOption.NOFOLLOW_LINKS)) {
      throw Git.error(ErrorCode.NOT_FOUND, ErrorClass.INDEX,
          "bad source, source=" + source + ", destination=" + target);
    }
    Path to = workTree.resolve(target);
    for (Path parent = to.getParent(); !parent.equals(workTree); parent = parent.getParent()) {
      if (Files.isSymbolicLink(parent)) {
        throw Git.error(ErrorCode.INVALID, ErrorClass.INDEX,
            "'" + target + "' is beyond a symbolic link, source=" + source + ", destination=" + target);
      }
    }
    if (!Files.isDirectory(to.getParent(), LinkOption.NOFOLLOW_LINKS)) {
      throw Git.error(ErrorCode.NOT_FOUND, ErrorClass.INDEX,
          "destination directory does not exist, source=" + source + ", destination=" + target);
    }
    if (caseOnlyRename(workTree.resolve(source), to)) {
      return;
    }
    if (Files.isDirectory(to, LinkOption.NOFOLLOW_LINKS) || (Files.exists(to, LinkOption.NOFOLLOW_LINKS) && !force)) {
      throw Git.error(ErrorCode.EXISTS, ErrorClass.INDEX,
          "destination exists, source=" + source + ", destination=" + target);
    }
  }

  record Replaced(Path destination, Path aside) {}

  private static void move(Index index, Path workTree, MvResult.Move move, List<Replaced> asides) {
    Path from = workTree.resolve(move.source());
    Path to = workTree.resolve(move.destination());
    if (!caseOnlyRename(from, to) && Files.exists(to, LinkOption.NOFOLLOW_LINKS)) {
      asides.add(new Replaced(to, setAside(to)));
    }
    List<IndexEntry> entries = tracked(index, move.source());
    index.entry(move.destination())
        .filter(replaced -> !replaced.path().equals(move.source()))
        .ifPresent(replaced -> index.remove(replaced.path(), 0));
    for (IndexEntry entry : entries) {
      index.remove(entry.path(), 0);
      String path = move.destination() + entry.path().substring(move.source().length());
      index.add(new IndexEntry(path, entry.id(), entry.mode(), 0, entry.size(), entry.modified()));
    }
    rename(from, to);
  }

  private static Path setAside(Path file) {
    Path aside;
    try {
      aside = Files.createTempFile(file.getParent(), ".libgit4j-mv-", "");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    try {
      Files.move(file, aside, StandardCopyOption.REPLACE_EXISTING);
      return aside;
    } catch (IOException e) {
      UncheckedIOException failure = new UncheckedIOException(e);
      Failures.cleanUpAfter(failure, () -> deleteOrWarn(aside));
      throw failure;
    }
  }

  private static void deleteOrWarn(Path file) {
    try {
      if (false && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
        Directories.clearDosReadOnly(file);
      }
      Files.deleteIfExists(file);
    } catch (IOException e) {
      LOG.log(Level.WARNING, "Cannot delete {0}: {1}", file, e);
    }
  }

  private static void undo(Index index, Path workTree, List<MvResult.Move> done, List<Replaced> replaced) {
    RuntimeException moveBackFailure = null;
    try {
      for (MvResult.Move move : done.reversed()) {
        rename(workTree.resolve(move.destination()), workTree.resolve(move.source()));
      }
    } catch (RuntimeException e) {
      moveBackFailure = e;
    }
    try {
      restore(replaced);
    } catch (IllegalStateException stillAside) {
      if (moveBackFailure != null) {
        stillAside.addSuppressed(moveBackFailure);
      }
      moveBackFailure = stillAside;
    }
    index.read(true);
    if (moveBackFailure != null) {
      throw moveBackFailure;
    }
  }

  static void restore(List<Replaced> replaced) {
    List<String> stillAside = new ArrayList<>();
    List<RuntimeException> failures = new ArrayList<>();
    for (Replaced file : replaced.reversed()) {
      try {
        moveBack(file.aside(), file.destination());
      } catch (RuntimeException e) {
        stillAside.add(file.destination() + " is still at " + file.aside());
        failures.add(e);
      }
    }
    if (!stillAside.isEmpty()) {
      IllegalStateException named = new IllegalStateException("Cannot restore " + String.join(", ", stillAside));
      failures.forEach(named::addSuppressed);
      throw named;
    }
  }

  private static void rename(Path from, Path to) {
    try {
      if (caseOnlyRename(from, to)) {
        Path aside = from.resolveSibling(from.getFileName() + ".libgit4j-mv");
        Files.move(from, aside);
        try {
          Files.move(aside, to);
        } catch (IOException | RuntimeException failure) {
          Failures.cleanUpAfter(failure, () -> moveBack(aside, from));
          throw failure;
        }
      } else {
        Files.move(from, to);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void moveBack(Path aside, Path from) {
    try {
      Files.move(aside, from);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static boolean caseOnlyRename(Path source, Path destination) {
    return !source.toString().equals(destination.toString())
        && source.toString().equalsIgnoreCase(destination.toString())
        && sameFile(source, destination);
  }

  private static boolean sameFile(Path source, Path destination) {
    try {
      return Files.exists(source) && Files.exists(destination)
          && !Files.isSymbolicLink(source) && !Files.isSymbolicLink(destination)
          && Files.isSameFile(source, destination);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String inWorkTree(Path workTree, String path) {
    Path resolved = workTree.resolve(path).normalize();
    if (Path.of(path).isAbsolute() || !resolved.startsWith(workTree)) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.INDEX, "'" + path + "' is outside the work tree");
    }
    List<String> parts = new ArrayList<>();
    workTree.relativize(resolved).forEach(part -> parts.add(part.toString()));
    return String.join("/", parts);
  }

  private static List<IndexEntry> tracked(Index index, String source) {
    return index.entries().stream()
        .filter(entry -> entry.stage() == 0)
        .filter(entry -> entry.path().equals(source) || entry.path().startsWith(source + "/"))
        .toList();
  }
}
