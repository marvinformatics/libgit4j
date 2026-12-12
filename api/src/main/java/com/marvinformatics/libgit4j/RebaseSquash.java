package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import com.marvinformatics.libgit4j.internal.ffi.Git2Callbacks;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.function.Supplier;

/**
 * The {@code commit_create_cb} of a {@link Rebase}. libgit2 calls it for every commit the rebase
 * writes, with the previous commit as the only parent; while a squash is pending it writes the step
 * onto that commit's parents instead, with that commit's author and the squash message, so the
 * step folds into the previous commit as {@code git rebase -i} does.
 */
class RebaseSquash {

  private final Repository repository;
  private String message;
  private Throwable failure;

  RebaseSquash(Repository repository) {
    this.repository = repository;
  }

  MemorySegment upcall(Arena arena) {
    Git2Callbacks.git_commit_create_cb callback =
        (out, author, committer, encoding, original, tree, parentCount, parents, payload) ->
            create(out, committer, tree, parents);
    return git2().git_commit_create_cb$allocate(callback, arena);
  }

  Oid squashing(String message, Supplier<Oid> commit) {
    this.message = message;
    try {
      return commit.get();
    } catch (GitException e) {
      if (failure instanceof RuntimeException runtime) {
        throw runtime;
      }
      if (failure instanceof Error error) {
        throw error;
      }
      throw e;
    } finally {
      this.message = null;
      this.failure = null;
    }
  }

  private int create(MemorySegment out, MemorySegment committer, MemorySegment tree, MemorySegment parents) {
    if (message == null) {
      return ErrorCode.PASSTHROUGH.libgit2Value();
    }
    try {
      return createSquashed(out, committer, tree, parents);
    } catch (RuntimeException | Error e) {
      failure = e;
      return ErrorCode.USER.libgit2Value();
    }
  }

  int createSquashed(MemorySegment out, MemorySegment committer, MemorySegment tree, MemorySegment parents) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment previous = parents.reinterpret(ValueLayout.ADDRESS.byteSize()).get(ValueLayout.ADDRESS, 0);
      int count = git2().git_commit_parentcount(previous);
      MemorySegment grandparents = arena.allocate(ValueLayout.ADDRESS, Math.max(count, 1));
      MemorySegment slot = Native.allocateOutPointer(arena);
      try {
        for (int i = 0; i < count; i++) {
          int result = git2().git_commit_parent(slot, previous, i);
          if (result < 0) {
            return result;
          }
          grandparents.setAtIndex(ValueLayout.ADDRESS, i, Native.readPointer(slot));
        }
        return git2().git_commit_create(
            out,
            repository.requireOpenPointer(),
            MemorySegment.NULL,
            git2().git_commit_author(previous),
            committer,
            MemorySegment.NULL,
            arena.allocateFrom(message),
            tree,
            count,
            grandparents);
      } finally {
        for (int i = 0; i < count; i++) {
          MemorySegment parent = grandparents.getAtIndex(ValueLayout.ADDRESS, i);
          if (!parent.equals(MemorySegment.NULL)) {
            git2().git_commit_free(parent);
          }
        }
      }
    }
  }
}
