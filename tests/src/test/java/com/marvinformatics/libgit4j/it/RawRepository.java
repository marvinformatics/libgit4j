package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.internal.ffi.git2_h.C_POINTER;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_CLONE_OPTIONS_VERSION;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_FETCH_OPTIONS_VERSION;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_REMOTE_DOWNLOAD_TAGS_NONE;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_REPOSITORY_INIT_MKPATH;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_REPOSITORY_INIT_OPTIONS_VERSION;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_clone;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_clone_options_init;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_error_last;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_fetch_options_init;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_object_free;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_object_id;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_oid_tostr_s;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_create;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_fetch;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_free;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_free;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_init_ext;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_init_options_init;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_is_shallow;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_oid_type;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_revparse_single;

import com.marvinformatics.libgit4j.Libgit2;
import com.marvinformatics.libgit4j.internal.ffi.git_clone_options;
import com.marvinformatics.libgit4j.internal.ffi.git_error;
import com.marvinformatics.libgit4j.internal.ffi.git_fetch_options;
import com.marvinformatics.libgit4j.internal.ffi.git_repository_init_options;
import com.marvinformatics.libgit4j.internal.ffi.git_strarray;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;

final class RawRepository implements AutoCloseable {

  private final MemorySegment handle;

  private RawRepository(MemorySegment handle) {
    this.handle = handle;
  }

  static RawRepository cloneFrom(String url, Path path) {
    Libgit2.init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment options = git_clone_options.allocate(arena);
      check(git_clone_options_init(options, GIT_CLONE_OPTIONS_VERSION()));
      MemorySegment out = arena.allocate(C_POINTER);
      check(git_clone(out, arena.allocateFrom(url), arena.allocateFrom(path.toString()), options));
      return new RawRepository(out.get(C_POINTER, 0));
    }
  }

  static RawRepository init(Path path, int oidType) {
    Libgit2.init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment options = git_repository_init_options.allocate(arena);
      check(git_repository_init_options_init(options, GIT_REPOSITORY_INIT_OPTIONS_VERSION()));
      git_repository_init_options.flags(options, GIT_REPOSITORY_INIT_MKPATH());
      git_repository_init_options.oid_type(options, oidType);
      MemorySegment out = arena.allocate(C_POINTER);
      check(git_repository_init_ext(out, arena.allocateFrom(path.toString()), options));
      return new RawRepository(out.get(C_POINTER, 0));
    }
  }

  void fetch(String url, int depth, String... refspecs) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment remoteOut = arena.allocate(C_POINTER);
      check(
          git_remote_create(
              remoteOut, handle, arena.allocateFrom("origin"), arena.allocateFrom(url)));
      MemorySegment remote = remoteOut.get(C_POINTER, 0);
      try {
        MemorySegment options = git_fetch_options.allocate(arena);
        check(git_fetch_options_init(options, GIT_FETCH_OPTIONS_VERSION()));
        git_fetch_options.depth(options, depth);
        git_fetch_options.download_tags(options, GIT_REMOTE_DOWNLOAD_TAGS_NONE());
        check(git_remote_fetch(remote, strarray(arena, refspecs), options, MemorySegment.NULL));
      } finally {
        git_remote_free(remote);
      }
    }
  }

  String revparse(String spec) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = arena.allocate(C_POINTER);
      check(git_revparse_single(out, handle, arena.allocateFrom(spec)));
      MemorySegment object = out.get(C_POINTER, 0);
      try {
        return git_oid_tostr_s(git_object_id(object)).reinterpret(Long.MAX_VALUE).getString(0);
      } finally {
        git_object_free(object);
      }
    }
  }

  int oidType() {
    return git_repository_oid_type(handle);
  }

  boolean isShallow() {
    return check(git_repository_is_shallow(handle)) == 1;
  }

  @Override
  public void close() {
    git_repository_free(handle);
  }

  private static MemorySegment strarray(Arena arena, String... values) {
    MemorySegment strings = arena.allocate(C_POINTER, values.length);
    for (int i = 0; i < values.length; i++) {
      strings.setAtIndex(C_POINTER, i, arena.allocateFrom(values[i]));
    }
    MemorySegment array = git_strarray.allocate(arena);
    git_strarray.strings(array, strings);
    git_strarray.count(array, values.length);
    return array;
  }

  static int check(int result) {
    if (result < 0) {
      MemorySegment error = git_error_last().reinterpret(git_error.sizeof());
      String message = git_error.message(error).reinterpret(Long.MAX_VALUE).getString(0);
      throw new LibgitError(result, git_error.klass(error), message);
    }
    return result;
  }

  static final class LibgitError extends RuntimeException {
    private final int code;
    private final int errorClass;

    LibgitError(int code, int errorClass, String message) {
      super("libgit2 error " + code + " (class " + errorClass + "): " + message);
      this.code = code;
      this.errorClass = errorClass;
    }

    int code() {
      return code;
    }

    int errorClass() {
      return errorClass;
    }
  }
}
