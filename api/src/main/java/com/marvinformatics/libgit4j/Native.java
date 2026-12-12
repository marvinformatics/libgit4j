package com.marvinformatics.libgit4j;

import static java.lang.foreign.ValueLayout.ADDRESS;

import com.marvinformatics.libgit4j.internal.ffi.Git2;
import com.marvinformatics.libgit4j.internal.ffi.Git2Loader;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The helpers every class uses to call libgit2: the {@link Git2} bindings, the check that turns a
 * negative return value into a {@link GitException}, and conversions between C values and Java
 * values.
 */
final class Native {

  private static final int NO_ERROR_CLASS = 0;
  private static final Pattern UNOWNED_REPOSITORY_PATH =
      Pattern.compile("repository path '(.*)' is not owned by current user");
  private static final Pattern SAFE_FOR_SHELL = Pattern.compile("[A-Za-z0-9+,\\-./:=@_^]+");

  private static volatile Git2 ready;
  private static Git2 started;
  private static boolean startingExtensions;

  private Native() {}

  /**
   * The bindings, after libgit2 and the discovered {@link Extension}s have started in this process,
   * so no entry point can skip them.
   */
  static Git2 git2() {
    Git2 git2 = ready;
    return git2 != null ? git2 : initialize();
  }

  private static synchronized Git2 initialize() {
    if (started == null) {
      Git2 git2 = Git2Loader.git2();
      Libgit4j.start(git2);
      started = git2;
    }
    if (ready == null && !startingExtensions) {
      startingExtensions = true;
      try {
        Extensions.startDiscovered();
        ready = started;
      } finally {
        startingExtensions = false;
      }
    }
    return started;
  }

  static int check(int returnCode) {
    if (returnCode < 0) {
      throw lastError(returnCode);
    }
    return returnCode;
  }

  static GitException lastError(int errorCode) {
    Git2 git2 = Git2Loader.git2();
    MemorySegment lastErrorStruct = git2.git_error_last().reinterpret(git2.git_error$sizeof());
    int errorClass = git2.git_error$klass(lastErrorStruct);
    if (errorClass == NO_ERROR_CLASS) {
      return new GitException(
          ErrorCode.fromReturnCodeOrGeneric(errorCode), ErrorClass.NONE, "libgit2 error " + errorCode, false);
    }
    ErrorCode code = ErrorCode.fromReturnCodeOrGeneric(errorCode);
    String message = readCStringOrNull(git2.git_error$message(lastErrorStruct));
    Throwable filterFailure = FilterRegistration.takeFailureReportedAs(message);
    if (filterFailure != null) {
      return new GitException(code, ErrorClass.fromNativeCodeOrNone(errorClass), message, filterFailure);
    }
    return new GitException(
        code,
        ErrorClass.fromNativeCodeOrNone(errorClass),
        code == ErrorCode.OWNER ? withSafeDirectoryHint(message) : message,
        false);
  }

  static String withSafeDirectoryHint(String message) {
    Matcher path = UNOWNED_REPOSITORY_PATH.matcher(Objects.toString(message, ""));
    if (!path.find()) {
      return message;
    }
    return message
        + ". To add an exception for this directory, call: git config --global --add safe.directory "
        + quoteForShellLikeGit(path.group(1));
  }

  private static String quoteForShellLikeGit(String text) {
    if (SAFE_FOR_SHELL.matcher(text).matches()) {
      return text;
    }
    return "'" + text.replace("'", "'\\''").replace("!", "'\\!'") + "'";
  }

  static GitException newInterruptCancellationException() {
    return new GitException(
        ErrorCode.USER, ErrorClass.CALLBACK, "cancelled because the thread was interrupted", true);
  }

  static String readCStringOrNull(MemorySegment cString) {
    return cString.equals(MemorySegment.NULL) ? null : cString.reinterpret(Long.MAX_VALUE).getString(0);
  }

  static MemorySegment allocateOrNull(Arena arena, String text) {
    return text == null ? MemorySegment.NULL : arena.allocateFrom(text);
  }

  static String readAndDisposeGitBuf(MemorySegment gitBuf) {
    try {
      return readCStringOrNull(git2().git_buf$ptr(gitBuf));
    } finally {
      git2().git_buf_dispose(gitBuf);
    }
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

  static MemorySegment allocateGitStrarrayOrNull(Arena arena, List<String> elements) {
    if (elements.isEmpty()) {
      return MemorySegment.NULL;
    }
    MemorySegment gitStrarray = git2().git_strarray$allocate(arena);
    MemorySegment stringPointers = arena.allocate(ADDRESS, elements.size());
    for (int i = 0; i < elements.size(); i++) {
      stringPointers.setAtIndex(ADDRESS, i, arena.allocateFrom(elements.get(i)));
    }
    git2().git_strarray$strings(gitStrarray, stringPointers);
    git2().git_strarray$count(gitStrarray, elements.size());
    return gitStrarray;
  }

  static List<String> readAndDisposeGitStrarray(MemorySegment gitStrarray) {
    try {
      long count = git2().git_strarray$count(gitStrarray);
      MemorySegment strings = git2().git_strarray$strings(gitStrarray).reinterpret(count * ADDRESS.byteSize());
      List<String> elements = new ArrayList<>();
      for (long i = 0; i < count; i++) {
        elements.add(readCStringOrNull(strings.getAtIndex(ADDRESS, i)));
      }
      return List.copyOf(elements);
    } finally {
      git2().git_strarray_dispose(gitStrarray);
    }
  }

  static MemorySegment allocateNativeOid(Arena arena, Oid oid) {
    MemorySegment nativeOid = git2().git_oid$allocate(arena);
    check(
        git2().git_oid_from_string(
            nativeOid, arena.allocateFrom(oid.toString()), oid.objectFormat().toOidType()));
    return nativeOid;
  }
}
