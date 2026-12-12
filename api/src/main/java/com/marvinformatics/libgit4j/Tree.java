package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.stream.LongStream;

/**
 * A tree read from a repository, owned by it ({@code git_tree}, git2-rs {@code Tree}): one
 * directory level, its entries sorted by name as {@code git ls-tree} lists them.
 */
public final class Tree extends NativeHandle {

  Tree(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_object_free(ptr));
  }

  public Oid id() {
    return Native.toOidOrNull(git2().git_tree_id(requireOpenPointer()));
  }

  /** The number of entries at this level. */
  public int size() {
    return Math.toIntExact(git2().git_tree_entrycount(requireOpenPointer()));
  }

  /** {@code git ls-tree <tree>}: the entries at this level, sorted by name. */
  public List<TreeEntry> entries() {
    return LongStream.range(0, git2().git_tree_entrycount(requireOpenPointer()))
        .mapToObj(index -> TreeEntry.fromNative(git2().git_tree_entry_byindex(requireOpenPointer(), index)))
        .toList();
  }

  /**
   * The entry named {@code name} at this level, if there is one.
   *
   * @param name one path component, without {@code /}
   */
  public Optional<TreeEntry> get(String name) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment entry = git2().git_tree_entry_byname(requireOpenPointer(), arena.allocateFrom(name));
      return entry.equals(MemorySegment.NULL) ? Optional.empty() : Optional.of(TreeEntry.fromNative(entry));
    }
  }

  /**
   * An entry at this level whose id is {@code id}, if there is one; with several, any of them.
   *
   * @param id such as a blob's id
   */
  public Optional<TreeEntry> getId(Oid id) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment entry = git2().git_tree_entry_byid(requireOpenPointer(), Native.allocateNativeOid(arena, id));
      return entry.equals(MemorySegment.NULL) ? Optional.empty() : Optional.of(TreeEntry.fromNative(entry));
    }
  }

  /**
   * {@code git ls-tree <tree> <path>}: the entry at {@code path} in this tree or one below it.
   *
   * @param path relative to this tree, with {@code /} as separator, such as {@code src/main.c}
   * @throws GitException {@link ErrorCode#NOT_FOUND} if nothing is at {@code path}
   */
  public TreeEntry getPath(String path) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_tree_entry_bypath(out, requireOpenPointer(), arena.allocateFrom(path)));
      MemorySegment entry = Native.readPointer(out);
      try {
        return TreeEntry.fromNative(entry);
      } finally {
        git2().git_tree_entry_free(entry);
      }
    }
  }

  /**
   * {@code git ls-tree -r -t <tree>}: visits every entry of this tree and the trees below it. The
   * visitor gets the entry's parent path, empty or ending in {@code /}, and the entry.
   *
   * @param mode {@link TreeWalkMode#PRE_ORDER} to visit a directory before what it holds
   * @param visitor returns {@link TreeWalkResult#SKIP} to leave a directory out, {@link
   *     TreeWalkResult#ABORT} to stop
   * @throws GitException {@link ErrorCode#USER} with the visitor's exception as the cause if it
   *     throws one
   */
  public void walk(TreeWalkMode mode, BiFunction<String, TreeEntry, TreeWalkResult> visitor) {
    AtomicReference<Throwable> failure = new AtomicReference<>();
    AtomicBoolean aborted = new AtomicBoolean();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment callback =
          git2().git_treewalk_cb$allocate(
              (root, entry, payload) -> {
                try {
                  TreeWalkResult result =
                      visitor.apply(Native.readCStringOrNull(root), TreeEntry.fromNative(entry));
                  aborted.set(result == TreeWalkResult.ABORT);
                  return switch (result) {
                    case OK -> 0;
                    case SKIP -> 1;
                    case ABORT -> git2().GIT_EUSER();
                  };
                } catch (Throwable e) {
                  failure.set(e);
                  return git2().GIT_EUSER();
                }
              },
              arena);
      int result = git2().git_tree_walk(requireOpenPointer(), mode.libgit2Value(), callback, MemorySegment.NULL);
      if (failure.get() != null) {
        throw new GitException(
            ErrorCode.USER, ErrorClass.CALLBACK, "a callback failed: " + failure.get(), failure.get());
      }
      if (!aborted.get()) {
        Native.check(result);
      }
    }
  }

  @Override
  String describeOpen() {
    return "tree " + id();
  }
}
