package com.marvinformatics.libgit4j;

/**
 * An object's size in bytes and its type, as {@link Odb#readHeader} reads them; git2-rs returns them
 * as a {@code (usize, ObjectType)} tuple, LibGit2Sharp as {@code ObjectMetadata}.
 */
public record ObjectHeader(long size, ObjectType type) {}
