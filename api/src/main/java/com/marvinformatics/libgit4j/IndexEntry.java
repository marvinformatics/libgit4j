package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.time.Instant;
import java.util.Objects;

/**
 * One file of an index, as {@code git ls-files --stage} prints it ({@code git_index_entry}, git2-rs
 * {@code IndexEntry}).
 *
 * @param path relative to the work tree, with {@code /} as separator
 * @param id the staged blob, or commit for a submodule
 * @param mode such as {@link FileMode#BLOB}
 * @param stage 0 for a file without a conflict; 1, 2 and 3 for the ancestor, ours and theirs of a
 *     conflict
 * @param size the work tree file's size when it was staged, modulo 2<sup>32</sup> as git stores it;
 *     0 when it was staged from an id alone
 * @param modified the work tree file's modification time when it was staged; {@link Instant#EPOCH}
 *     when it was staged from an id alone
 */
public record IndexEntry(String path, Oid id, FileMode mode, int stage, long size, Instant modified) {

  /**
   * An entry as given, checked.
   *
   * @throws NullPointerException if {@code path}, {@code id}, {@code mode} or {@code modified} is
   *     {@code null}
   * @throws IllegalArgumentException if {@code stage} is not 0 to 3
   */
  public IndexEntry {
    Objects.requireNonNull(path, "path");
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(mode, "mode");
    Objects.requireNonNull(modified, "modified");
    requireStage(stage);
  }

  static int requireStage(int stage) {
    if (stage < 0 || stage > 3) {
      throw new IllegalArgumentException("stage must be 0 to 3, was " + stage);
    }
    return stage;
  }

  /**
   * An entry at stage 0 with no work tree file data, as {@code git update-index --cacheinfo} adds
   * one.
   */
  public IndexEntry(String path, Oid id, FileMode mode) {
    this(path, id, mode, 0, 0, Instant.EPOCH);
  }

  static IndexEntry fromNativeOrNull(MemorySegment entry) {
    if (entry.equals(MemorySegment.NULL)) {
      return null;
    }
    MemorySegment fields = entry.reinterpret(git2().git_index_entry$sizeof());
    MemorySegment mtime = git2().git_index_entry$mtime(fields);
    return new IndexEntry(
        Native.readCStringOrNull(git2().git_index_entry$path(fields)),
        Native.toOidOrNull(git2().git_index_entry$id(fields)),
        FileMode.fromLibgit2(git2().git_index_entry$mode(fields)),
        git2().git_index_entry_stage(fields),
        Integer.toUnsignedLong(git2().git_index_entry$file_size(fields)),
        Instant.ofEpochSecond(
            Integer.toUnsignedLong(git2().git_index_time$seconds(mtime)),
            Integer.toUnsignedLong(git2().git_index_time$nanoseconds(mtime))));
  }

  MemorySegment toNative(Arena arena) {
    MemorySegment entry = git2().git_index_entry$allocate(arena);
    git2().git_index_entry$path(entry, arena.allocateFrom(path));
    git2().git_index_entry$id(entry, Native.allocateNativeOid(arena, id));
    git2().git_index_entry$mode(entry, mode.libgit2Value());
    git2().git_index_entry$file_size(entry, (int) size);
    MemorySegment mtime = git2().git_index_entry$mtime(entry);
    git2().git_index_time$seconds(mtime, (int) modified.getEpochSecond());
    git2().git_index_time$nanoseconds(mtime, modified.getNano());
    git2()
        .git_index_entry$flags(
            entry, (short) ((stage << git2().GIT_INDEX_ENTRY_STAGESHIFT()) & git2().GIT_INDEX_ENTRY_STAGEMASK()));
    return entry;
  }
}
