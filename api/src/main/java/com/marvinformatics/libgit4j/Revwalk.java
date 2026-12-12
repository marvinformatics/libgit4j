package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;

/**
 * {@code git rev-list}: walks the commits reachable from the pushed ones and not from the hidden
 * ones ({@code git_revwalk}, git2-rs {@code Revwalk}). Configure it, then iterate it once; {@link
 * #reset()} empties it, configuration included, for another walk. It owns a native handle: close
 * it, and use it only on the thread of the {@link Repository} that made it.
 */
public final class Revwalk extends NativeHandle implements Iterable<Oid> {

  Revwalk(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_revwalk_free(ptr));
  }

  /** Starts from {@code HEAD}. */
  public Revwalk pushHead() {
    Native.check(git2().git_revwalk_push_head(requireOpenPointer()));
    return this;
  }

  /** Starts from {@code commit}. */
  public Revwalk push(Oid commit) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_revwalk_push(requireOpenPointer(), Native.allocateNativeOid(arena, commit)));
    }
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
    return this;
  }

  /** Starts from every reference matching the glob, such as {@code refs/heads/*}, like {@code --glob}. */
  public Revwalk pushGlob(String glob) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_revwalk_push_glob(requireOpenPointer(), arena.allocateFrom(glob)));
    }
    return this;
  }

  /** {@code git rev-list <from>..<to>}: pushes {@code to} and hides {@code from}. */
  public Revwalk pushRange(String range) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_revwalk_push_range(requireOpenPointer(), arena.allocateFrom(range)));
    }
    return this;
  }

  /** Leaves out {@code commit} and its ancestors, like {@code ^<commit>}. */
  public Revwalk hide(Oid commit) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_revwalk_hide(requireOpenPointer(), Native.allocateNativeOid(arena, commit)));
    }
    return this;
  }

  /** Leaves out {@code HEAD} and its ancestors. */
  public Revwalk hideHead() {
    Native.check(git2().git_revwalk_hide_head(requireOpenPointer()));
    return this;
  }

  /** Leaves out the reference's commit and its ancestors. */
  public Revwalk hideReference(String name) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_revwalk_hide_ref(requireOpenPointer(), arena.allocateFrom(name)));
    }
    return this;
  }

  /** Leaves out the commits of every reference matching the glob, and their ancestors. */
  public Revwalk hideGlob(String glob) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_revwalk_hide_glob(requireOpenPointer(), arena.allocateFrom(glob)));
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
    return this;
  }

  /**
   * Forgets what was pushed and hidden, the sorting and {@link #firstParentOnly()}, so the walk can
   * start again.
   */
  public Revwalk reset() {
    Native.check(git2().git_revwalk_reset(requireOpenPointer()));
    return this;
  }

  /** The next commit, or empty when the walk is over. */
  public Optional<Oid> next() {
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
