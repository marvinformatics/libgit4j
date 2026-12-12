package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * The repository's object database ({@code git_odb}), from {@link Repository#odb()}; git2-rs {@code
 * Odb}, LibGit2Sharp {@code ObjectDatabase}.
 */
public final class Odb extends NativeHandle {

  Odb(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_odb_free(ptr));
  }

  /**
   * The size and type of object {@code id}, read without loading its content, like {@code git
   * cat-file -s} and {@code -t} ({@code git_odb_read_header}).
   *
   * @throws GitException of code {@link ErrorCode#NOT_FOUND} if the database has no such object
   */
  public ObjectHeader readHeader(Oid id) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment size = arena.allocate(JAVA_LONG);
      MemorySegment type = arena.allocate(JAVA_INT);
      Native.check(
          git2().git_odb_read_header(size, type, requireOpenPointer(), Native.allocateNativeOid(arena, id)));
      return new ObjectHeader(size.get(JAVA_LONG, 0), ObjectType.fromLibgit2(type.get(JAVA_INT, 0)));
    }
  }

  @Override
  String describeOpen() {
    return "object database of " + owner().gitDir();
  }
}
