package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * Options for {@link Repository#apply} and {@link Repository#applyToTree} ({@code
 * git_apply_options}, git2-rs {@code ApplyOptions}). By default the patch is applied, like {@code
 * git apply}.
 */
public final class ApplyOptions {

  private boolean check;

  /**
   * {@code git apply --check}: reports whether the patch applies, failing as an apply would, but
   * changes nothing.
   */
  public ApplyOptions check(boolean on) {
    this.check = on;
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git2().git_apply_options$allocate(arena);
    Native.check(git2().git_apply_options_init(options, git2().GIT_APPLY_OPTIONS_VERSION()));
    git2().git_apply_options$flags(options, check ? git2().GIT_APPLY_CHECK() : 0);
    return options;
  }
}
