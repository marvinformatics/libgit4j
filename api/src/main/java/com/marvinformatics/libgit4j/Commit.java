package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;

/** A commit read from a repository, owned by it ({@code git_commit}, git2-rs {@code Commit}). */
public final class Commit extends NativeHandle {

  Commit(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_object_free(ptr));
  }

  public Oid id() {
    return Native.toOidOrNull(git2().git_commit_id(requireOpenPointer()));
  }

  /** {@code git log -1 --format=%B}. */
  public String message() {
    return Native.readCStringOrNull(git2().git_commit_message(requireOpenPointer()));
  }

  /** {@code git log -1 --format=%s}: the first paragraph on one line. */
  public String summary() {
    return Native.readCStringOrNull(git2().git_commit_summary(requireOpenPointer()));
  }

  @Override
  public String toString() {
    return "commit " + id();
  }
}
