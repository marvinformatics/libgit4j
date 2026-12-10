package com.marvinformatics.libgit4j;

import static java.lang.foreign.ValueLayout.ADDRESS;

import com.marvinformatics.libgit4j.internal.ffi.Git2;
import com.marvinformatics.libgit4j.internal.ffi.Git2Loader;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

final class Native {

  private Native() {}

  static Git2 git2() {
    return Git2Loader.git2();
  }

  static int check(int result) {
    if (result < 0) {
      throw lastError(result);
    }
    return result;
  }

  static GitException lastError(int result) {
    MemorySegment error = git2().git_error_last();
    if (error.equals(MemorySegment.NULL)) {
      return new GitException(ErrorCode.fromValue(result), ErrorClass.NONE, "libgit2 error " + result, false);
    }
    error = error.reinterpret(git2().git_error$sizeof());
    return new GitException(
        ErrorCode.fromValue(result),
        ErrorClass.fromValue(git2().git_error$klass(error)),
        string(git2().git_error$message(error)),
        false);
  }

  static GitException cancelled() {
    return new GitException(
        ErrorCode.USER, ErrorClass.CALLBACK, "cancelled because the thread was interrupted", true);
  }

  static String string(MemorySegment cString) {
    return cString.equals(MemorySegment.NULL) ? null : cString.reinterpret(Long.MAX_VALUE).getString(0);
  }

  static MemorySegment out(Arena arena) {
    return arena.allocate(ADDRESS);
  }

  static MemorySegment pointer(MemorySegment out) {
    return out.get(ADDRESS, 0);
  }

  static Oid oid(MemorySegment gitOid) {
    return gitOid.equals(MemorySegment.NULL) ? null : Oid.fromString(string(git2().git_oid_tostr_s(gitOid)));
  }

  static MemorySegment gitOid(Arena arena, Oid oid) {
    MemorySegment out = git2().git_oid$allocate(arena);
    check(git2().git_oid_from_string(out, arena.allocateFrom(oid.toString()), oid.format().oidType()));
    return out;
  }
}
