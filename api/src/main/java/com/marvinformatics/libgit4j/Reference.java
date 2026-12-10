package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Optional;

/**
 * A branch, tag, remote-tracking branch or HEAD, owned by its repository ({@code git_reference},
 * git2-rs {@code Reference}).
 */
public final class Reference extends NativeHandle {

  Reference(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_reference_free(ptr));
  }

  /** The full name, such as {@code refs/heads/main}, or {@code HEAD} when HEAD is detached. */
  public String name() {
    return Native.readCStringOrNull(git2().git_reference_name(requireOpenPointer()));
  }

  /** The id this reference points at directly; empty for a symbolic reference. */
  public Optional<Oid> target() {
    return Optional.ofNullable(Native.toOidOrNull(git2().git_reference_target(requireOpenPointer())));
  }

  /**
   * {@code git rev-parse <ref>^{commit}}, as a new handle owned by the same repository.
   *
   * @throws GitException {@link ErrorCode#PEEL} if the reference does not lead to a commit
   */
  public Commit peelToCommit() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_reference_peel(out, requireOpenPointer(), ObjectType.COMMIT.libgit2Value()));
      return new Commit(Native.readPointer(out), owner());
    }
  }

  @Override
  public String toString() {
    return name();
  }
}
