package com.marvinformatics.libgit4j;

import static java.lang.foreign.ValueLayout.ADDRESS;

import com.marvinformatics.libgit4j.internal.ffi.Git2;
import com.marvinformatics.libgit4j.internal.ffi.Git2Loader;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * The helpers every class uses to call libgit2: the {@link Git2} bindings, the check that turns a
 * negative return value into a {@link GitException}, and conversions between C values and Java
 * values.
 */
final class Libgit2Calls {

  private Libgit2Calls() {}

  static Git2 git2() {
    return Git2Loader.git2();
  }

  static int throwIfError(int returnCode) {
    if (returnCode < 0) {
      throw newGitExceptionFromLastError(returnCode);
    }
    return returnCode;
  }

  static GitException newGitExceptionFromLastError(int errorCode) {
    MemorySegment lastErrorStruct = git2().git_error_last();
    if (lastErrorStruct.equals(MemorySegment.NULL)) {
      return new GitException(
          ErrorCode.fromReturnCodeOrGeneric(errorCode), ErrorClass.NONE, "libgit2 error " + errorCode, false);
    }
    lastErrorStruct = lastErrorStruct.reinterpret(git2().git_error$sizeof());
    return new GitException(
        ErrorCode.fromReturnCodeOrGeneric(errorCode),
        ErrorClass.fromNativeCodeOrNone(git2().git_error$klass(lastErrorStruct)),
        readCStringOrNull(git2().git_error$message(lastErrorStruct)),
        false);
  }

  static GitException newInterruptCancellationException() {
    return new GitException(
        ErrorCode.USER, ErrorClass.CALLBACK, "cancelled because the thread was interrupted", true);
  }

  static String readCStringOrNull(MemorySegment cString) {
    return cString.equals(MemorySegment.NULL) ? null : cString.reinterpret(Long.MAX_VALUE).getString(0);
  }

  static MemorySegment allocateOutPointer(Arena arena) {
    return arena.allocate(ADDRESS);
  }

  static MemorySegment readPointer(MemorySegment pointerSlot) {
    return pointerSlot.get(ADDRESS, 0);
  }

  static Oid toOidOrNull(MemorySegment nativeOid) {
    return nativeOid.equals(MemorySegment.NULL)
        ? null
        : Oid.fromString(readCStringOrNull(git2().git_oid_tostr_s(nativeOid)));
  }

  static MemorySegment allocateNativeOid(Arena arena, Oid oid) {
    MemorySegment nativeOid = git2().git_oid$allocate(arena);
    throwIfError(
        git2().git_oid_from_string(
            nativeOid, arena.allocateFrom(oid.toString()), oid.objectFormat().toOidType()));
    return nativeOid;
  }
}
