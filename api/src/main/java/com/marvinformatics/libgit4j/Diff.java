package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;

/**
 * The changes between two trees, a tree and the index, or the index and the working tree ({@code
 * git_diff}, git2-rs {@code Diff}). Get one from a {@code Repository.diff*} method.
 */
public final class Diff extends NativeHandle {

  Diff(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_diff_free(ptr));
  }

  /** {@code git diff --raw}: one entry per changed file, sorted by path. */
  public List<DiffDelta> deltas() {
    long count = git2().git_diff_num_deltas(requireOpenPointer());
    List<DiffDelta> deltas = new ArrayList<>();
    for (long i = 0; i < count; i++) {
      deltas.add(DiffDelta.fromNative(git2().git_diff_get_delta(requireOpenPointer(), i)));
    }
    return List.copyOf(deltas);
  }

  /** {@code git diff --shortstat}. */
  public DiffStats stats() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_diff_get_stats(out, requireOpenPointer()));
      MemorySegment stats = Native.readPointer(out);
      try {
        return new DiffStats(
            git2().git_diff_stats_files_changed(stats),
            git2().git_diff_stats_insertions(stats),
            git2().git_diff_stats_deletions(stats));
      } finally {
        git2().git_diff_stats_free(stats);
      }
    }
  }

  /** {@code git diff}, {@code --raw}, {@code --name-status} and the like, as text. */
  public String toText(DiffFormat format) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      try {
        Native.check(git2().git_diff_to_buf(buffer, requireOpenPointer(), format.libgit2Value()));
        MemorySegment text = git2().git_buf$ptr(buffer);
        return text.equals(MemorySegment.NULL) ? "" : Native.readCStringOrNull(text);
      } finally {
        git2().git_buf_dispose(buffer);
      }
    }
  }

  /**
   * {@code git patch-id}: an id of this diff's content that ignores line numbers and whitespace, so
   * two commits making the same change share it ({@code git_diff_patchid}, git2-rs {@code patchid}).
   */
  public Oid patchId() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      Native.check(git2().git_diff_patchid(id, requireOpenPointer(), MemorySegment.NULL));
      return Native.toOidOrNull(id);
    }
  }

  /** Pairs files as renames and copies the way {@code diff.renames} says; see {@link DiffFindOptions}. */
  public Diff findSimilar() {
    return findSimilar(new DiffFindOptions());
  }

  /** {@code -M}, {@code -C} and {@code -B}: turns deletes and adds into renames and copies in place. */
  public Diff findSimilar(DiffFindOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_diff_find_similar(requireOpenPointer(), options.toNative(arena)));
    }
    return this;
  }

  /**
   * Adds {@code other}'s changes to this diff in place, as if it were one diff, such as {@code HEAD}
   * to the index merged with the index to the working tree ({@code git_diff_merge}, git2-rs {@code
   * merge}).
   */
  public Diff merge(Diff other) {
    Native.check(git2().git_diff_merge(requireOpenPointer(), other.requireOpenPointer()));
    return this;
  }

  @Override
  String describeOpen() {
    return "diff of " + git2().git_diff_num_deltas(requireOpenPointer()) + " files";
  }
}
