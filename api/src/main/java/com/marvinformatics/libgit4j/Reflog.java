package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

/**
 * The reflog of one reference, read into memory by {@link Repository#reflog} ({@code git_reflog},
 * git2-rs {@code Reflog}). Entries count from {@code 0}, the newest, as in {@code HEAD@{0}}. Changes
 * stay in memory until {@link #write()}. It owns a native handle: close it, and use it only on the
 * thread of the {@link Repository} that made it.
 */
public final class Reflog extends NativeHandle {

  Reflog(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_reflog_free(ptr));
  }

  /** How many entries it has. */
  public int entryCount() {
    return Math.toIntExact(git2().git_reflog_entrycount(requireOpenPointer()));
  }

  /**
   * The entry at {@code index}, {@code 0} for the newest.
   *
   * @param index the entry, {@code 0} for the newest
   * @throws IndexOutOfBoundsException if {@code index} is negative or not below {@link #entryCount()}
   */
  public ReflogEntry entry(int index) {
    MemorySegment entry =
        index < 0 ? MemorySegment.NULL : git2().git_reflog_entry_byindex(requireOpenPointer(), index);
    if (entry.equals(MemorySegment.NULL)) {
      throw new IndexOutOfBoundsException("No reflog entry " + index + " of " + entryCount());
    }
    return ReflogEntry.fromNative(entry);
  }

  /** {@code git reflog show}: every entry, newest first. */
  public List<ReflogEntry> entries() {
    return IntStream.range(0, entryCount()).mapToObj(this::entry).toList();
  }

  /**
   * Adds a newest entry moving from the current newest one's id to {@code newId}. Newlines in the
   * message become spaces, as git writes them.
   *
   * @param newId what the reference now points to
   * @param committer who moved it, and when
   * @param message why, or {@code null} for none
   */
  public void append(Oid newId, Signature committer, String message) {
    Objects.requireNonNull(newId, "newId");
    Objects.requireNonNull(committer, "committer");
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_reflog_append(
              requireOpenPointer(),
              Native.allocateNativeOid(arena, newId),
              committer.toNativeFreedWith(arena),
              Native.allocateOrNull(arena, message)));
    }
  }

  /**
   * {@code git reflog delete <ref>@{<index>}}: removes an entry.
   *
   * @param index the entry, {@code 0} for the newest
   * @param rewritePreviousEntry {@code true} to point the next newer entry's old id at the entry now
   *     below it, like {@code --rewrite}, so the history stays continuous
   * @throws IndexOutOfBoundsException if {@code index} is negative
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such entry
   */
  public void remove(int index, boolean rewritePreviousEntry) {
    if (index < 0) {
      throw new IndexOutOfBoundsException("No reflog entry " + index + " of " + entryCount());
    }
    Native.check(git2().git_reflog_drop(requireOpenPointer(), index, rewritePreviousEntry ? 1 : 0));
  }

  /** Saves the entries back to the reflog file. */
  public void write() {
    Native.check(git2().git_reflog_write(requireOpenPointer()));
  }

  @Override
  String describeOpen() {
    return "reflog with " + entryCount() + " entries";
  }
}
