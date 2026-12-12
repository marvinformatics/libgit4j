package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.ADDRESS;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * A {@link Filter} registered with libgit2 under a name ({@code git_filter_register}); {@link
 * #close()} unregisters it. The registration and its upcalls stay alive until then, even if this
 * object is no longer referenced. LibGit2Sharp {@code FilterRegistration}.
 */
public final class FilterRegistration implements AutoCloseable {

  private static final Pattern VALID_NAME = Pattern.compile("[^\\s=\\x00]+");
  private static final Set<FilterRegistration> REGISTERED = ConcurrentHashMap.newKeySet();
  private static final ThreadLocal<Failure> LAST_FAILURE = new ThreadLocal<>();

  private final String name;
  private final Filter filter;
  private final Arena arena;
  private final Map<Long, FilterStream> streams = new ConcurrentHashMap<>();
  final MemorySegment writeUpcall;
  final MemorySegment closeUpcall;
  private final MemorySegment freeUpcall;
  private boolean closed;

  private FilterRegistration(String name, Filter filter, Arena arena) {
    this.name = name;
    this.filter = filter;
    this.arena = arena;
    this.writeUpcall = git2().git_writestream$write$allocate(this::write, arena);
    this.closeUpcall = git2().git_writestream$close$allocate(this::closeStream, arena);
    this.freeUpcall = git2().git_writestream$free$allocate(this::free, arena);
  }

  static FilterRegistration register(String name, Filter filter) {
    Objects.requireNonNull(filter, "filter");
    if (name == null || !VALID_NAME.matcher(name).matches()) {
      throw new IllegalArgumentException(
          "A filter name is the value of a filter attribute, so it cannot be empty or hold spaces or '=': " + name);
    }
    Arena arena = Arena.ofShared();
    try {
      FilterRegistration registration = new FilterRegistration(name, filter, arena);
      MemorySegment nativeFilter = git2().git_filter$allocate(arena);
      Native.check(git2().git_filter_init(nativeFilter, git2().GIT_FILTER_VERSION()));
      git2().git_filter$attributes(nativeFilter, arena.allocateFrom("filter=" + name));
      git2().git_filter$stream(nativeFilter, git2().git_filter_stream_fn$allocate(registration::stream, arena));
      Native.check(
          git2().git_filter_register(arena.allocateFrom(name), nativeFilter, git2().GIT_FILTER_DRIVER_PRIORITY()));
      REGISTERED.add(registration);
      return registration;
    } catch (RuntimeException e) {
      arena.close();
      throw e;
    }
  }

  /** The name, the value of the {@code filter} attribute this filter runs for. */
  public String name() {
    return name;
  }

  /**
   * Unregisters the filter ({@code git_filter_unregister}) and frees its upcalls. As in libgit2,
   * call it only when no checkout, add or other operation that may run the filter is running. Calling
   * it again has no effect.
   */
  @Override
  public synchronized void close() {
    if (closed) {
      return;
    }
    try (Arena names = Arena.ofConfined()) {
      Native.check(git2().git_filter_unregister(names.allocateFrom(name)));
    }
    closed = true;
    REGISTERED.remove(this);
    arena.close();
  }

  @Override
  public String toString() {
    return "FilterRegistration " + name + (closed ? " (closed)" : "");
  }

  static Throwable takeFailureReportedAs(String message) {
    Failure failure = LAST_FAILURE.get();
    LAST_FAILURE.remove();
    return failure != null && failure.message().equals(message) ? failure.cause() : null;
  }

  private int stream(
      MemorySegment out, MemorySegment self, MemorySegment payload, MemorySegment source, MemorySegment next) {
    LAST_FAILURE.remove();
    boolean smudge = false;
    String path = null;
    FilterStream stream = null;
    try {
      smudge = git2().git_filter_source_mode(source) == git2().GIT_FILTER_SMUDGE();
      path = Native.readCStringOrNull(git2().git_filter_source_path(source));
      stream =
          FilterStream.open(filter, FilterSource.fromNative(source), smudge, next, writeUpcall, closeUpcall, freeUpcall);
      streams.put(stream.address(), stream);
      out.reinterpret(ADDRESS.byteSize()).set(ADDRESS, 0, stream.nativeStream());
      return 0;
    } catch (Throwable e) {
      if (stream != null) {
        try {
          streams.remove(stream.address());
          stream.free();
        } catch (Throwable escapingWouldKillTheJvm) {
        }
      }
      reportFailure(smudge, path, e);
      return git2().GIT_EUSER();
    }
  }

  private int write(MemorySegment self, MemorySegment buffer, long length) {
    FilterStream stream = streams.get(self.address());
    if (stream == null) {
      return unknownStream("write");
    }
    int result = stream.write(buffer.reinterpret(length));
    if (result < 0) {
      stream.writeFailure().ifPresent(failure -> reportFailure(stream, failure));
    }
    return result;
  }

  private int closeStream(MemorySegment self) {
    FilterStream stream = streams.get(self.address());
    if (stream != null && stream.writeFailure().isPresent()) {
      return git2().GIT_EUSER();
    }
    LAST_FAILURE.remove();
    if (stream == null) {
      return unknownStream("close");
    }
    try {
      return stream.filterThenCloseNextEvenOnFailure();
    } catch (Throwable e) {
      if (stream.nextFailure() < 0) {
        return stream.nextFailure();
      }
      reportFailure(stream, e);
      return git2().GIT_EUSER();
    }
  }

  private void free(MemorySegment self) {
    try {
      FilterStream stream = streams.remove(self.address());
      if (stream != null) {
        stream.free();
      }
    } catch (Throwable escapingWouldKillTheJvm) {
    }
  }

  private int unknownStream(String call) {
    try (Arena messages = Arena.ofConfined()) {
      git2()
          .git_error_set_str(
              git2().GIT_ERROR_FILTER(),
              messages.allocateFrom("filter " + name + " got a " + call + " for a stream it never opened"));
    } catch (Throwable settingTheMessageFailed) {
    }
    return git2().GIT_ERROR();
  }

  private void reportFailure(FilterStream stream, Throwable failure) {
    reportFailure(stream.smudge(), stream.source().path(), failure);
  }

  private void reportFailure(boolean smudge, String path, Throwable failure) {
    try {
      String message =
          "filter " + name + " failed to " + (smudge ? "smudge " : "clean ") + path + ": " + describe(failure);
      try (Arena messages = Arena.ofConfined()) {
        git2().git_error_set_str(git2().GIT_ERROR_FILTER(), messages.allocateFrom(message));
      }
      LAST_FAILURE.set(new Failure(message, failure));
    } catch (Throwable reportingFailed) {
      LAST_FAILURE.remove();
    }
  }

  private static String describe(Throwable failure) {
    try {
      String message = failure.getMessage();
      if (message != null) {
        return message;
      }
    } catch (RuntimeException | Error getMessageFailedSoUseTheClassName) {
    }
    return failure.getClass().getName();
  }

  private record Failure(String message, Throwable cause) {}
}
