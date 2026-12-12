package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Optional;

/**
 * An annotated tag object read from a repository, owned by it ({@code git_tag}, git2-rs {@code
 * Tag}). A lightweight tag has no object; it is only a {@link Reference}.
 */
public final class Tag extends NativeHandle {

  Tag(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_tag_free(ptr));
  }

  /**
   * {@code git check-ref-format refs/tags/<name>}: whether {@code name} is a valid tag name, such as
   * {@code v1.0} but not {@code a..b} or one starting with {@code -}.
   */
  public static boolean nameIsValid(String name) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment valid = arena.allocate(JAVA_INT);
      Native.check(git2().git_tag_name_is_valid(valid, arena.allocateFrom(name)));
      return valid.get(JAVA_INT, 0) != 0;
    }
  }

  /** The id of the tag object itself. */
  public Oid id() {
    return Native.toOidOrNull(git2().git_tag_id(requireOpenPointer()));
  }

  /** The name it was created with, such as {@code v1.0}. */
  public String name() {
    return Native.readCStringOrNull(git2().git_tag_name(requireOpenPointer()));
  }

  /** {@code git tag -l --format=%(contents)}; empty if the tag has no message. */
  public Optional<String> message() {
    return Optional.ofNullable(Native.readCStringOrNull(git2().git_tag_message(requireOpenPointer())));
  }

  /** {@code git tag -l --format='%(taggername) %(taggeremail) %(taggerdate)'}; empty for a tag without one. */
  public Optional<Signature> tagger() {
    MemorySegment tagger = git2().git_tag_tagger(requireOpenPointer());
    return tagger.equals(MemorySegment.NULL) ? Optional.empty() : Optional.of(Signature.fromNative(tagger));
  }

  /** The id of the object it tags, usually a commit. */
  public Oid targetId() {
    return Native.toOidOrNull(git2().git_tag_target_id(requireOpenPointer()));
  }

  /** The type of the object it tags. */
  public ObjectType targetType() {
    return ObjectType.fromLibgit2(git2().git_tag_target_type(requireOpenPointer()));
  }

  /** The object it tags, as a new handle. */
  public GitObject target() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_tag_target(out, requireOpenPointer()));
      return new GitObject(Native.readPointer(out), owner());
    }
  }

  /** {@code git rev-parse <tag>^{}}: follows tags of tags to the first object that is not a tag. */
  public GitObject peel() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_tag_peel(out, requireOpenPointer()));
      return new GitObject(Native.readPointer(out), owner());
    }
  }

  @Override
  String describeOpen() {
    return "tag " + name();
  }
}
