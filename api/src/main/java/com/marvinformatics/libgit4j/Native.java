package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.internal.ffi.git2_h.C_POINTER;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_error_last;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_oid_from_string;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_oid_tostr_s;

import com.marvinformatics.libgit4j.internal.ffi.git_error;
import com.marvinformatics.libgit4j.internal.ffi.git_oid;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

final class Native {

  private Native() {}

  static int check(int result) {
    if (result < 0) {
      throw lastError(result);
    }
    return result;
  }

  static GitException lastError(int result) {
    MemorySegment error = git_error_last();
    if (error.equals(MemorySegment.NULL)) {
      return new GitException(ErrorCode.fromValue(result), ErrorClass.NONE, "libgit2 error " + result, false);
    }
    error = error.reinterpret(git_error.sizeof());
    return new GitException(
        ErrorCode.fromValue(result),
        ErrorClass.fromValue(git_error.klass(error)),
        string(git_error.message(error)),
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
    return arena.allocate(C_POINTER);
  }

  static MemorySegment pointer(MemorySegment out) {
    return out.get(C_POINTER, 0);
  }

  static Oid oid(MemorySegment gitOid) {
    return gitOid.equals(MemorySegment.NULL) ? null : Oid.fromString(string(git_oid_tostr_s(gitOid)));
  }

  static MemorySegment gitOid(Arena arena, Oid oid) {
    MemorySegment out = git_oid.allocate(arena);
    check(git_oid_from_string(out, arena.allocateFrom(oid.toString()), oid.format().oidType()));
    return out;
  }
}
