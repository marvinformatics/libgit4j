package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * {@code git pack-objects}: collects objects, then writes them as one pack ({@code git_packbuilder},
 * git2-rs {@code PackBuilder}). It owns a native handle: close it, and use it only on the thread of
 * the {@link Repository} that made it.
 */
public final class PackBuilder extends NativeHandle {

  PackBuilder(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_packbuilder_free(ptr));
  }

  /**
   * Adds one object. The path it is stored at, or {@code null}, helps pick delta bases.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such object
   */
  public PackBuilder insert(Oid id, String path) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_packbuilder_insert(
              requireOpenPointer(), Native.allocateNativeOid(arena, id), Native.allocateOrNull(arena, path)));
    }
    return this;
  }

  /**
   * Adds an object by its type: a blob alone, a tree as {@link #insertTree}, a commit as {@link
   * #insertCommit}, and a tag with what it points to.
   */
  public PackBuilder insertRecursive(Oid id, String path) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_packbuilder_insert_recur(
              requireOpenPointer(), Native.allocateNativeOid(arena, id), Native.allocateOrNull(arena, path)));
    }
    return this;
  }

  /** Adds a tree and every tree and blob below it. */
  public PackBuilder insertTree(Oid tree) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_packbuilder_insert_tree(requireOpenPointer(), Native.allocateNativeOid(arena, tree)));
    }
    return this;
  }

  /** Adds a commit and its tree, with every tree and blob below it, but not its parents. */
  public PackBuilder insertCommit(Oid commit) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_packbuilder_insert_commit(requireOpenPointer(), Native.allocateNativeOid(arena, commit)));
    }
    return this;
  }

  /**
   * Adds every commit the walk yields, with their trees and blobs, like {@code git rev-list --objects}
   * piped to {@code git pack-objects}. It runs the walk, which is spent afterwards, its configuration
   * forgotten as when it ends.
   *
   * @throws IllegalArgumentException if the walk has {@link Revwalk#paths}, which libgit2's packing
   *     walk would ignore
   */
  public PackBuilder insertWalk(Revwalk walk) {
    if (walk.hasPaths()) {
      throw new IllegalArgumentException("insertWalk packs every commit a walk reaches; it cannot honour paths");
    }
    try {
      Native.check(git2().git_packbuilder_insert_walk(requireOpenPointer(), walk.requireOpenPointer()));
    } catch (RuntimeException | Error failure) {
      Failures.cleanUpAfter(failure, walk::reset);
      throw failure;
    }
    walk.forgetConfiguration();
    return this;
  }

  /**
   * Sets how many threads compute deltas, {@code 0} meaning one per CPU, like {@code pack.threads}.
   * Returns the number it will use, {@code 1} when libgit2 is built without threads.
   */
  public int setThreads(int threads) {
    return git2().git_packbuilder_set_threads(requireOpenPointer(), threads);
  }

  /** How many objects have been inserted. */
  public long objectCount() {
    return git2().git_packbuilder_object_count(requireOpenPointer());
  }

  /** How many objects the last write wrote. */
  public long written() {
    return git2().git_packbuilder_written(requireOpenPointer());
  }

  /** {@code git pack-objects --stdout}: the pack's bytes, without an index. */
  public byte[] writeToBytes() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      try {
        Native.check(git2().git_packbuilder_write_buf(buffer, requireOpenPointer()));
        return git2()
            .git_buf$ptr(buffer)
            .reinterpret(git2().git_buf$size(buffer))
            .toArray(ValueLayout.JAVA_BYTE);
      } finally {
        git2().git_buf_dispose(buffer);
      }
    }
  }

  /**
   * Writes {@code pack-<name>.pack} and its {@code .idx} into the repository's {@code objects/pack},
   * where the repository finds the objects at once, like {@code git repack} without {@code -d}.
   */
  public void write() {
    writeInto(MemorySegment.NULL);
  }

  /** Writes {@code pack-<name>.pack} and its {@code .idx} into an existing directory. */
  public void write(Path directory) {
    try (Arena arena = Arena.ofConfined()) {
      writeInto(arena.allocateFrom(Objects.requireNonNull(directory, "directory").toString()));
    }
  }

  private void writeInto(MemorySegment directory) {
    Native.check(
        git2().git_packbuilder_write(requireOpenPointer(), directory, 0, MemorySegment.NULL, MemorySegment.NULL));
  }

  /** The hex checksum in the written pack's file name, {@code pack-<name>.pack}; empty before a write. */
  public Optional<String> name() {
    return Optional.ofNullable(Native.readCStringOrNull(git2().git_packbuilder_name(requireOpenPointer())));
  }
}
