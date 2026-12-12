package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;
import java.util.Optional;

/**
 * A commit together with how it was named, a reference, a revision or {@code FETCH_HEAD}, so merges
 * and rebases can write reflog and {@code MERGE_MSG} entries the way git does ({@code
 * git_annotated_commit}, git2-rs {@code AnnotatedCommit}). Owned by its repository.
 */
public final class AnnotatedCommit extends NativeHandle {

  AnnotatedCommit(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_annotated_commit_free(ptr));
  }

  /** The id of the commit. */
  public Oid id() {
    return Native.toOidOrNull(git2().git_annotated_commit_id(requireOpenPointer()));
  }

  /** The reference it was looked up from, such as {@code refs/heads/feature}; empty when it was not. */
  public Optional<String> refName() {
    return Optional.ofNullable(Native.readCStringOrNull(git2().git_annotated_commit_ref(requireOpenPointer())));
  }

  @Override
  String describeOpen() {
    return "annotated commit " + id();
  }
}
