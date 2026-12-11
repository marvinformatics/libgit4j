package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;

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

  @Override
  String describeOpen() {
    return "index";
  }
}
