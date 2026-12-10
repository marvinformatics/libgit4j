package com.marvinformatics.libgit4j;

/**
 * Which libgit2 subsystem reported an error ({@code git_error_t}, each constant {@code
 * GIT_ERROR_<NAME>}): {@link ErrorCode} says what went wrong, this says where. The constants are in
 * libgit2's order, from {@code GIT_ERROR_NONE}.
 */
public enum ErrorClass {
  NONE,
  NO_MEMORY,
  /** An operating system call failed, including a refused connection. */
  OS,
  INVALID,
  REFERENCE,
  ZLIB,
  REPOSITORY,
  CONFIG,
  REGEX,
  ODB,
  INDEX,
  OBJECT,
  /** The network and the git protocol. */
  NET,
  TAG,
  TREE,
  INDEXER,
  SSL,
  SUBMODULE,
  THREAD,
  STASH,
  CHECKOUT,
  FETCHHEAD,
  MERGE,
  SSH,
  FILTER,
  REVERT,
  /** A callback failed or cancelled the operation. */
  CALLBACK,
  CHERRYPICK,
  DESCRIBE,
  REBASE,
  FILESYSTEM,
  PATCH,
  WORKTREE,
  SHA,
  HTTP,
  INTERNAL,
  GRAFTS;

  static ErrorClass fromNativeCodeOrNone(int nativeErrorClass) {
    ErrorClass[] classes = values();
    return nativeErrorClass >= 0 && nativeErrorClass < classes.length ? classes[nativeErrorClass] : NONE;
  }
}
