package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Git configuration with dotted keys like {@code remote.origin.url} ({@code git_config}, git2-rs
 * {@code Config}). {@link Repository#config()} reads the repository, global and system files, writes
 * to {@code .git/config}, and is owned by the repository; its writes are visible to later operations,
 * including {@link Submodule#update}.
 */
public final class Config extends NativeHandle {

  Config(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_config_free(ptr));
  }

  /**
   * {@code git config --file <path>}; the caller must close the result.
   *
   * @throws GitException if the file cannot be read or parsed
   */
  public static Config open(Path path) {
    Libgit4j.init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_config_open_ondisk(out, arena.allocateFrom(path.toString())));
      return new Config(Native.readPointer(out), null);
    }
  }

  /**
   * {@code git config get <key>}; empty if the key is not set.
   *
   * @throws GitException {@link ErrorCode#INVALID_SPEC} if {@code key} is malformed
   */
  public Optional<String> get(String key) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buf = git2().git_buf$allocate(arena);
      int errorCode = git2().git_config_get_string_buf(buf, requireOpenPointer(), arena.allocateFrom(key));
      if (errorCode == ErrorCode.NOT_FOUND.libgit2Value()) {
        return Optional.empty();
      }
      Native.check(errorCode);
      try {
        return Optional.of(Native.readCStringOrNull(git2().git_buf$ptr(buf)));
      } finally {
        git2().git_buf_dispose(buf);
      }
    }
  }

  /**
   * {@code git config set <key> <value>}.
   *
   * @throws GitException {@link ErrorCode#INVALID_SPEC} if {@code key} is malformed
   */
  public void set(String key, String value) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_config_set_string(
              requireOpenPointer(), arena.allocateFrom(key), arena.allocateFrom(value)));
    }
  }
}
