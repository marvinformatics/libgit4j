package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_reference_free;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_reference_name;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_reference_peel;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_reference_target;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Optional;

/**
 * A branch, tag, remote-tracking branch or HEAD, as returned by {@link Repository#head()}.
 *
 * <p>Owned by its repository: {@link Repository#close()} frees it if {@link #close()} was not called
 * first. Corresponds to libgit2's {@code git_reference} and git2-rs {@code Reference}.
 */
public final class Reference extends NativeHandle {

  Reference(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git_reference_free(ptr));
  }

  /** Returns the full name, such as {@code refs/heads/main}, or {@code HEAD} when HEAD is detached. */
  public String name() {
    return Native.string(git_reference_name(pointer()));
  }

  /** Returns the id this reference points at directly; empty for a symbolic reference. */
  public Optional<Oid> target() {
    return Optional.ofNullable(Native.oid(git_reference_target(pointer())));
  }

  /**
   * Follows the reference and any tags to a commit, like {@code git rev-parse <ref>^{commit}}. The
   * commit is a new handle owned by the same repository.
   *
   * @throws GitException {@link ErrorCode#PEEL} if the reference does not lead to a commit
   */
  public Commit peelToCommit() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.out(arena);
      Native.check(git_reference_peel(out, pointer(), ObjectType.COMMIT.libgit2Value()));
      return new Commit(Native.pointer(out), owner());
    }
  }

  @Override
  public String toString() {
    return name();
  }
}
