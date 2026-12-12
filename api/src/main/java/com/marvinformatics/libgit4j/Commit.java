package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;

/** A commit read from a repository, owned by it ({@code git_commit}, git2-rs {@code Commit}). */
public final class Commit extends NativeHandle {

  Commit(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_object_free(ptr));
  }

  public Oid id() {
    return Native.toOidOrNull(git2().git_commit_id(requireOpenPointer()));
  }

  public String message() {
    return Native.readCStringOrNull(git2().git_commit_message(requireOpenPointer()));
  }

  /** {@code git log -1 --format=%s}: the first paragraph on one line. */
  public String summary() {
    return Native.readCStringOrNull(git2().git_commit_summary(requireOpenPointer()));
  }

  /** {@code git log -1 --format='%an <%ae> %ad'}. */
  public Signature author() {
    return Signature.fromNative(git2().git_commit_author(requireOpenPointer()));
  }

  /** {@code git log -1 --format='%cn <%ce> %cd'}. */
  public Signature committer() {
    return Signature.fromNative(git2().git_commit_committer(requireOpenPointer()));
  }

  /** {@code git log -1 --format=%P}: the parents in order, empty for a root commit. */
  public List<Oid> parentIds() {
    int count = git2().git_commit_parentcount(requireOpenPointer());
    List<Oid> parents = new ArrayList<>(count);
    for (int i = 0; i < count; i++) {
      parents.add(Native.toOidOrNull(git2().git_commit_parent_id(requireOpenPointer(), i)));
    }
    return List.copyOf(parents);
  }

  /** {@code git log -1 --format=%T}. */
  public Oid treeId() {
    return Native.toOidOrNull(git2().git_commit_tree_id(requireOpenPointer()));
  }

  /** {@code git ls-tree <commit>}: the commit's root tree, as a new handle owned by the same repository. */
  public Tree tree() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_commit_tree(out, requireOpenPointer()));
      return new Tree(Native.readPointer(out), owner());
    }
  }

  @Override
  String describeOpen() {
    return "commit " + id();
  }
}
