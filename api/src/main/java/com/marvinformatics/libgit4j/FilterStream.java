package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;

import com.marvinformatics.libgit4j.internal.ffi.Git2;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * One file going through a {@link Filter} as libgit2's {@code git_writestream}: libgit2 writes the
 * input, held in memory up to {@value #IN_MEMORY_LIMIT} bytes and in a temporary file beyond, and on
 * close the filter runs, its output going to the {@code next} stream in chunks of {@value #CHUNK}
 * bytes.
 */
final class FilterStream {

  static final int IN_MEMORY_LIMIT = 1024 * 1024;
  static final int CHUNK = 64 * 1024;
  static final String TEMPORARY_FILE_PREFIX = "libgit4j-filter-" + ProcessHandle.current().pid() + "-";
  private static final Path TEMPORARY_DIRECTORY = Path.of(System.getProperty("java.io.tmpdir"));

  private final Filter filter;
  private final FilterSource source;
  private final boolean smudge;
  private final MemorySegment next;
  private final Arena arena;
  private final MemorySegment nativeStream;
  private final Thread owner = Thread.currentThread();
  private final SpillingBuffer input;
  private Throwable writeFailure;
  private int nextFailure;
  private boolean nextClosed;

  private FilterStream(
      Filter filter,
      FilterSource source,
      boolean smudge,
      MemorySegment next,
      Arena arena,
      MemorySegment nativeStream,
      Path spillDirectory) {
    this.filter = filter;
    this.source = source;
    this.smudge = smudge;
    this.next = next.reinterpret(git2().git_writestream$sizeof());
    this.arena = arena;
    this.nativeStream = nativeStream;
    this.input = new SpillingBuffer(spillDirectory);
  }

  static FilterStream open(
      Filter filter,
      FilterSource source,
      boolean smudge,
      MemorySegment next,
      MemorySegment writeUpcall,
      MemorySegment closeUpcall,
      MemorySegment freeUpcall) {
    return open(filter, source, smudge, next, writeUpcall, closeUpcall, freeUpcall, TEMPORARY_DIRECTORY);
  }

  static FilterStream open(
      Filter filter,
      FilterSource source,
      boolean smudge,
      MemorySegment next,
      MemorySegment writeUpcall,
      MemorySegment closeUpcall,
      MemorySegment freeUpcall,
      Path spillDirectory) {
    Arena arena = Arena.ofConfined();
    try {
      MemorySegment nativeStream = git2().git_writestream$allocate(arena);
      git2().git_writestream$write(nativeStream, writeUpcall);
      git2().git_writestream$close(nativeStream, closeUpcall);
      git2().git_writestream$free(nativeStream, freeUpcall);
      return new FilterStream(filter, source, smudge, next, arena, nativeStream, spillDirectory);
    } catch (RuntimeException | Error e) {
      arena.close();
      throw e;
    }
  }

  MemorySegment nativeStream() {
    return nativeStream;
  }

  long address() {
    return nativeStream.address();
  }

  FilterSource source() {
    return source;
  }

  boolean smudge() {
    return smudge;
  }

  int nextFailure() {
    return nextFailure;
  }

  int write(MemorySegment chunk) {
    try {
      input.append(chunk);
      return 0;
    } catch (IOException | RuntimeException | Error e) {
      writeFailure = e;
      closeNextKeepingTheError();
      return git2().GIT_EUSER();
    }
  }

  Optional<Throwable> writeFailure() {
    return Optional.ofNullable(writeFailure);
  }

  int filterThenCloseNextEvenOnFailure() throws IOException {
    if (writeFailure != null) {
      return git2().GIT_EUSER();
    }
    NextStreamOutputStream out = new NextStreamOutputStream();
    try (InputStream in = new OwnedInputStream(input.read())) {
      if (smudge) {
        filter.smudge(source, in, out);
      } else {
        filter.clean(source, in, out);
      }
      if (nextFailure == 0) {
        out.close();
      }
    } catch (IOException | RuntimeException | Error e) {
      closeNextKeepingTheError();
      throw e;
    } finally {
      out.abandon();
    }
    if (nextFailure < 0) {
      closeNextKeepingTheError();
      return nextFailure;
    }
    return closeNext();
  }

  void closeNextKeepingTheError() {
    Optional<LastError> first = LastError.read();
    try {
      closeNext();
    } catch (RuntimeException | Error stillFailingWithTheFirstError) {
    }
    first.ifPresent(LastError::restore);
  }

  private int closeNext() {
    if (nextClosed) {
      return 0;
    }
    nextClosed = true;
    return git2().git_writestream$close$invoke(git2().git_writestream$close(next), next);
  }

  void free() {
    try {
      input.delete();
    } catch (IOException | RuntimeException leftForTheTemporaryDirectoryCleanup) {
    }
    arena.close();
  }

  private record LastError(int errorClass, String message) {

    static Optional<LastError> read() {
      try {
        Git2 git2 = git2();
        MemorySegment last = git2.git_error_last().reinterpret(git2.git_error$sizeof());
        int errorClass = git2.git_error$klass(last);
        String message = Native.readCStringOrNull(git2.git_error$message(last));
        return errorClass != 0 && message != null ? Optional.of(new LastError(errorClass, message)) : Optional.empty();
      } catch (RuntimeException | Error unreadable) {
        return Optional.empty();
      }
    }

    void restore() {
      try (Arena messages = Arena.ofConfined()) {
        git2().git_error_set_str(errorClass, messages.allocateFrom(message));
      } catch (RuntimeException | Error stillFailingWithTheFirstError) {
      }
    }
  }

  private void requireOwnerAndOpen(boolean closed) throws IOException {
    if (Thread.currentThread() != owner) {
      throw new WrongThreadException("a filter's streams work only on the thread that called the filter");
    }
    if (closed) {
      throw new IOException("stream closed");
    }
  }

  private final class OwnedInputStream extends InputStream {
    private final InputStream content;
    private boolean closed;

    OwnedInputStream(InputStream content) {
      this.content = content;
    }

    @Override
    public int read() throws IOException {
      requireOwnerAndOpen(closed);
      return content.read();
    }

    @Override
    public int read(byte[] bytes, int offset, int length) throws IOException {
      requireOwnerAndOpen(closed);
      return content.read(bytes, offset, length);
    }

    @Override
    public long skip(long count) throws IOException {
      requireOwnerAndOpen(closed);
      return content.skip(count);
    }

    @Override
    public int available() throws IOException {
      requireOwnerAndOpen(closed);
      return content.available();
    }

    @Override
    public void close() throws IOException {
      closed = true;
      content.close();
    }
  }

  private final class NextStreamOutputStream extends OutputStream {
    private final MemorySegment chunk = arena.allocate(CHUNK);
    private int size;
    private boolean closed;

    @Override
    public void write(int b) throws IOException {
      requireOwnerOpenAndNextAccepting();
      chunk.set(JAVA_BYTE, size++, (byte) b);
      if (size == CHUNK) {
        send();
      }
    }

    @Override
    public void write(byte[] bytes, int offset, int length) throws IOException {
      requireOwnerOpenAndNextAccepting();
      Objects.checkFromIndexSize(offset, length, bytes.length);
      while (length > 0) {
        int count = Math.min(length, CHUNK - size);
        MemorySegment.copy(bytes, offset, chunk, JAVA_BYTE, size, count);
        size += count;
        offset += count;
        length -= count;
        if (size == CHUNK) {
          send();
        }
      }
    }

    @Override
    public void close() throws IOException {
      if (closed) {
        return;
      }
      requireOwnerAndOpen(false);
      requireNextAccepting();
      send();
      closed = true;
    }

    void abandon() {
      closed = true;
    }

    private void requireOwnerOpenAndNextAccepting() throws IOException {
      requireOwnerAndOpen(closed);
      requireNextAccepting();
    }

    private void requireNextAccepting() throws IOException {
      if (nextFailure < 0) {
        throw nextRefused();
      }
      if (nextClosed) {
        throw new IOException("libgit2 already closed the stream for the filtered content of " + source.path());
      }
    }

    private IOException nextRefused() {
      return new IOException("libgit2 cannot take the filtered content of " + source.path() + ": error " + nextFailure);
    }

    private void send() throws IOException {
      if (size == 0) {
        return;
      }
      requireNextAccepting();
      int result = git2().git_writestream$write$invoke(git2().git_writestream$write(next), next, chunk, size);
      size = 0;
      if (result < 0) {
        nextFailure = result;
        throw nextRefused();
      }
    }
  }

  private static final class SpillingBuffer {
    private final Path directory;
    private Bytes memory = new Bytes();
    private Path file;
    private OutputStream fileOut;

    SpillingBuffer(Path directory) {
      this.directory = directory;
    }

    void append(MemorySegment content) throws IOException {
      for (long offset = 0; offset < content.byteSize(); offset += CHUNK) {
        byte[] bytes = content.asSlice(offset, Math.min(CHUNK, content.byteSize() - offset)).toArray(JAVA_BYTE);
        if (fileOut == null && memory.size() + bytes.length > IN_MEMORY_LIMIT) {
          file = Files.createTempFile(directory, TEMPORARY_FILE_PREFIX, null);
          fileOut = Files.newOutputStream(file);
          memory.writeTo(fileOut);
          memory = null;
        }
        (fileOut == null ? memory : fileOut).write(bytes);
      }
    }

    InputStream read() throws IOException {
      if (fileOut == null) {
        return memory.read();
      }
      fileOut.close();
      return Files.newInputStream(file);
    }

    void delete() throws IOException {
      if (file != null) {
        try {
          if (fileOut != null) {
            fileOut.close();
          }
        } finally {
          Files.deleteIfExists(file);
        }
      }
    }
  }

  private static final class Bytes extends ByteArrayOutputStream {
    InputStream read() {
      return new ByteArrayInputStream(buf, 0, count);
    }
  }
}
