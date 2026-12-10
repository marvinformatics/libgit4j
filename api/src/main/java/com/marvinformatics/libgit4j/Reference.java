package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;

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
    super(pointer, owner, ptr -> git2().git_reference_free(ptr));
  }

  /**
   * Returns the full name, like {@code %(refname)} in {@code git for-each-ref}.
   *
   * @return the name, such as {@code refs/heads/main}, or {@code HEAD} when HEAD is detached
   */
  public String name() {
    return Libgit2Calls.readCStringOrNull(git2().git_reference_name(requireOpenPointer()));
  }

  /**
   * Returns the id this reference points at directly.
   *
   * @return the id; empty for a symbolic reference
   */
  public Optional<Oid> target() {
    return Optional.ofNullable(Libgit2Calls.toOidOrNull(git2().git_reference_target(requireOpenPointer())));
  }

  /**
   * Follows the reference and any tags to a commit, like {@code git rev-parse <ref>^{commit}}. The
   * commit is a new handle owned by the same repository.
   *
   * @return the commit
   * @throws GitException {@link ErrorCode#PEEL} if the reference does not lead to a commit
   */
  public Commit peelToCommit() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Libgit2Calls.allocateOutPointer(arena);
      Libgit2Calls.throwIfError(
          git2().git_reference_peel(out, requireOpenPointer(), ObjectType.COMMIT.libgit2Value()));
      return new Commit(Libgit2Calls.readPointer(out), owner());
    }
  }

  /**
   * Returns the full name.
   *
   * @return the same as {@link #name()}
   */
  @Override
  public String toString() {
    return name();
  }
}
