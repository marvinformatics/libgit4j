package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** A commit read from a repository, owned by it ({@code git_commit}, git2-rs {@code Commit}). */
public final class Commit extends NativeHandle {

  Commit(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_object_free(ptr));
  }

  public Oid id() {
    return Native.toOidOrNull(git2().git_commit_id(requireOpenPointer()));
  }

  public String message() {
    return Native.readCStringOrNull(git2().git_commit_message(requireOpenPointer()));
  }

  /** {@code git log -1 --format=%s}: the first paragraph on one line. */
  public String summary() {
    return Native.readCStringOrNull(git2().git_commit_summary(requireOpenPointer()));
  }

  /**
   * {@code git log -1 --format=%b}: the message after the summary paragraph, trimmed; empty when there
   * is none.
   */
  public Optional<String> body() {
    return Optional.ofNullable(Native.readCStringOrNull(git2().git_commit_body(requireOpenPointer())));
  }

  /**
   * The message exactly as stored, without the leading blank lines {@link #message()} drops. Like
   * {@link #message()}, {@link #summary()} and {@link #body()}, it decodes the bytes as UTF-8
   * whatever {@link #messageEncoding()} says, so other encodings' non-ASCII bytes become U+FFFD.
   */
  public String messageRaw() {
    return Native.readCStringOrNull(git2().git_commit_message_raw(requireOpenPointer()));
  }

  /** The {@code encoding} header, such as {@code ISO-8859-1}; empty for UTF-8, git's default. */
  public Optional<String> messageEncoding() {
    return Optional.ofNullable(Native.readCStringOrNull(git2().git_commit_message_encoding(requireOpenPointer())));
  }

  /**
   * {@code git cat-file commit <id>} up to the blank line before the message: the {@code tree},
   * {@code parent}, {@code author} and {@code committer} lines and any others, each ending with
   * {@code \n}.
   */
  public String rawHeader() {
    return Native.readCStringOrNull(git2().git_commit_raw_header(requireOpenPointer()));
  }

  /**
   * One header's value, such as {@code encoding} or {@code gpgsig}, continuation lines joined with
   * {@code \n}; empty when the commit has no such header.
   */
  public Optional<String> headerField(String field) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      try {
        int result = git2().git_commit_header_field(buffer, requireOpenPointer(), arena.allocateFrom(field));
        if (result == ErrorCode.NOT_FOUND.libgit2Value()) {
          return Optional.empty();
        }
        Native.check(result);
        return Optional.of(Native.readCStringOrNull(git2().git_buf$ptr(buffer)));
      } finally {
        git2().git_buf_dispose(buffer);
      }
    }
  }

  /**
   * {@code <commit>^<n+1>}: parent {@code index}, counted from 0, as a new handle owned by the same
   * repository.
   *
   * @throws IndexOutOfBoundsException if the commit has no such parent
   */
  public Commit parent(int index) {
    Objects.checkIndex(index, git2().git_commit_parentcount(requireOpenPointer()));
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_commit_parent(out, requireOpenPointer(), index));
      return new Commit(Native.readPointer(out), owner());
    }
  }

  /**
   * {@code <commit>~<n>}: the ancestor {@code n} first parents back, this commit for {@code 0}, as a
   * new handle owned by the same repository.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the history is shorter
   */
  public Commit nthGenAncestor(int n) {
    if (n < 0) {
      throw new IllegalArgumentException("n must not be negative: " + n);
    }
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_commit_nth_gen_ancestor(out, requireOpenPointer(), n));
      return new Commit(Native.readPointer(out), owner());
    }
  }

  /** {@code git log -1 --format='%an <%ae> %ad'}. */
  public Signature author() {
    return Signature.fromNative(git2().git_commit_author(requireOpenPointer()));
  }

  /** {@code git log -1 --format='%cn <%ce> %cd'}. */
  public Signature committer() {
    return Signature.fromNative(git2().git_commit_committer(requireOpenPointer()));
  }

  /** {@code git log -1 --format=%P}: the parents in order, empty for a root commit. */
  public List<Oid> parentIds() {
    int count = git2().git_commit_parentcount(requireOpenPointer());
    List<Oid> parents = new ArrayList<>(count);
    for (int i = 0; i < count; i++) {
      parents.add(Native.toOidOrNull(git2().git_commit_parent_id(requireOpenPointer(), i)));
    }
    return List.copyOf(parents);
  }

  /** {@code git log -1 --format=%T}. */
  public Oid treeId() {
    return Native.toOidOrNull(git2().git_commit_tree_id(requireOpenPointer()));
  }

  /** {@code git ls-tree <commit>}: the commit's root tree, as a new handle owned by the same repository. */
  public Tree tree() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_commit_tree(out, requireOpenPointer()));
      return new Tree(Native.readPointer(out), owner());
    }
  }

  @Override
  String describeOpen() {
    return "commit " + id();
  }
}
