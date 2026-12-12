package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * A rebase in progress ({@code git_rebase}, git2-rs {@code Rebase}), started by {@link
 * Repository#rebase} or resumed by {@link Repository#openRebase}. Drive it like {@code git rebase}:
 * {@link #next()} applies a commit, {@link #commit} records it, and {@link #finish} moves the branch,
 * or {@link #abort()} puts everything back. It owns a native handle: close it, and use it only on
 * the thread of the {@link Repository} that made it.
 */
public final class Rebase extends NativeHandle {

  Rebase(MemorySegment pointer, Repository owner, Arena options) {
    super(
        pointer,
        owner,
        ptr -> {
          git2().git_rebase_free(ptr);
          options.close();
        });
  }

  /** How many steps the rebase has. */
  public long operationCount() {
    return git2().git_rebase_operation_entrycount(requireOpenPointer());
  }

  /**
   * The step at {@code index}, counted from 0.
   *
   * @throws IndexOutOfBoundsException if {@code index} is not below {@link #operationCount()}
   */
  public RebaseOperation operation(long index) {
    MemorySegment operation = git2().git_rebase_operation_byindex(requireOpenPointer(), index);
    if (operation.equals(MemorySegment.NULL)) {
      throw new IndexOutOfBoundsException("No rebase operation " + index + " of " + operationCount());
    }
    return RebaseOperation.fromNative(operation);
  }

  /** The index of the step last applied by {@link #next()}; empty before the first one. */
  public OptionalLong currentOperation() {
    long current = git2().git_rebase_operation_current(requireOpenPointer());
    return current == git2().GIT_REBASE_NO_OPERATION() ? OptionalLong.empty() : OptionalLong.of(current);
  }

  /**
   * Applies the next commit to the index and work tree, or to {@link #inMemoryIndex()}, leaving
   * conflicts there for the caller to resolve before {@link #commit}.
   *
   * @return the step applied; empty once every step is done, when it is time to {@link #finish}
   * @throws GitException {@link ErrorCode#CONFLICT} if a file the step touches has local or staged
   *     changes, such as those of a previous step left uncommitted; the step then counts as current
   *     without being applied, so {@link #abort()} is the way out
   */
  public Optional<RebaseOperation> next() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      int result = git2().git_rebase_next(out, requireOpenPointer());
      if (result == ErrorCode.ITERATION_OVER.libgit2Value()) {
        return Optional.empty();
      }
      Native.check(result);
      return Optional.of(RebaseOperation.fromNative(Native.readPointer(out)));
    }
  }

  /**
   * The index the last {@link #next()} merged into, conflicts included, for an {@linkplain
   * RebaseOptions#inMemory in-memory} rebase. Resolve conflicts in it before {@link #commit}.
   *
   * @throws GitException if the rebase is not in memory
   */
  public Index inMemoryIndex() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_rebase_inmemory_index(out, requireOpenPointer()));
      return new Index(Native.readPointer(out), owner());
    }
  }

  /**
   * Commits the step {@link #next()} applied, as {@code git rebase --continue} does.
   *
   * @param author the author, or {@code null} to keep the original commit's
   * @param committer the committer; required
   * @param message the message, or {@code null} to keep the original commit's
   * @return the new commit
   * @throws GitException {@link ErrorCode#UNMERGED} if conflicts are left or the work tree has
   *     unstaged changes, {@link ErrorCode#APPLIED} if the step changes nothing because upstream
   *     already has it; then go on with {@link #next()}, as git drops such a commit
   */
  public Oid commit(Signature author, Signature committer, String message) {
    Objects.requireNonNull(committer, "committer");
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      Native.check(
          git2().git_rebase_commit(
              id,
              requireOpenPointer(),
              author == null ? MemorySegment.NULL : author.toNativeFreedWith(arena),
              committer.toNativeFreedWith(arena),
              MemorySegment.NULL,
              Native.allocateOrNull(arena, message)));
      return Native.toOidOrNull(id);
    }
  }

  /**
   * {@code git rebase --abort}: puts HEAD, the branch, the index and the work tree back as they were
   * and removes the rebase state.
   */
  public void abort() {
    Native.check(git2().git_rebase_abort(requireOpenPointer()));
  }

  /**
   * Ends the rebase: points the rebased branch at the last commit, checks it out, rewrites notes and
   * removes the rebase state.
   *
   * @param signature who rewrote the notes, or {@code null} for the configured {@code user.name}
   */
  public void finish(Signature signature) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_rebase_finish(
              requireOpenPointer(), signature == null ? MemorySegment.NULL : signature.toNativeFreedWith(arena)));
    }
  }

  /** The branch being rebased, such as {@code refs/heads/feature}; empty for a detached HEAD or in memory. */
  public Optional<String> originalHeadName() {
    return Optional.ofNullable(Native.readCStringOrNull(git2().git_rebase_orig_head_name(requireOpenPointer())));
  }

  /** The commit the rebased branch pointed to; empty in memory. */
  public Optional<Oid> originalHeadId() {
    return nonZero(git2().git_rebase_orig_head_id(requireOpenPointer()));
  }

  /** What the rebase replays onto, as git names it, such as {@code main} or an id; empty in memory. */
  public Optional<String> ontoName() {
    return Optional.ofNullable(Native.readCStringOrNull(git2().git_rebase_onto_name(requireOpenPointer())));
  }

  /** The commit the rebase replays onto; empty in memory. */
  public Optional<Oid> ontoId() {
    return nonZero(git2().git_rebase_onto_id(requireOpenPointer()));
  }

  private static Optional<Oid> nonZero(MemorySegment nativeOid) {
    return git2().git_oid_is_zero(nativeOid) == 1 ? Optional.empty() : Optional.of(Native.toOidOrNull(nativeOid));
  }

  @Override
  String describeOpen() {
    return "rebase onto " + ontoName().orElse("a commit in memory");
  }
}
