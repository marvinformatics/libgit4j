package com.marvinformatics.libgit4j;

/**
 * How far a fetch has got ({@code git_indexer_progress}), like the "Receiving objects" and "Resolving
 * deltas" lines of {@code git fetch --progress}. {@code localObjects} are reused from the local
 * repository to complete thin packs.
 */
public record TransferProgress(
    long totalObjects, long receivedObjects, long indexedObjects, long localObjects, long receivedBytes) {}
