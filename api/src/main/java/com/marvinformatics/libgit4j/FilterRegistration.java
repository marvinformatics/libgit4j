package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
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
  private static final int FIRST_OUTPUT_CAPACITY = 8192;
  private static final Set<FilterRegistration> REGISTERED = ConcurrentHashMap.newKeySet();
  private static final ThreadLocal<Failure> LAST_FAILURE = new ThreadLocal<>();

  private final String name;
  private final Filter filter;
  private final Arena arena;
  private boolean closed;

  private FilterRegistration(String name, Filter filter, Arena arena) {
    this.name = name;
    this.filter = filter;
    this.arena = arena;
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
      git2().git_filter$apply(nativeFilter, git2().git_filter_apply_fn$allocate(registration::apply, arena));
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

  private int apply(
      MemorySegment self, MemorySegment payload, MemorySegment to, MemorySegment from, MemorySegment source) {
    LAST_FAILURE.remove();
    boolean smudge = false;
    String path = null;
    try (Arena call = Arena.ofConfined()) {
      smudge = git2().git_filter_source_mode(source) == git2().GIT_FILTER_SMUDGE();
      path = Native.readCStringOrNull(git2().git_filter_source_path(source));
      FilterSource filterSource = FilterSource.fromNative(source);
      MemorySegment input = from.reinterpret(git2().git_buf$sizeof(), call, null);
      try (InputStream in =
              new NativeInputStream(git2().git_buf$ptr(input).reinterpret(git2().git_buf$size(input), call, null));
          GitBufOutputStream out = new GitBufOutputStream(to.reinterpret(git2().git_buf$sizeof(), call, null), call)) {
        if (smudge) {
          filter.smudge(filterSource, in, out);
        } else {
          filter.clean(filterSource, in, out);
        }
      }
      return 0;
    } catch (Throwable e) {
      reportFailure(smudge, path, e);
      return git2().GIT_EUSER();
    }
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

  private static void requireOpen(boolean closed) throws IOException {
    if (closed) {
      throw new IOException("stream closed");
    }
  }

  private static final class NativeInputStream extends InputStream {
    private final MemorySegment content;
    private long position;
    private volatile boolean closed;

    NativeInputStream(MemorySegment content) {
      this.content = content;
    }

    @Override
    public int read() throws IOException {
      requireOpen(closed);
      if (position >= content.byteSize()) {
        return -1;
      }
      int read = Byte.toUnsignedInt(content.get(JAVA_BYTE, position));
      position++;
      return read;
    }

    @Override
    public int read(byte[] bytes, int offset, int length) throws IOException {
      requireOpen(closed);
      Objects.checkFromIndexSize(offset, length, bytes.length);
      if (length == 0) {
        return 0;
      }
      long left = content.byteSize() - position;
      if (left <= 0) {
        return -1;
      }
      int count = (int) Math.min(length, left);
      MemorySegment.copy(content, JAVA_BYTE, position, bytes, offset, count);
      position += count;
      return count;
    }

    @Override
    public int available() throws IOException {
      requireOpen(closed);
      return (int) Math.min(Integer.MAX_VALUE, content.byteSize() - position);
    }

    @Override
    public void close() {
      closed = true;
    }
  }

  private static final class GitBufOutputStream extends OutputStream {
    private final MemorySegment buffer;
    private final Arena call;
    private long size;
    private volatile boolean closed;

    GitBufOutputStream(MemorySegment buffer, Arena call) {
      this.buffer = buffer;
      this.call = call;
    }

    @Override
    public void write(int b) throws IOException {
      write(new byte[] {(byte) b}, 0, 1);
    }

    @Override
    public void write(byte[] bytes, int offset, int length) throws IOException {
      requireOpen(closed);
      Objects.checkFromIndexSize(offset, length, bytes.length);
      MemorySegment content = reserve(size + length + 1);
      MemorySegment.copy(bytes, offset, content, JAVA_BYTE, size, length);
      size += length;
    }

    @Override
    public void close() {
      if (closed) {
        return;
      }
      closed = true;
      MemorySegment content = reserve(size + 1);
      content.set(JAVA_BYTE, size, (byte) 0);
      git2().git_buf$size(buffer, size);
    }

    private MemorySegment reserve(long capacity) {
      long reserved = git2().git_buf$reserved(buffer);
      if (capacity > reserved) {
        Native.check(git2().git_buf_grow(buffer, Math.max(capacity, Math.max(reserved * 2, FIRST_OUTPUT_CAPACITY))));
      }
      return git2().git_buf$ptr(buffer).reinterpret(git2().git_buf$reserved(buffer), call, null);
    }
  }
}
