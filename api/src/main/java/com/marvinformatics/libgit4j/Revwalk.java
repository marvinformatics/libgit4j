package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * {@code git rev-list}: walks the commits reachable from the pushed ones and not from the hidden
 * ones ({@code git_revwalk}, git2-rs {@code Revwalk}). Configure it, then iterate it once; {@link
 * #reset()} empties it, configuration included, for another walk. It owns a native handle: close
 * it, and use it only on the thread of the {@link Repository} that made it.
 */
public final class Revwalk extends NativeHandle implements Iterable<Oid> {

  private final List<Supplier<List<Oid>>> starts = new ArrayList<>();
  private final List<Supplier<List<Oid>>> bottoms = new ArrayList<>();
  private List<String> paths = List.of();
  private boolean firstParentOnly;
  private Iterator<Oid> simplified;

  Revwalk(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_revwalk_free(ptr));
  }

  /** Starts from {@code HEAD}. */
  public Revwalk pushHead() {
    Native.check(git2().git_revwalk_push_head(requireOpenPointer()));
    starts.add(() -> commitOf("HEAD"));
    return this;
  }

  /** Starts from {@code commit}. */
  public Revwalk push(Oid commit) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_revwalk_push(requireOpenPointer(), Native.allocateNativeOid(arena, commit)));
    }
    starts.add(() -> commitOf(commit.toString()));
    return this;
  }

  /**
   * Starts from the commit the reference, such as {@code refs/heads/main}, points to.
   *
   * @throws GitException of {@link ErrorClass#REFERENCE} if there is no such reference; libgit2
   *     reports it as {@link ErrorCode#GENERIC}
   */
  public Revwalk pushReference(String name) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_revwalk_push_ref(requireOpenPointer(), arena.allocateFrom(name)));
    }
    starts.add(() -> commitOf(name));
    return this;
  }

  /**
   * Starts from every reference matching the glob, such as {@code refs/heads/*}, like {@code --glob}.
   * A glob whose leading directories lie outside {@code refs/} matches nothing.
   */
  public Revwalk pushGlob(String glob) {
    String full = fullGlob(glob);
    if (Repository.literalDirectoriesStayUnderRefs(full)) {
      try (Arena arena = Arena.ofConfined()) {
        Native.check(git2().git_revwalk_push_glob(requireOpenPointer(), arena.allocateFrom(glob)));
      }
      starts.add(() -> commitsOfGlob(full));
    }
    return this;
  }

  /** {@code git rev-list <from>..<to>}: pushes {@code to} and hides {@code from}. */
  public Revwalk pushRange(String range) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_revwalk_push_range(requireOpenPointer(), arena.allocateFrom(range)));
    }
    int dots = range.indexOf("..");
    String from = range.substring(0, dots);
    String to = range.substring(dots + 2);
    bottoms.add(() -> commitOf(from.isEmpty() ? "HEAD" : from));
    starts.add(() -> commitOf(to.isEmpty() ? "HEAD" : to));
    return this;
  }

  /** Leaves out {@code commit} and its ancestors, like {@code ^<commit>}. */
  public Revwalk hide(Oid commit) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_revwalk_hide(requireOpenPointer(), Native.allocateNativeOid(arena, commit)));
    }
    bottoms.add(() -> commitOf(commit.toString()));
    return this;
  }

  /** Leaves out {@code HEAD} and its ancestors. */
  public Revwalk hideHead() {
    Native.check(git2().git_revwalk_hide_head(requireOpenPointer()));
    bottoms.add(() -> commitOf("HEAD"));
    return this;
  }

  /** Leaves out the reference's commit and its ancestors. */
  public Revwalk hideReference(String name) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_revwalk_hide_ref(requireOpenPointer(), arena.allocateFrom(name)));
    }
    bottoms.add(() -> commitOf(name));
    return this;
  }

  /**
   * Leaves out the commits of every reference matching the glob, and their ancestors. A glob whose
   * leading directories lie outside {@code refs/} matches nothing.
   */
  public Revwalk hideGlob(String glob) {
    String full = fullGlob(glob);
    if (Repository.literalDirectoriesStayUnderRefs(full)) {
      try (Arena arena = Arena.ofConfined()) {
        Native.check(git2().git_revwalk_hide_glob(requireOpenPointer(), arena.allocateFrom(glob)));
      }
      bottoms.add(() -> commitsOfGlob(full));
    }
    return this;
  }

  /** The order, {@code git rev-list}'s default (newest first, by discovery) when empty. */
  public Revwalk sorting(Set<Sort> sorting) {
    Native.check(git2().git_revwalk_sorting(requireOpenPointer(), Sort.libgit2Value(sorting)));
    return this;
  }

  /** {@code --first-parent}: follows only the first parent of merges. */
  public Revwalk firstParentOnly() {
    Native.check(git2().git_revwalk_simplify_first_parent(requireOpenPointer()));
    firstParentOnly = true;
    return this;
  }

  /**
   * {@code git rev-list -- <path>...}: only the commits that change one of the paths, with git's
   * default history simplification. A commit is left out when its tree matches a parent's under
   * the paths; a merge that matches one parent follows only that parent, so changes that came in
   * only through its other parents are left out too, as in git and JGit. A path is a pathspec as
   * in {@link DiffOptions#pathspecs}: a file, a directory, or a pattern such as {@code *.c}.
   * Renames are not followed. The whole walk is read on the first {@link #next()}. Like the rest of
   * the configuration, the paths are forgotten when the walk ends or fails, and {@link
   * PackBuilder#insertWalk} refuses a walk that has them.
   *
   * @param paths relative to the work tree, with {@code /} as separator; empty walks every commit
   */
  public Revwalk paths(List<String> paths) {
    this.paths = List.copyOf(paths);
    simplified = null;
    return this;
  }

  /**
   * Forgets what was pushed and hidden, the sorting, {@link #firstParentOnly()} and {@link
   * #paths}, so the walk can start again.
   */
  public Revwalk reset() {
    Native.check(git2().git_revwalk_reset(requireOpenPointer()));
    forgetConfiguration();
    return this;
  }

  /** The next commit, or empty when the walk is over. */
  public Optional<Oid> next() {
    if (paths.isEmpty()) {
      Optional<Oid> next = resetOnFailure(this::nextWalked);
      if (next.isEmpty()) {
        forgetConfiguration();
      }
      return next;
    }
    if (simplified == null) {
      simplified = resetOnFailure(this::simplify).iterator();
    }
    if (simplified.hasNext()) {
      return Optional.of(simplified.next());
    }
    forgetConfiguration();
    return Optional.empty();
  }

  private List<Oid> simplify() {
    List<Oid> walked = new ArrayList<>();
    for (Optional<Oid> next = nextWalked(); next.isPresent(); next = nextWalked()) {
      walked.add(next.orElseThrow());
    }
    return PathSimplification.shown(owner(), paths, firstParentOnly, walked, resolve(starts), resolve(bottoms));
  }

  private <T> T resetOnFailure(Supplier<T> step) {
    try {
      return step.get();
    } catch (RuntimeException | Error failure) {
      Failures.cleanUpAfter(failure, this::reset);
      throw failure;
    }
  }

  private Optional<Oid> nextWalked() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      int result = git2().git_revwalk_next(id, requireOpenPointer());
      if (result == git2().GIT_ITEROVER()) {
        return Optional.empty();
      }
      Native.check(result);
      return Optional.of(Native.toOidOrNull(id));
    }
  }

  boolean hasPaths() {
    return !paths.isEmpty();
  }

  void forgetConfiguration() {
    starts.clear();
    bottoms.clear();
    paths = List.of();
    firstParentOnly = false;
    simplified = null;
  }

  private static Set<Oid> resolve(List<Supplier<List<Oid>>> sources) {
    Set<Oid> commits = new HashSet<>();
    sources.forEach(source -> commits.addAll(source.get()));
    return commits;
  }

  private List<Oid> commitOf(String revision) {
    try (GitObject object = owner().revParse(revision);
        Commit commit = object.peelToCommit()) {
      return List.of(commit.id());
    }
  }

  private List<Oid> commitsOfGlob(String full) {
    return owner().referenceNames(full).stream().flatMap(reference -> commitOrNone(reference).stream()).toList();
  }

  private List<Oid> commitOrNone(String reference) {
    try {
      return commitOf(reference);
    } catch (GitException notACommit) {
      return List.of();
    }
  }

  private static String fullGlob(String glob) {
    String full = glob.startsWith("refs/") ? glob : "refs/" + glob;
    boolean wildcard = glob.chars().anyMatch(c -> c == '?' || c == '*' || c == '[');
    return wildcard ? full : full + (full.endsWith("/") ? "*" : "/*");
  }

  /** The remaining commits, read one at a time; it fails with a {@link GitException} if the walk does. */
  @Override
  public Iterator<Oid> iterator() {
    return new Iterator<>() {
      private Optional<Oid> upcoming;

      @Override
      public boolean hasNext() {
        if (upcoming == null) {
          upcoming = Revwalk.this.next();
        }
        return upcoming.isPresent();
      }

      @Override
      public Oid next() {
        if (!hasNext()) {
          throw new NoSuchElementException();
        }
        Oid id = upcoming.orElseThrow();
        upcoming = null;
        return id;
      }
    };
  }

  @Override
  String describeOpen() {
    return "revwalk";
  }
}
