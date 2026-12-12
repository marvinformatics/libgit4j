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
 * or {@link #abort()} puts everything back. Like {@code git rebase -i}, {@link #commit} with a
 * message rewords a step, changing the index between {@link #next()} and {@link #commit} edits it,
 * and {@link #squash} and {@link #fixup} fold it into the previous commit; libgit2 replays the
 * steps in their original order, so they cannot be reordered or dropped. It owns a native handle:
 * close it, and use it only on the thread of the {@link Repository} that made it.
 */
public final class Rebase extends NativeHandle {

  private final RebaseSquash squash;
  private final boolean inMemory;
  private Oid lastCommit;

  Rebase(MemorySegment pointer, Repository owner, Arena options, RebaseSquash squash, boolean inMemory) {
    super(
        pointer,
        owner,
        ptr -> {
          git2().git_rebase_free(ptr);
          options.close();
        });
    this.squash = squash;
    this.inMemory = inMemory;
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
      lastCommit = Native.toOidOrNull(id);
      return lastCommit;
    }
  }

  /**
   * {@code squash} in {@code git rebase -i}: folds the step {@link #next()} applied into the
   * previous commit, which keeps its author and parents and takes the combined changes.
   *
   * @param committer the committer; required
   * @param message the message, or {@code null} for git's default: the previous commit's message, a
   *     blank line and this step's message, without the lines that start with {@code core.commentChar}:
   *     {@code #} by default, any string such as {@code §} or {@code //} as git allows since 2.45, or
   *     with {@code auto} the first of {@code #;@!$%^&|:} that starts no line of the message, so no
   *     line goes, as with git, which also keeps its {@code # This is a combination} header lines
   * @return the commit that replaces the previous one
   * @throws IllegalStateException if no step is applied or this rebase has written no commit yet to
   *     squash into, as git refuses a {@code squash} first in the list
   * @throws GitException as {@link #commit} does; {@link ErrorCode#INVALID} if {@code
   *     core.commentChar} is empty or spans lines, or is {@code auto} and every candidate starts a line
   */
  public Oid squash(Signature committer, String message) {
    Objects.requireNonNull(committer, "committer");
    Oid step = currentStep();
    Oid previous = previousCommit("squash");
    String combined = message != null ? message : prettify(messageOf(previous) + "\n" + messageOf(step));
    return squashInto(committer, combined);
  }

  /**
   * {@code fixup} in {@code git rebase -i}: {@link #squash} that keeps the previous commit's message
   * as it is, comment lines included, and drops this step's.
   *
   * @param committer the committer; required
   * @return the commit that replaces the previous one
   * @throws IllegalStateException if no step is applied or this rebase has written no commit yet
   * @throws GitException as {@link #commit} does
   */
  public Oid fixup(Signature committer) {
    Objects.requireNonNull(committer, "committer");
    currentStep();
    return squashInto(committer, messageOf(previousCommit("fixup")));
  }

  private Oid squashInto(Signature committer, String message) {
    lastCommit = squash.squashing(message, () -> commit(null, committer, message));
    return lastCommit;
  }

  private Oid currentStep() {
    long current = currentOperation().orElseThrow(() -> new IllegalStateException("No step applied; call next()"));
    return operation(current).id();
  }

  private Oid previousCommit(String command) {
    Optional<Oid> onto = ontoId();
    Oid previous = lastCommit;
    if (previous == null && !inMemory && onto.isPresent()) {
      try (GitObject head = owner().revParse("HEAD")) {
        previous = head.id();
      }
    }
    if (previous == null || onto.filter(previous::equals).isPresent()) {
      throw new IllegalStateException("Cannot " + command + " without a previous commit in this rebase");
    }
    return previous;
  }

  private String messageOf(Oid commit) {
    try (Commit found = owner().findCommit(commit)) {
      return found.message();
    }
  }

  private String prettify(String message) {
    return Messages.prettifyWithoutComments(message, comment(message));
  }

  private String comment(String message) {
    String configured;
    try (Config config = owner().config()) {
      configured = config.get("core.commentChar").orElse("#");
    }
    if (configured.equals("auto")) {
      return Messages.autoComment(message);
    }
    if (configured.isEmpty() || configured.contains("\n")) {
      throw new GitException(
          ErrorCode.INVALID, ErrorClass.CONFIG, "core.commentChar must be one line of at least one character", false);
    }
    return configured;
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
