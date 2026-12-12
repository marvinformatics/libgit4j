package com.marvinformatics.libgit4j;

/** What {@link Tree#walk} does after visiting an entry (git2-rs {@code TreeWalkResult}). */
public enum TreeWalkResult {
  /** Go on. */
  OK,
  /** Do not enter this directory; only {@link TreeWalkMode#PRE_ORDER} can skip one. */
  SKIP,
  /** Stop the walk; {@link Tree#walk} returns normally. */
  ABORT
}
