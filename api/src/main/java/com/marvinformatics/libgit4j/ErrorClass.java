package com.marvinformatics.libgit4j;

/**
 * Which libgit2 subsystem reported an error ({@code git_error_t}). {@link ErrorCode} says what went
 * wrong; this says where.
 */
public enum ErrorClass {
  NONE,
  NO_MEMORY,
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

  static ErrorClass fromValue(int value) {
    ErrorClass[] classes = values();
    return value >= 0 && value < classes.length ? classes[value] : NONE;
  }
}
