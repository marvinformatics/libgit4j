package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;
import java.util.Objects;
import java.util.Set;

/**
 * One line of {@code git status --porcelain} ({@code git_status_entry}, git2-rs {@code
 * StatusEntry}).
 *
 * @param path relative to the working tree, with {@code /} as separator; the new path of a rename
 * @param oldPath the path before a rename found by {@link StatusOptions#detectRenames}, else {@code
 *     null}; when the file was renamed both in the index and again in the working tree, the path
 *     before the index rename, the one {@code HEAD} has
 * @param status never empty
 */
public record StatusEntry(String path, String oldPath, Set<Status> status) {

  public StatusEntry {
    Objects.requireNonNull(path, "path");
    status = Set.copyOf(status);
  }

  static StatusEntry fromNative(MemorySegment entry) {
    MemorySegment fields = entry.reinterpret(git2().git_status_entry$sizeof());
    Set<Status> status = Status.fromLibgit2(git2().git_status_entry$status(fields));
    MemorySegment headToIndex = delta(git2().git_status_entry$head_to_index(fields));
    MemorySegment indexToWorkTree = delta(git2().git_status_entry$index_to_workdir(fields));
    String path = path(git2().git_diff_delta$new_file(indexToWorkTree != null ? indexToWorkTree : headToIndex));
    String oldPath = null;
    if (status.contains(Status.INDEX_RENAMED)) {
      oldPath = path(git2().git_diff_delta$old_file(headToIndex));
    } else if (status.contains(Status.WORKTREE_RENAMED)) {
      oldPath = path(git2().git_diff_delta$old_file(indexToWorkTree));
    }
    return new StatusEntry(path, oldPath, status);
  }

  private static MemorySegment delta(MemorySegment pointer) {
    return pointer.equals(MemorySegment.NULL) ? null : pointer.reinterpret(git2().git_diff_delta$sizeof());
  }

  private static String path(MemorySegment diffFile) {
    return Native.readCStringOrNull(git2().git_diff_file$path(diffFile));
  }
}
