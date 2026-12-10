package com.marvinformatics.libgit4j;

import com.marvinformatics.libgit4j.internal.ffi.Git2;
import com.marvinformatics.libgit4j.internal.ffi.Git2Loader;
import java.lang.foreign.MemorySegment;

/** Checks libgit2 return codes and turns failures into {@link GitException}s. */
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
    Git2 git2 = git2();
    MemorySegment error = git2.git_error_last();
    if (error.equals(MemorySegment.NULL)) {
      return new GitException(result, 0, "libgit2 error " + result);
    }
    error = error.reinterpret(git2.git_error$sizeof());
    MemorySegment message = git2.git_error$message(error);
    return new GitException(
        result,
        git2.git_error$klass(error),
        message.equals(MemorySegment.NULL)
            ? "libgit2 error " + result
            : message.reinterpret(Long.MAX_VALUE).getString(0));
  }
}
