package com.marvinformatics.libgit4j;

/** Checks the {@code -m <parent>} number cherry-pick and revert take for a merge commit. */
final class Mainline {

  private Mainline() {}

  static int check(int parent) {
    if (parent < 0) {
      throw new IllegalArgumentException("mainline must be 0, or a 1-based parent number, not " + parent);
    }
    return parent;
  }
}
