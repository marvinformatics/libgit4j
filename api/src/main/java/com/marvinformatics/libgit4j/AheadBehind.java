package com.marvinformatics.libgit4j;

/**
 * {@code git rev-list --left-right --count <local>...<upstream>}: how far two commits have diverged
 * ({@code git_graph_ahead_behind}, git2-rs {@code graph_ahead_behind}).
 *
 * @param ahead commits reachable from the local commit but not from the upstream
 * @param behind commits reachable from the upstream but not from the local commit
 */
public record AheadBehind(long ahead, long behind) {}
