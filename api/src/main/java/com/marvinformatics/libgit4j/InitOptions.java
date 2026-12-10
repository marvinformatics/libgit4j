package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Options for {@link Repository#init(Path, InitOptions)}, named after {@code git init}'s flags. The
 * defaults create a non-bare SHA-1 repository, creating missing parent directories.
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

  /**
   * Creates a repository without a working tree, like {@code git init --bare}.
   *
   * @param bare whether to create a bare repository
   * @return these options
   */
  public InitOptions bare(boolean bare) {
    this.bare = bare;
    return this;
  }

  /**
   * Chooses the hash for object ids, like {@code git init --object-format=<format>}.
   *
   * @param objectFormat the object format; {@link ObjectFormat#SHA1} by default
   * @return these options
   */
  public InitOptions objectFormat(ObjectFormat objectFormat) {
    this.objectFormat = Objects.requireNonNull(objectFormat, "objectFormat");
    return this;
  }

  /**
   * Names the branch HEAD points to, like {@code git init --initial-branch=<name>}.
   *
   * @param initialBranch the branch name, such as {@code main}
   * @return these options
   */
  public InitOptions initialBranch(String initialBranch) {
    this.initialBranch = Objects.requireNonNull(initialBranch, "initialBranch");
    return this;
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment nativeOptions = git2().git_repository_init_options$allocate(arena);
    Libgit2Calls.throwIfError(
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
