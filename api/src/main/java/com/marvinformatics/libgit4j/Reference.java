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

  /** The name git shows, such as {@code main}, {@code origin/main} or {@code v1.0}. */
  public String shorthand() {
    return Native.readCStringOrNull(git2().git_reference_shorthand(requireOpenPointer()));
  }

  /** Whether it holds an id or names another reference. */
  public ReferenceType kind() {
    return ReferenceType.fromLibgit2(git2().git_reference_type(requireOpenPointer()));
  }

  /** The reference a symbolic reference names, such as {@code refs/heads/main}; empty for a direct one. */
  public Optional<String> symbolicTarget() {
    return Optional.ofNullable(
        Native.readCStringOrNull(git2().git_reference_symbolic_target(requireOpenPointer())));
  }

  /** Whether it is under {@code refs/heads/}. */
  public boolean isBranch() {
    return git2().git_reference_is_branch(requireOpenPointer()) == 1;
  }

  /** Whether it is under {@code refs/remotes/}. */
  public boolean isRemote() {
    return git2().git_reference_is_remote(requireOpenPointer()) == 1;
  }

  /** Whether it is under {@code refs/tags/}. */
  public boolean isTag() {
    return git2().git_reference_is_tag(requireOpenPointer()) == 1;
  }

  /** Whether it is under {@code refs/notes/}. */
  public boolean isNote() {
    return git2().git_reference_is_note(requireOpenPointer()) == 1;
  }

  /**
   * Follows symbolic references to the direct one at the end, as a new handle.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the chain ends at a missing reference
   */
  public Reference resolve() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_reference_resolve(out, requireOpenPointer()));
      return new Reference(Native.readPointer(out), owner());
    }
  }

  /**
   * {@code git update-ref <name> <target>} on this direct reference, as a new handle; this one keeps
   * the old target.
   *
   * @param logMessage the reflog message, or {@code null} for the default
   * @throws GitException if the reference is symbolic or changed since it was read
   */
  public Reference setTarget(Oid target, String logMessage) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_reference_set_target(
              out,
              requireOpenPointer(),
              Native.allocateNativeOid(arena, target),
              Native.allocateOrNull(arena, logMessage)));
      return new Reference(Native.readPointer(out), owner());
    }
  }

  /**
   * Renames the reference and its reflog, as a new handle; this one keeps the old name.
   *
   * @param newName a full name, such as {@code refs/heads/feature}
   * @param logMessage the reflog message, or {@code null} for the default
   * @throws GitException {@link ErrorCode#EXISTS} if {@code newName} exists and {@code force} is
   *     false, {@link ErrorCode#INVALID_SPEC} if it is not a valid name
   */
  public Reference rename(String newName, boolean force, String logMessage) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_reference_rename(
              out,
              requireOpenPointer(),
              arena.allocateFrom(newName),
              force ? 1 : 0,
              Native.allocateOrNull(arena, logMessage)));
      return new Reference(Native.readPointer(out), owner());
    }
  }

  /**
   * {@code git update-ref -d <name>}. This handle stays open but names nothing.
   *
   * @throws GitException if the reference changed since it was read
   */
  public void delete() {
    Native.check(git2().git_reference_delete(requireOpenPointer()));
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
  String describeOpen() {
    return name();
  }
}
