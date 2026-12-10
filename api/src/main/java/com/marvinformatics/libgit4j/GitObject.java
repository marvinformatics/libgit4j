package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;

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
    super(pointer, owner, ptr -> git2().git_object_free(ptr));
  }

  /**
   * Returns the object's id.
   *
   * @return the id
   */
  public Oid id() {
    return Libgit2Calls.toOidOrNull(git2().git_object_id(requireOpenPointer()));
  }

  /**
   * Returns the kind of object, like {@code git cat-file -t}.
   *
   * @return commit, tree, blob or tag
   */
  public ObjectType type() {
    return ObjectType.fromLibgit2(git2().git_object_type(requireOpenPointer()));
  }

  /**
   * Follows tags until it reaches a commit, like {@code git rev-parse <object>^{commit}}. The commit is
   * a new handle owned by the same repository.
   *
   * @return the commit
   * @throws GitException {@link ErrorCode#PEEL} if this object is a tree or blob
   */
  public Commit peelToCommit() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Libgit2Calls.allocateOutPointer(arena);
      Libgit2Calls.throwIfError(
          git2().git_object_peel(out, requireOpenPointer(), ObjectType.COMMIT.libgit2Value()));
      return new Commit(Libgit2Calls.readPointer(out), owner());
    }
  }

  /**
   * Returns a short description for logs.
   *
   * @return the type and id, such as {@code commit 0123abc...}
   */
  @Override
  public String toString() {
    return type().name().toLowerCase(Locale.ROOT) + " " + id();
  }
}
