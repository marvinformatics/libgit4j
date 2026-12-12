package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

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
   * A config value read as git reads a boolean: {@code true}, {@code yes}, {@code on} or a non-zero
   * number, and {@code false}, {@code no}, {@code off}, {@code 0} or empty, in any case.
   *
   * @throws GitException if {@code value} is not a boolean
   */
  static boolean parseBool(String value) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment parsed = arena.allocate(ValueLayout.JAVA_INT);
      Native.check(git2().git_config_parse_bool(parsed, arena.allocateFrom(value)));
      return parsed.get(ValueLayout.JAVA_INT, 0) != 0;
    }
  }

  /**
   * {@code git config get --type=int <key>}, so a {@code k}, {@code m} or {@code g} suffix scales the
   * value; empty if the key is not set.
   *
   * @throws GitException {@link ErrorCode#INVALID_SPEC} if {@code key} is malformed, or a {@link
   *     GitException} if the value is not an integer
   */
  public OptionalLong getLong(String key) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment value = arena.allocate(ValueLayout.JAVA_LONG);
      int errorCode = git2().git_config_get_int64(value, requireOpenPointer(), arena.allocateFrom(key));
      if (errorCode == ErrorCode.NOT_FOUND.libgit2Value()) {
        return OptionalLong.empty();
      }
      Native.check(errorCode);
      return OptionalLong.of(value.get(ValueLayout.JAVA_LONG, 0));
    }
  }

  private record Entry(String name, String value) {}

  private interface IteratorFactory {
    int create(MemorySegment out, Arena arena);
  }

  private List<Entry> entries(IteratorFactory factory) {
    List<Entry> entries = new ArrayList<>();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(factory.create(out, arena));
      MemorySegment iterator = Native.readPointer(out);
      try {
        MemorySegment entry = Native.allocateOutPointer(arena);
        int next;
        while ((next = git2().git_config_next(entry, iterator)) == 0) {
          MemorySegment fields = Native.readPointer(entry).reinterpret(git2().git_config_entry$sizeof());
          entries.add(
              new Entry(
                  Native.readCStringOrNull(git2().git_config_entry$name(fields)),
                  Native.readCStringOrNull(git2().git_config_entry$value(fields))));
        }
        if (next != git2().GIT_ITEROVER()) {
          Native.check(next);
        }
      } finally {
        git2().git_config_iterator_free(iterator);
      }
    }
    return entries;
  }

  List<String> valuesOfKeysMatching(String regexp) {
    return entries(
            (out, arena) ->
                git2().git_config_iterator_glob_new(out, requireOpenPointer(), arena.allocateFrom(regexp)))
        .stream()
        .map(Entry::value)
        .toList();
  }

  Map<String, Integer> entryCountsOfSubsection(String section, String subsection) {
    String prefix = section + "." + subsection + ".";
    Map<String, Integer> counts = new LinkedHashMap<>();
    for (Entry entry : entries((out, arena) -> git2().git_config_iterator_new(out, requireOpenPointer()))) {
      if (entry.name().startsWith(prefix) && entry.name().indexOf('.', prefix.length()) < 0) {
        counts.merge(entry.name(), 1, Integer::sum);
      }
    }
    return counts;
  }

  boolean hasEntryWithoutValue(String key) {
    return entries(
            (out, arena) ->
                git2().git_config_multivar_iterator_new(
                    out, requireOpenPointer(), arena.allocateFrom(key), MemorySegment.NULL))
        .stream()
        .anyMatch(entry -> entry.value() == null);
  }

  /**
   * {@code git config unset <key>}.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the key is not set, {@link
   *     ErrorCode#INVALID_SPEC} if it is malformed; {@link ErrorClass#CONFIG} if it has several values,
   *     which {@link #removeMultivar} removes
   */
  public void remove(String key) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_config_delete_entry(requireOpenPointer(), arena.allocateFrom(key)));
    }
  }

  /**
   * {@code git config unset --all --value=<regexp> <key>}: removes every value of the key that the
   * regular expression matches, {@code ".*"} removing them all.
   *
   * A regular expression that matches no value removes nothing.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the key is not set, {@link
   *     ErrorCode#INVALID_SPEC} if the key is malformed; {@link ErrorCode#NOT_SUPPORTED} if one of its
   *     entries has no value, such as a bare {@code active} line, which libgit2 cannot match a regular
   *     expression against: {@link #remove} removes a key that has only that entry
   */
  public void removeMultivar(String key, String regexp) {
    if (hasEntryWithoutValue(key)) {
      throw new GitException(
          ErrorCode.NOT_SUPPORTED,
          ErrorClass.CONFIG,
          "'" + key + "' has an entry without a value, which libgit2 cannot match '" + regexp + "' against",
          false);
    }
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_config_delete_multivar(
              requireOpenPointer(), arena.allocateFrom(key), arena.allocateFrom(regexp)));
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
