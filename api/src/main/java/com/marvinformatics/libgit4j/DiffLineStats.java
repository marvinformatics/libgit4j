package com.marvinformatics.libgit4j;

/**
 * How many lines of each kind a {@link Patch} has, as git2-rs {@code Patch::line_stats} returns
 * them; {@code git diff --numstat} shows the additions and deletions.
 *
 * @param context unchanged lines shown around the changes
 * @param additions added lines
 * @param deletions deleted lines
 */
public record DiffLineStats(long context, long additions, long deletions) {}
