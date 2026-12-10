package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Options for {@link Repository#init(Path, InitOptions)}, named after {@code git init}'s flags
 * ({@code git_repository_init_options}, git2-rs {@code RepositoryInitOptions}). By default: non-bare,
 * SHA-1, libgit2's default initial branch, missing parent directories created.
 */
public final class InitOptions {

  private boolean bare;
  private ObjectFormat objectFormat = ObjectFormat.SHA1;
  private String initialBranch;

  /** {@code git init --bare}. */
  public InitOptions bare(boolean bare) {
    this.bare = bare;
    return this;
  }

  /** {@code git init --object-format=<format>}. */
  public InitOptions objectFormat(ObjectFormat objectFormat) {
    this.objectFormat = Objects.requireNonNull(objectFormat, "objectFormat");
    return this;
  }

  /** {@code git init --initial-branch=<name>}. */
  public InitOptions initialBranch(String initialBranch) {
    this.initialBranch = Objects.requireNonNull(initialBranch, "initialBranch");
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment nativeOptions = git2().git_repository_init_options$allocate(arena);
    Native.check(
        git2().git_repository_init_options_init(
            nativeOptions, git2().GIT_REPOSITORY_INIT_OPTIONS_VERSION()));
    int flags = git2().GIT_REPOSITORY_INIT_MKPATH();
    if (bare) {
      flags |= git2().GIT_REPOSITORY_INIT_BARE();
    }
    git2().git_repository_init_options$flags(nativeOptions, flags);
    git2().git_repository_init_options$oid_type(nativeOptions, objectFormat.toOidType());
    if (initialBranch != null) {
      git2().git_repository_init_options$initial_head(nativeOptions, arena.allocateFrom(initialBranch));
    }
    return nativeOptions;
  }
}
