package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Git configuration, read and written with dotted keys like {@code git config}: {@code
 * remote.origin.url}, {@code submodule.lib.url}.
 *
 * <p>A repository's config ({@link Repository#config()}) reads the repository, global and system
 * files and writes to the repository's {@code .git/config}. Writes are visible to later operations
 * on the same repository, including {@link Submodule#update}, without reopening anything.
 *
 * <p>A repository's config is owned by the repository: {@link Repository#close()} frees it if
 * {@link #close()} was not called first. Corresponds to libgit2's {@code git_config} and git2-rs
 * {@code Config}.
 */
public final class Config extends NativeHandle {

  Config(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_config_free(ptr));
  }

  /**
   * Opens a single config file, like {@code git config --file <path>}. The caller owns the result and
   * must close it.
   *
   * @param path the config file
   * @return the config, which the caller must close
   * @throws GitException if the file cannot be read or parsed
   */
  public static Config open(Path path) {
    Libgit4j.init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Libgit2Calls.allocateOutPointer(arena);
      Libgit2Calls.throwIfError(git2().git_config_open_ondisk(out, arena.allocateFrom(path.toString())));
      return new Config(Libgit2Calls.readPointer(out), null);
    }
  }

  /**
   * Returns the value of {@code key}, like {@code git config get <key>}.
   *
   * @param key the dotted key, such as {@code remote.origin.url}
   * @return the value; empty if the key is not set
   * @throws GitException {@link ErrorCode#INVALID_SPEC} if {@code key} is malformed
   */
  public Optional<String> get(String key) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buf = git2().git_buf$allocate(arena);
      int errorCode = git2().git_config_get_string_buf(buf, requireOpenPointer(), arena.allocateFrom(key));
      if (errorCode == ErrorCode.NOT_FOUND.libgit2Value()) {
        return Optional.empty();
      }
      Libgit2Calls.throwIfError(errorCode);
      try {
        return Optional.of(Libgit2Calls.readCStringOrNull(git2().git_buf$ptr(buf)));
      } finally {
        git2().git_buf_dispose(buf);
      }
    }
  }

  /**
   * Sets {@code key} to {@code value}, like {@code git config set <key> <value>}.
   *
   * @param key the dotted key, such as {@code submodule.lib.url}
   * @param value the value
   * @throws GitException {@link ErrorCode#INVALID_SPEC} if {@code key} is malformed
   */
  public void set(String key, String value) {
    try (Arena arena = Arena.ofConfined()) {
      Libgit2Calls.throwIfError(
          git2().git_config_set_string(
              requireOpenPointer(), arena.allocateFrom(key), arena.allocateFrom(value)));
    }
  }
}
