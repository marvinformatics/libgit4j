package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.util.EnumSet;
import java.util.Set;

/**
 * What a merge of the given commits into HEAD would do ({@code git_merge_analysis_t}, git2-rs {@code
 * MergeAnalysis}).
 */
public enum MergeAnalysis {
  /** A real merge is needed: the histories have diverged. */
  NORMAL,
  /** The commits are already in HEAD's history; there is nothing to merge. */
  UP_TO_DATE,
  /** HEAD is behind the commits and can move forward to them. */
  FASTFORWARD,
  /** HEAD is unborn, so the merge only points it at the commit. */
  UNBORN;

  int libgit2Value() {
    return switch (this) {
      case NORMAL -> git2().GIT_MERGE_ANALYSIS_NORMAL();
      case UP_TO_DATE -> git2().GIT_MERGE_ANALYSIS_UP_TO_DATE();
      case FASTFORWARD -> git2().GIT_MERGE_ANALYSIS_FASTFORWARD();
      case UNBORN -> git2().GIT_MERGE_ANALYSIS_UNBORN();
    };
  }

  static Set<MergeAnalysis> fromLibgit2(int flags) {
    Set<MergeAnalysis> analysis = EnumSet.noneOf(MergeAnalysis.class);
    for (MergeAnalysis value : values()) {
      if ((flags & value.libgit2Value()) != 0) {
        analysis.add(value);
      }
    }
    return Set.copyOf(analysis);
  }
}
