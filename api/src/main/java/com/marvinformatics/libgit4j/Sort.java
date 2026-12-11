package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.util.Set;

/** The order a {@link Revwalk} returns commits in ({@code git_sort_t}, git2-rs {@code Sort}). */
public enum Sort {
  /** {@code git rev-list --topo-order}: no parent before all of its children. */
  TOPOLOGICAL,
  /** {@code git rev-list --date-order}-like: by commit time, newest first. */
  TIME,
  /** {@code git rev-list --reverse}: the chosen order, oldest first. */
  REVERSE;

  int libgit2Value() {
    return switch (this) {
      case TOPOLOGICAL -> git2().GIT_SORT_TOPOLOGICAL();
      case TIME -> git2().GIT_SORT_TIME();
      case REVERSE -> git2().GIT_SORT_REVERSE();
    };
  }

  static int libgit2Value(Set<Sort> sorting) {
    int value = git2().GIT_SORT_NONE();
    for (Sort sort : sorting) {
      value |= sort.libgit2Value();
    }
    return value;
  }
}
