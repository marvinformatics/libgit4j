package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;

/**
 * A commit read from a repository.
 *
 * <p>Owned by its repository: {@link Repository#close()} frees it if {@link #close()} was not called
 * first. Corresponds to libgit2's {@code git_commit} and git2-rs {@code Commit}.
 */
public final class Commit extends NativeHandle {

  Commit(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_object_free(ptr));
  }

  /** Returns the commit's id. */
  public Oid id() {
    return Native.oid(git2().git_commit_id(pointer()));
  }

  /** Returns the full commit message, like {@code git log -1 --format=%B}. */
  public String message() {
    return Native.string(git2().git_commit_message(pointer()));
  }

  /** Returns the first paragraph of the message on one line, like {@code git log -1 --format=%s}. */
  public String summary() {
    return Native.string(git2().git_commit_summary(pointer()));
  }

  @Override
  public String toString() {
    return "commit " + id();
  }
}
