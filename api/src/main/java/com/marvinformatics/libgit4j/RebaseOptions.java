package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * Options for {@link Repository#rebase} and {@link Repository#openRebase} ({@code
 * git_rebase_options}, git2-rs {@code RebaseOptions}). By default the rebase runs in the work tree
 * like {@code git rebase --merge}, with {@link MergeOptions} and {@link CheckoutOptions} defaults,
 * and rewrites notes as {@code notes.rewriteRef} says.
 */
public final class RebaseOptions {

  private boolean quiet;
  private boolean inMemory;
  private String rewriteNotesRef;
  private MergeOptions mergeOptions = new MergeOptions();
  private CheckoutOptions checkoutOptions = new CheckoutOptions();

  /** {@code --quiet}: records it in the rebase state so other tools that resume it stay quiet. */
  public RebaseOptions quiet(boolean quiet) {
    this.quiet = quiet;
    return this;
  }

  /**
   * Rebases in memory: touches neither HEAD, the index, the work tree nor {@code .git/rebase-merge},
   * and cannot be {@linkplain Repository#openRebase reopened}. Each {@link Rebase#next()} leaves its
   * result in {@link Rebase#inMemoryIndex()}.
   */
  public RebaseOptions inMemory(boolean inMemory) {
    this.inMemory = inMemory;
    return this;
  }

  boolean isInMemory() {
    return inMemory;
  }

  /** The notes reference, such as {@code refs/notes/commits}, whose notes follow rewritten commits. */
  public RebaseOptions rewriteNotesRef(String rewriteNotesRef) {
    this.rewriteNotesRef = rewriteNotesRef;
    return this;
  }

  /** How to merge each commit onto the new base, such as {@code -X theirs} with {@link FileFavor#THEIRS}. */
  public RebaseOptions mergeOptions(MergeOptions mergeOptions) {
    this.mergeOptions = mergeOptions;
    return this;
  }

  /** How to update the work tree at each step. */
  public RebaseOptions checkoutOptions(CheckoutOptions checkoutOptions) {
    this.checkoutOptions = checkoutOptions;
    return this;
  }

  MemorySegment toNative(Arena arena, RebaseSquash squash) {
    MemorySegment options = git2().git_rebase_options$allocate(arena);
    Native.check(git2().git_rebase_options_init(options, git2().GIT_REBASE_OPTIONS_VERSION()));
    git2().git_rebase_options$quiet(options, quiet ? 1 : 0);
    git2().git_rebase_options$inmemory(options, inMemory ? 1 : 0);
    git2().git_rebase_options$rewrite_notes_ref(options, Native.allocateOrNull(arena, rewriteNotesRef));
    git2().git_rebase_options$merge_options(options, mergeOptions.toNative(arena));
    git2().git_rebase_options$checkout_options(options, checkoutOptions.toNative(arena));
    git2().git_rebase_options$commit_create_cb(options, squash.upcall(arena));
    return options;
  }
}
