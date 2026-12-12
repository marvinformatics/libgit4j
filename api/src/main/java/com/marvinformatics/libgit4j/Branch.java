package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Optional;

/**
 * A local or remote-tracking branch ({@code git_reference} read through {@code git_branch_*},
 * git2-rs {@code Branch}). It owns its {@link Reference}; closing either frees the same native
 * reference, and so does closing the repository.
 */
public final class Branch implements AutoCloseable {

  private final Reference reference;

  Branch(Reference reference) {
    this.reference = reference;
  }

  /**
   * {@code git check-ref-format --branch <name>}: whether {@code name} is a valid branch name, such as
   * {@code feature/x} but not {@code a..b} or {@code HEAD}.
   */
  public static boolean nameIsValid(String name) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment valid = arena.allocate(JAVA_INT);
      Native.check(git2().git_branch_name_is_valid(valid, arena.allocateFrom(name)));
      return valid.get(JAVA_INT, 0) != 0;
    }
  }

  /** The reference this branch is, such as {@code refs/heads/main}. */
  public Reference reference() {
    return reference;
  }

  /** The short name, such as {@code main} or {@code origin/main}. */
  public String name() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_branch_name(out, reference.requireOpenPointer()));
      return Native.readCStringOrNull(Native.readPointer(out));
    }
  }

  /** Whether HEAD points at this branch. */
  public boolean isHead() {
    return Native.check(git2().git_branch_is_head(reference.requireOpenPointer())) == 1;
  }

  /**
   * Whether a work tree has this branch checked out: the repository's own, unless it is bare, or any
   * linked worktree's.
   */
  public boolean isCheckedOut() {
    return Native.check(git2().git_branch_is_checked_out(reference.requireOpenPointer())) == 1;
  }

  /**
   * {@code git branch -D <name>}, or {@code git branch -dr <name>} for a remote-tracking branch, and
   * removes its {@code branch.<name>} config section. This handle stays open but names nothing.
   *
   * @throws GitException if the branch is checked out
   */
  public void delete() {
    Native.check(git2().git_branch_delete(reference.requireOpenPointer()));
  }

  /**
   * {@code git branch -m [--force] <name> <newName>}, which also moves its config section and reflog.
   * This handle keeps the old name; use the returned branch.
   *
   * @throws GitException {@link ErrorCode#EXISTS} if {@code newName} exists and {@code force} is
   *     false, {@link ErrorCode#INVALID_SPEC} if it is not a valid branch name
   */
  public Branch rename(String newName, boolean force) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_branch_move(out, reference.requireOpenPointer(), arena.allocateFrom(newName), force ? 1 : 0));
      return new Branch(new Reference(Native.readPointer(out), reference.owner()));
    }
  }

  /**
   * The remote-tracking branch a local branch follows ({@code branch.<name>.merge}), such as {@code
   * origin/main}; empty if it has none.
   */
  public Optional<Branch> upstream() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      int result = git2().git_branch_upstream(out, reference.requireOpenPointer());
      if (result == ErrorCode.NOT_FOUND.libgit2Value()) {
        return Optional.empty();
      }
      Native.check(result);
      return Optional.of(new Branch(new Reference(Native.readPointer(out), reference.owner())));
    }
  }

  /**
   * {@code git branch --set-upstream-to=<upstream>}, or {@code --unset-upstream} for {@code null}.
   *
   * @param upstream a local branch name, or a remote-tracking one such as {@code origin/main}
   * @throws GitException {@link ErrorCode#NOT_FOUND} if {@code upstream} names no branch
   */
  public void setUpstream(String upstream) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_branch_set_upstream(reference.requireOpenPointer(), Native.allocateOrNull(arena, upstream)));
    }
  }

  /** Frees the native reference. Calling it again has no effect. */
  @Override
  public void close() {
    reference.close();
  }

  @Override
  public String toString() {
    return reference.toString();
  }
}
