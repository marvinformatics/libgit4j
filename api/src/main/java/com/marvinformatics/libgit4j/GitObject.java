package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Locale;

/**
 * A commit, tree, blob or tag, owned by its repository ({@code git_object}, git2-rs {@code
 * Object}).
 */
public final class GitObject extends NativeHandle {

  GitObject(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_object_free(ptr));
  }

  public Oid id() {
    return Native.toOidOrNull(git2().git_object_id(requireOpenPointer()));
  }

  /**
   * {@code git rev-parse --short <id>}: the shortest prefix, at least {@code core.abbrev} characters
   * (7 by default), that names only this object in the repository.
   */
  public String shortId() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      try {
        Native.check(git2().git_object_short_id(buffer, requireOpenPointer()));
        return Native.readCStringOrNull(git2().git_buf$ptr(buffer));
      } finally {
        git2().git_buf_dispose(buffer);
      }
    }
  }

  public ObjectType type() {
    return ObjectType.fromLibgit2(git2().git_object_type(requireOpenPointer()));
  }

  /**
   * {@code git rev-parse <object>^{commit}}, as a new handle owned by the same repository.
   *
   * @throws GitException {@link ErrorCode#INVALID_SPEC} if this object is a tree or blob, {@link
   *     ErrorCode#PEEL} if it is a tag of one
   */
  public Commit peelToCommit() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_object_peel(out, requireOpenPointer(), ObjectType.COMMIT.libgit2Value()));
      return new Commit(Native.readPointer(out), owner());
    }
  }

  /**
   * {@code git rev-parse <object>^{tree}}: a commit's root tree, or the tree a tag points at, as a new
   * handle owned by the same repository.
   *
   * @throws GitException {@link ErrorCode#INVALID_SPEC} if this object is a blob, {@link
   *     ErrorCode#PEEL} if it is a tag of one
   */
  public Tree peelToTree() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_object_peel(out, requireOpenPointer(), ObjectType.TREE.libgit2Value()));
      return new Tree(Native.readPointer(out), owner());
    }
  }

  /**
   * {@code git rev-parse <object>^{blob}}: this blob, or the blob a tag points at, as a new handle
   * owned by the same repository. {@code repository.revParse("HEAD:path").peelToBlob()} reads a file
   * at a commit.
   *
   * @throws GitException {@link ErrorCode#INVALID_SPEC} if this object is a commit or tree, {@link
   *     ErrorCode#PEEL} if it is a tag of one
   */
  public Blob peelToBlob() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_object_peel(out, requireOpenPointer(), ObjectType.BLOB.libgit2Value()));
      return new Blob(Native.readPointer(out), owner());
    }
  }

  @Override
  String describeOpen() {
    return type().name().toLowerCase(Locale.ROOT) + " " + id();
  }
}
