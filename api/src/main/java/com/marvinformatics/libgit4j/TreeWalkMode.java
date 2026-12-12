package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/** The order {@link Tree#walk} visits entries in ({@code git_treewalk_mode}, git2-rs {@code TreeWalkMode}). */
public enum TreeWalkMode {
  /** A directory before what it holds, like {@code git ls-tree -r -t}. */
  PRE_ORDER,
  /** A directory after what it holds. */
  POST_ORDER;

  int libgit2Value() {
    return this == PRE_ORDER ? git2().GIT_TREEWALK_PRE() : git2().GIT_TREEWALK_POST();
  }
}
