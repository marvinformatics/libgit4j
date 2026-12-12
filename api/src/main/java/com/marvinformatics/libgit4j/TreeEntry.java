package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;

/**
 * One entry of a {@link Tree}, as {@code git ls-tree} prints it ({@code git_tree_entry}, git2-rs
 * {@code TreeEntry}).
 *
 * @param name the file or directory name, without its parent path
 * @param id the blob, tree or, for a submodule, commit it names
 * @param type {@link ObjectType#BLOB}, {@link ObjectType#TREE} or, for a submodule, {@link
 *     ObjectType#COMMIT}
 * @param mode such as {@link FileMode#BLOB_EXECUTABLE} or {@link FileMode#LINK}
 */
public record TreeEntry(String name, Oid id, ObjectType type, FileMode mode) {

  static TreeEntry fromNative(MemorySegment entry) {
    return new TreeEntry(
        Native.readCStringOrNull(git2().git_tree_entry_name(entry)),
        Native.toOidOrNull(git2().git_tree_entry_id(entry)),
        ObjectType.fromLibgit2(git2().git_tree_entry_type(entry)),
        FileMode.fromLibgit2(git2().git_tree_entry_filemode(entry)));
  }
}
