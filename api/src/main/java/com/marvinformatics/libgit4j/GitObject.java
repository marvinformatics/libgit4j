package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_object_free;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_object_id;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_object_peel;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_object_type;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Locale;

/**
 * A commit, tree, blob or tag read from a repository, as returned by {@link Repository#revParse}.
 *
 * <p>Owned by its repository: {@link Repository#close()} frees it if {@link #close()} was not called
 * first. Corresponds to libgit2's {@code git_object} and git2-rs {@code Object}.
 */
public final class GitObject extends NativeHandle {

  GitObject(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git_object_free(ptr));
  }

  /** Returns the object's id. */
  public Oid id() {
    return Native.oid(git_object_id(pointer()));
  }

  /** Returns whether this is a commit, tree, blob or tag, like {@code git cat-file -t}. */
  public ObjectType type() {
    return ObjectType.fromLibgit2(git_object_type(pointer()));
  }

  /**
   * Follows tags until it reaches a commit, like {@code git rev-parse <object>^{commit}}. The commit is
   * a new handle owned by the same repository.
   *
   * @throws GitException {@link ErrorCode#PEEL} if this object is a tree or blob
   */
  public Commit peelToCommit() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.out(arena);
      Native.check(git_object_peel(out, pointer(), ObjectType.COMMIT.libgit2Value()));
      return new Commit(Native.pointer(out), owner());
    }
  }

  @Override
  public String toString() {
    return type().name().toLowerCase(Locale.ROOT) + " " + id();
  }
}
