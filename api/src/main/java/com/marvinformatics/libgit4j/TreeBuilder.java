package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * Builds one tree level from entries, owned by its repository ({@code git_treebuilder}, git2-rs
 * {@code TreeBuilder}), like {@code git mktree}. Unlike {@link Index} it skips the checks for paths
 * git refuses to check out, such as a symbolic link named {@code .gitmodules}. Build nested trees
 * bottom-up, inserting each written subtree as {@link FileMode#TREE}.
 */
public final class TreeBuilder extends NativeHandle {

  TreeBuilder(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_treebuilder_free(ptr));
  }

  /**
   * Adds the entry {@code filename}, or replaces the one with that name.
   *
   * @param filename one path component, without {@code /}
   * @throws GitException {@link ErrorCode#GENERIC} if {@code filename} is empty, holds {@code /}, is
   *     {@code .}, {@code ..} or {@code .git}, or {@code id} is missing or not of the type {@code
   *     mode} needs
   * @throws IllegalArgumentException if {@code mode} is {@link FileMode#UNREADABLE}, which no tree
   *     entry has
   */
  public TreeBuilder insert(String filename, Oid id, FileMode mode) {
    if (mode == FileMode.UNREADABLE) {
      throw new IllegalArgumentException("A tree entry cannot have FileMode.UNREADABLE: " + filename);
    }
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_treebuilder_insert(
              MemorySegment.NULL,
              requireOpenPointer(),
              arena.allocateFrom(filename),
              Native.allocateNativeOid(arena, id),
              mode.libgit2Value()));
    }
    return this;
  }

  /** Writes the tree to the object database, leaving the entries in place. */
  public Oid write() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      Native.check(git2().git_treebuilder_write(id, requireOpenPointer()));
      return Native.toOidOrNull(id);
    }
  }

  @Override
  String describeOpen() {
    return "tree builder";
  }
}
