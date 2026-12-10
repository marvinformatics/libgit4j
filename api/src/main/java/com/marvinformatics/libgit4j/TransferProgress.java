package com.marvinformatics.libgit4j;

/**
 * How far a fetch has got, as libgit2 reports it while receiving and indexing a pack ({@code
 * git_indexer_progress}). Like the "Receiving objects" and "Resolving deltas" lines of {@code git
 * fetch --progress}.
 *
 * @param totalObjects objects the server is sending
 * @param receivedObjects objects received so far
 * @param indexedObjects objects written to the local pack index so far
 * @param localObjects objects reused from the local repository to complete thin packs
 * @param receivedBytes bytes received so far
 */
public record TransferProgress(
    long totalObjects, long receivedObjects, long indexedObjects, long localObjects, long receivedBytes) {}
