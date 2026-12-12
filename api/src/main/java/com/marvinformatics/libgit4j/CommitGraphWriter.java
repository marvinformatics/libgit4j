package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;

/**
 * Writes the {@code objects/info/commit-graph} file that speeds up history walks, like {@code git
 * commit-graph write} ({@code git_commit_graph_writer}). Get one from {@link
 * Repository#commitGraphWriter()}, add commits, then {@link #write()}.
 */
public final class CommitGraphWriter extends NativeHandle {

  CommitGraphWriter(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_commit_graph_writer_free(ptr));
  }

  /**
   * Adds every commit the walk would return, as {@code git commit-graph write --reachable} does with a
   * walk from every reference, such as {@code revwalk().pushGlob("*")}.
   *
   * @throws IllegalArgumentException if another repository made the walk
   */
  public CommitGraphWriter addRevwalk(Revwalk revwalk) {
    if (revwalk.owner() != owner()) {
      throw new IllegalArgumentException(revwalk + " walks another repository than this writer's");
    }
    Native.check(git2().git_commit_graph_writer_add_revwalk(requireOpenPointer(), revwalk.requireOpenPointer()));
    return this;
  }

  /**
   * Adds every commit in the pack this {@code .idx} file indexes, like {@code git commit-graph write
   * --stdin-packs}.
   *
   * @param indexFile such as {@code .git/objects/pack/pack-<id>.idx}
   */
  public CommitGraphWriter addIndexFile(Path indexFile) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_commit_graph_writer_add_index_file(
              requireOpenPointer(), owner().requireOpenPointer(), arena.allocateFrom(indexFile.toString())));
    }
    return this;
  }

  /** Writes the commits added so far to {@code objects/info/commit-graph}, replacing the file there. */
  public void write() {
    Native.check(git2().git_commit_graph_writer_commit(requireOpenPointer()));
  }

  /** The {@code commit-graph} file {@link #write()} would write, without writing it. */
  public byte[] dump() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      try {
        Native.check(git2().git_commit_graph_writer_dump(buffer, requireOpenPointer()));
        long size = git2().git_buf$size(buffer);
        return size == 0 ? new byte[0] : git2().git_buf$ptr(buffer).reinterpret(size).toArray(JAVA_BYTE);
      } finally {
        git2().git_buf_dispose(buffer);
      }
    }
  }

  @Override
  String describeOpen() {
    return "commit-graph writer for " + owner().gitDir();
  }
}
