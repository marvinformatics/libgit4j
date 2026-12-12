package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Options for {@link Repository#stashApply} and {@link Repository#stashPop} ({@code
 * git_stash_apply_options}, git2-rs {@code StashApplyOptions}). By default it is {@code git stash
 * apply}: the saved changes come back to the work tree, new files staged, with {@link
 * CheckoutOptions} defaults.
 */
public final class StashApplyOptions {

  private boolean reinstateIndex;
  private CheckoutOptions checkoutOptions = new CheckoutOptions();
  private Consumer<StashApplyProgress> progress;

  /** {@code --index}: also restores what was staged to the index. */
  public StashApplyOptions reinstateIndex(boolean reinstateIndex) {
    this.reinstateIndex = reinstateIndex;
    return this;
  }

  /** How to update the work tree. */
  public StashApplyOptions checkoutOptions(CheckoutOptions checkoutOptions) {
    this.checkoutOptions = checkoutOptions;
    return this;
  }

  /**
   * Told each {@link StashApplyProgress} stage on the calling thread. What it throws stops the apply,
   * which then throws a {@link GitException} of {@link ErrorCode#USER} and {@link
   * ErrorClass#CALLBACK} with it as the cause.
   */
  public StashApplyOptions progress(Consumer<StashApplyProgress> progress) {
    this.progress = progress;
    return this;
  }

  MemorySegment toNative(Arena arena, AtomicReference<Throwable> failure) {
    MemorySegment options = git2().git_stash_apply_options$allocate(arena);
    Native.check(git2().git_stash_apply_options_init(options, git2().GIT_STASH_APPLY_OPTIONS_VERSION()));
    git2().git_stash_apply_options$flags(
        options, reinstateIndex ? git2().GIT_STASH_APPLY_REINSTATE_INDEX() : git2().GIT_STASH_APPLY_DEFAULT());
    git2().git_stash_apply_options$checkout_options(options, checkoutOptions.toNative(arena));
    if (progress != null) {
      git2().git_stash_apply_options$progress_cb(
          options,
          git2().git_stash_apply_progress_cb$allocate(
              (stage, payload) -> {
                try {
                  progress.accept(StashApplyProgress.fromLibgit2(stage));
                  return 0;
                } catch (Throwable e) {
                  failure.set(e);
                  return git2().GIT_EUSER();
                }
              },
              arena));
    }
    return options;
  }
}
