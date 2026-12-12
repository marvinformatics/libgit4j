package com.marvinformatics.libgit4j;

import java.util.Set;

/**
 * The outcome of {@link Repository#mergeAnalysis}: what the merge would do and what {@code
 * merge.ff} asks for, the pair git2-rs {@code merge_analysis} returns.
 *
 * @param analysis such as {@code [NORMAL]} or {@code [FASTFORWARD, NORMAL]}; empty when nothing
 *     applies
 * @param preference the configured fast-forward preference
 */
public record MergeAnalysisResult(Set<MergeAnalysis> analysis, MergePreference preference) {

  /** Copies {@code analysis}. */
  public MergeAnalysisResult {
    analysis = Set.copyOf(analysis);
  }
}
