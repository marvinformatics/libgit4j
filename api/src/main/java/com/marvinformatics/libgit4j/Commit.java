package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;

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

  /**
   * Returns the commit's id.
   *
   * @return the id
   */
  public Oid id() {
    return Libgit2Calls.toOidOrNull(git2().git_commit_id(requireOpenPointer()));
  }

  /**
   * Returns the full commit message, like {@code git log -1 --format=%B}.
   *
   * @return the message
   */
  public String message() {
    return Libgit2Calls.readCStringOrNull(git2().git_commit_message(requireOpenPointer()));
  }

  /**
   * Returns the first paragraph of the message on one line, like {@code git log -1 --format=%s}.
   *
   * @return the summary
   */
  public String summary() {
    return Libgit2Calls.readCStringOrNull(git2().git_commit_summary(requireOpenPointer()));
  }

  /**
   * Returns a short description for logs.
   *
   * @return {@code commit <id>}
   */
  @Override
  public String toString() {
    return "commit " + id();
  }
}
