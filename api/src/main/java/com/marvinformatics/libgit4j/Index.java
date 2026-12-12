package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The staging area of a repository, owned by it ({@code git_index}, git2-rs {@code Index}). Changes
 * stay in memory until {@link #write()}; {@link #writeTree()} needs no {@link #write()} first.
 * Symbolic links are staged as links, mode {@code 120000}, where {@code core.symlinks} is true, as
 * libgit2 sets it on init except on Windows.
 */
public final class Index extends NativeHandle {

  Index(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_index_free(ptr));
  }

  /**
   * {@code git add <path>}: stages one file of the working tree.
   *
   * @param path relative to the working tree, with {@code /} as separator
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the file does not exist, {@link
   *     ErrorCode#BARE_REPO} in a bare repository, {@link ErrorCode#GENERIC} for a path git refuses,
   *     such as a symbolic link named {@code .gitmodules}; see {@link TreeBuilder} for those
   */
  public void addPath(String path) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_index_add_bypath(requireOpenPointer(), arena.allocateFrom(path)));
    }
  }

  /**
   * {@code git add -A}: stages every new, changed and deleted file of the working tree, skipping
   * ignored files.
   *
   * @throws GitException {@link ErrorCode#BARE_REPO} in a bare repository
   */
  public void addAll() {
    addAll(List.of());
  }

  /**
   * {@code git add -A <pathspec>...}: stages new, changed and deleted files that match, the whole
   * working tree when {@code pathspecs} is empty, skipping ignored files.
   *
   * @throws GitException {@link ErrorCode#BARE_REPO} in a bare repository
   */
  public void addAll(List<String> pathspecs) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_index_add_all(
              requireOpenPointer(),
              Native.allocateGitStrarrayOrNull(arena, pathspecs),
              git2().GIT_INDEX_ADD_DEFAULT(),
              MemorySegment.NULL,
              MemorySegment.NULL));
    }
  }

  /**
   * {@code git rm --cached <path>}: unstages one file, leaving the working tree alone.
   *
   * @param path relative to the working tree, with {@code /} as separator
   */
  public void removePath(String path) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_index_remove_bypath(requireOpenPointer(), arena.allocateFrom(path)));
    }
  }

  /**
   * {@code git rm --cached -r <pathspec>...}: unstages every file that matches, the whole index when
   * {@code pathspecs} is empty, leaving the working tree alone ({@code git_index_remove_all}).
   */
  public void removeAll(List<String> pathspecs) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_index_remove_all(
              requireOpenPointer(),
              Native.allocateGitStrarrayOrNull(arena, pathspecs),
              MemorySegment.NULL,
              MemorySegment.NULL));
    }
  }

  /**
   * {@code git add -u <pathspec>...}: restages the tracked files that match, the whole index when
   * {@code pathspecs} is empty, and unstages those deleted from the working tree; new files stay
   * untracked ({@code git_index_update_all}).
   *
   * @throws GitException {@link ErrorCode#BARE_REPO} in a bare repository
   */
  public void updateAll(List<String> pathspecs) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_index_update_all(
              requireOpenPointer(),
              Native.allocateGitStrarrayOrNull(arena, pathspecs),
              MemorySegment.NULL,
              MemorySegment.NULL));
    }
  }

  /** {@code git ls-files --stage | wc -l}: how many entries the index holds, conflict stages included. */
  public long entryCount() {
    return git2().git_index_entrycount(requireOpenPointer());
  }

  /**
   * {@code git ls-files --stage}: every entry, sorted by path and then stage, as git2-rs {@code
   * Index::iter}.
   */
  public List<IndexEntry> entries() {
    long count = entryCount();
    List<IndexEntry> entries = new ArrayList<>();
    for (long i = 0; i < count; i++) {
      entries.add(IndexEntry.fromNativeOrNull(git2().git_index_get_byindex(requireOpenPointer(), i)));
    }
    return entries;
  }

  /** {@link #entry(String, int)} at stage 0, the stage of every file without a conflict. */
  public Optional<IndexEntry> entry(String path) {
    return entry(path, 0);
  }

  /**
   * {@code git ls-files --stage -- <path>}: the entry of {@code path} at {@code stage}, as git2-rs
   * {@code Index::get_path}.
   *
   * @param path relative to the working tree, with {@code /} as separator
   * @param stage 0 for a file without a conflict; 1, 2 and 3 for the ancestor, ours and theirs of a
   *     conflict
   * @throws IllegalArgumentException if {@code stage} is not 0 to 3
   */
  public Optional<IndexEntry> entry(String path, int stage) {
    try (Arena arena = Arena.ofConfined()) {
      return Optional.ofNullable(
          IndexEntry.fromNativeOrNull(
              git2()
                  .git_index_get_bypath(
                      requireOpenPointer(), arena.allocateFrom(path), IndexEntry.requireStage(stage))));
    }
  }

  /**
   * {@code git update-index --add --cacheinfo <mode>,<id>,<path>}: adds the entry, or replaces the
   * one at its path and stage, without reading the working tree ({@code git_index_add}, git2-rs
   * {@code Index::add}). Its size and modification time are stored as given, so git compares the
   * file's contents rather than trusting them.
   *
   * @throws GitException {@link ErrorCode#INVALID} if the mode is not one an index can hold, {@link
   *     ErrorCode#GENERIC} if {@code id} is not in the repository's object database or the path is
   *     one git refuses
   */
  public void add(IndexEntry entry) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_index_add(requireOpenPointer(), entry.toNative(arena)));
    }
  }

  /**
   * {@code git update-index --force-remove}, for one stage: removes the entry of {@code path} at
   * {@code stage} ({@code git_index_remove}, git2-rs {@code Index::remove}).
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such entry
   * @throws IllegalArgumentException if {@code stage} is not 0 to 3
   */
  public void remove(String path, int stage) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_index_remove(requireOpenPointer(), arena.allocateFrom(path), IndexEntry.requireStage(stage)));
    }
  }

  /** {@code git read-tree --empty}: removes every entry, in memory until {@link #write()}. */
  public void clear() {
    Native.check(git2().git_index_clear(requireOpenPointer()));
  }

  /** Saves the staged changes to {@code .git/index}. */
  public void write() {
    Native.check(git2().git_index_write(requireOpenPointer()));
  }

  /**
   * {@code git write-tree}: writes the staged files as trees to the object database.
   *
   * @return the id of the root tree, for {@link Repository#commit}
   * @throws GitException {@link ErrorCode#UNMERGED} if the index has conflicts
   */
  public Oid writeTree() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      Native.check(git2().git_index_write_tree(id, requireOpenPointer()));
      return Native.toOidOrNull(id);
    }
  }

  /**
   * {@code git write-tree} for an index with no repository of its own, such as {@link
   * Repository#mergeCommits} returns: writes its trees to {@code repository}.
   *
   * @throws GitException {@link ErrorCode#UNMERGED} if the index has conflicts
   */
  public Oid writeTreeTo(Repository repository) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      Native.check(git2().git_index_write_tree_to(id, requireOpenPointer(), repository.requireOpenPointer()));
      return Native.toOidOrNull(id);
    }
  }

  /**
   * Re-reads {@code .git/index}, as after another process such as the git CLI changed it.
   *
   * @param force drops changes made through this handle that were not written; otherwise it reads
   *     only when the file changed
   */
  public void read(boolean force) {
    Native.check(git2().git_index_read(requireOpenPointer(), force ? 1 : 0));
  }

  /** Whether a merge left conflicted files, as {@code git ls-files --unmerged} would list. */
  public boolean hasConflicts() {
    return git2().git_index_has_conflicts(requireOpenPointer()) == 1;
  }

  /** {@code git ls-files --unmerged}: every conflicted file, in path order. */
  public List<IndexConflict> conflicts() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment iteratorOut = Native.allocateOutPointer(arena);
      Native.check(git2().git_index_conflict_iterator_new(iteratorOut, requireOpenPointer()));
      MemorySegment iterator = Native.readPointer(iteratorOut);
      try {
        MemorySegment ancestor = Native.allocateOutPointer(arena);
        MemorySegment ours = Native.allocateOutPointer(arena);
        MemorySegment theirs = Native.allocateOutPointer(arena);
        List<IndexConflict> conflicts = new ArrayList<>();
        int result;
        while ((result = git2().git_index_conflict_next(ancestor, ours, theirs, iterator)) == 0) {
          conflicts.add(conflict(ancestor, ours, theirs));
        }
        if (result != ErrorCode.ITERATION_OVER.libgit2Value()) {
          Native.check(result);
        }
        return List.copyOf(conflicts);
      } finally {
        git2().git_index_conflict_iterator_free(iterator);
      }
    }
  }

  /** The conflict on one path; empty if that path is not conflicted. */
  public Optional<IndexConflict> conflict(String path) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment ancestor = Native.allocateOutPointer(arena);
      MemorySegment ours = Native.allocateOutPointer(arena);
      MemorySegment theirs = Native.allocateOutPointer(arena);
      int result =
          git2().git_index_conflict_get(ancestor, ours, theirs, requireOpenPointer(), arena.allocateFrom(path));
      if (result == ErrorCode.NOT_FOUND.libgit2Value()) {
        return Optional.empty();
      }
      Native.check(result);
      return Optional.of(conflict(ancestor, ours, theirs));
    }
  }

  /**
   * Drops the conflict stages of one path without staging anything, so the path leaves the index. To
   * resolve a conflict with the work tree's file, {@link #addPath} alone is enough: it replaces the
   * stages. A path without conflict stages is left alone.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the index has no entry for the path at all
   */
  public void conflictRemove(String path) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_index_conflict_remove(requireOpenPointer(), arena.allocateFrom(path)));
    }
  }

  /** Drops the conflict stages of every path. */
  public void conflictCleanup() {
    Native.check(git2().git_index_conflict_cleanup(requireOpenPointer()));
  }

  private static IndexConflict conflict(MemorySegment ancestor, MemorySegment ours, MemorySegment theirs) {
    return new IndexConflict(side(ancestor), side(ours), side(theirs));
  }

  private static Optional<IndexEntry> side(MemorySegment entryOut) {
    return Optional.ofNullable(IndexEntry.fromNativeOrNull(Native.readPointer(entryOut)));
  }

  @Override
  String describeOpen() {
    return "index";
  }
}
