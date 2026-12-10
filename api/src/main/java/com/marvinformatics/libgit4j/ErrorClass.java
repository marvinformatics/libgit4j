package com.marvinformatics.libgit4j;

/**
 * Which libgit2 subsystem reported an error ({@code git_error_t}). {@link ErrorCode} says what went
 * wrong; this says where. The constants are in libgit2's order, from {@code GIT_ERROR_NONE}.
 */
public enum ErrorClass {
  /** No subsystem recorded an error ({@code GIT_ERROR_NONE}). */
  NONE,
  /** Out of memory ({@code GIT_ERROR_NOMEMORY}). */
  NO_MEMORY,
  /** An operating system call failed, including a refused connection ({@code GIT_ERROR_OS}). */
  OS,
  /** An invalid argument or state ({@code GIT_ERROR_INVALID}). */
  INVALID,
  /** References ({@code GIT_ERROR_REFERENCE}). */
  REFERENCE,
  /** zlib compression ({@code GIT_ERROR_ZLIB}). */
  ZLIB,
  /** Opening or reading the repository ({@code GIT_ERROR_REPOSITORY}). */
  REPOSITORY,
  /** Configuration ({@code GIT_ERROR_CONFIG}). */
  CONFIG,
  /** Regular expressions ({@code GIT_ERROR_REGEX}). */
  REGEX,
  /** The object database ({@code GIT_ERROR_ODB}). */
  ODB,
  /** The index ({@code GIT_ERROR_INDEX}). */
  INDEX,
  /** Objects ({@code GIT_ERROR_OBJECT}). */
  OBJECT,
  /** The network and the git protocol ({@code GIT_ERROR_NET}). */
  NET,
  /** Tags ({@code GIT_ERROR_TAG}). */
  TAG,
  /** Trees ({@code GIT_ERROR_TREE}). */
  TREE,
  /** Writing and indexing packs ({@code GIT_ERROR_INDEXER}). */
  INDEXER,
  /** TLS ({@code GIT_ERROR_SSL}). */
  SSL,
  /** Submodules ({@code GIT_ERROR_SUBMODULE}). */
  SUBMODULE,
  /** Threads ({@code GIT_ERROR_THREAD}). */
  THREAD,
  /** Stash ({@code GIT_ERROR_STASH}). */
  STASH,
  /** Checkout ({@code GIT_ERROR_CHECKOUT}). */
  CHECKOUT,
  /** {@code FETCH_HEAD} ({@code GIT_ERROR_FETCHHEAD}). */
  FETCHHEAD,
  /** Merge ({@code GIT_ERROR_MERGE}). */
  MERGE,
  /** SSH ({@code GIT_ERROR_SSH}). */
  SSH,
  /** Filters ({@code GIT_ERROR_FILTER}). */
  FILTER,
  /** Revert ({@code GIT_ERROR_REVERT}). */
  REVERT,
  /** A callback failed or cancelled the operation ({@code GIT_ERROR_CALLBACK}). */
  CALLBACK,
  /** Cherry-pick ({@code GIT_ERROR_CHERRYPICK}). */
  CHERRYPICK,
  /** Describe ({@code GIT_ERROR_DESCRIBE}). */
  DESCRIBE,
  /** Rebase ({@code GIT_ERROR_REBASE}). */
  REBASE,
  /** The filesystem ({@code GIT_ERROR_FILESYSTEM}). */
  FILESYSTEM,
  /** Patches ({@code GIT_ERROR_PATCH}). */
  PATCH,
  /** Worktrees ({@code GIT_ERROR_WORKTREE}). */
  WORKTREE,
  /** Hashing ({@code GIT_ERROR_SHA}). */
  SHA,
  /** HTTP ({@code GIT_ERROR_HTTP}). */
  HTTP,
  /** An internal libgit2 error ({@code GIT_ERROR_INTERNAL}). */
  INTERNAL,
  /** Grafts ({@code GIT_ERROR_GRAFTS}). */
  GRAFTS;

  static ErrorClass fromNativeCodeOrNone(int nativeErrorClass) {
    ErrorClass[] classes = values();
    return nativeErrorClass >= 0 && nativeErrorClass < classes.length ? classes[nativeErrorClass] : NONE;
  }
}
