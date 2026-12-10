package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_REPOSITORY_INIT_BARE;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_REPOSITORY_INIT_MKPATH;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_REPOSITORY_INIT_OPTIONS_VERSION;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_init_options_init;

import com.marvinformatics.libgit4j.internal.ffi.git_repository_init_options;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Objects;

/**
 * Options for {@link Repository#init(java.nio.file.Path, InitOptions)}, named after {@code git init}'s
 * flags. The defaults create a non-bare SHA-1 repository, creating missing parent directories.
 *
 * <p>Corresponds to libgit2's {@code git_repository_init_options} and git2-rs {@code
 * RepositoryInitOptions}.
 */
public final class InitOptions {

  private boolean bare;
  private ObjectFormat objectFormat = ObjectFormat.SHA1;
  private String initialBranch;

  /** Creates options with the defaults: non-bare, SHA-1, libgit2's default initial branch. */
  public InitOptions() {}

  /** Creates a repository without a working directory, like {@code git init --bare}. */
  public InitOptions bare(boolean bare) {
    this.bare = bare;
    return this;
  }

  /** Chooses the hash for object ids, like {@code git init --object-format=<format>}. */
  public InitOptions objectFormat(ObjectFormat objectFormat) {
    this.objectFormat = Objects.requireNonNull(objectFormat, "objectFormat");
    return this;
  }

  /** Names the branch HEAD points to, like {@code git init --initial-branch=<name>}. */
  public InitOptions initialBranch(String initialBranch) {
    this.initialBranch = Objects.requireNonNull(initialBranch, "initialBranch");
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment options = git_repository_init_options.allocate(arena);
    Native.check(git_repository_init_options_init(options, GIT_REPOSITORY_INIT_OPTIONS_VERSION()));
    int flags = GIT_REPOSITORY_INIT_MKPATH();
    if (bare) {
      flags |= GIT_REPOSITORY_INIT_BARE();
    }
    git_repository_init_options.flags(options, flags);
    git_repository_init_options.oid_type(options, objectFormat.oidType());
    if (initialBranch != null) {
      git_repository_init_options.initial_head(options, arena.allocateFrom(initialBranch));
    }
    return options;
  }
}
