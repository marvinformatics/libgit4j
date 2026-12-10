package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Locale;

/**
 * A commit, tree, blob or tag, owned by its repository ({@code git_object}, git2-rs {@code
 * Object}).
 */
public final class GitObject extends NativeHandle {

  GitObject(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_object_free(ptr));
  }

  public Oid id() {
    return Native.toOidOrNull(git2().git_object_id(requireOpenPointer()));
  }

  /** {@code git cat-file -t}. */
  public ObjectType type() {
    return ObjectType.fromLibgit2(git2().git_object_type(requireOpenPointer()));
  }

  /**
   * {@code git rev-parse <object>^{commit}}, as a new handle owned by the same repository.
   *
   * @throws GitException {@link ErrorCode#PEEL} if this object is a tree or blob
   */
  public Commit peelToCommit() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_object_peel(out, requireOpenPointer(), ObjectType.COMMIT.libgit2Value()));
      return new Commit(Native.readPointer(out), owner());
    }
  }

  @Override
  public String toString() {
    return type().name().toLowerCase(Locale.ROOT) + " " + id();
  }
}
