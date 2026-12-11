package com.marvinformatics.libgit4j;

/**
 * The summary line of {@code git diff --shortstat} ({@code git_diff_stats}, git2-rs {@code
 * DiffStats}).
 *
 * @param filesChanged files with any change
 * @param insertions lines added
 * @param deletions lines removed
 */
public record DiffStats(long filesChanged, long insertions, long deletions) {}
