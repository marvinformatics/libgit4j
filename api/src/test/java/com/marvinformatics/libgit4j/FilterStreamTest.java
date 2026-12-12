package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Checks that a failed input write or a {@code next} stream that refuses a write fails the file,
 * whatever the filter does, and that {@code next} is closed exactly once.
 */
class FilterStreamTest {

  private static final FilterSource SOURCE =
      new FilterSource("refused.txt", Optional.empty(), Path.of("."), Path.of("."), Optional.empty());

  @Test
  void aFilterThatSwallowsTheRefusalStillFailsAndNextIsNeitherWrittenAgainNorLeftOpen() throws IOException {
    AtomicInteger writes = new AtomicInteger();
    AtomicInteger closes = new AtomicInteger();
    List<IOException> swallowed = new CopyOnWriteArrayList<>();

    try (Arena arena = Arena.ofConfined()) {
      MemorySegment next = countingNext(arena, writes, closes, -1);
      FilterStream stream = FilterStream.open(
          new SwallowingRefusals(swallowed), SOURCE, true, next, MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL);
      try {
        stream.write(arena.allocateFrom("content"));

        assertThat(stream.filterThenCloseNextEvenOnFailure()).isEqualTo(-1);
      } finally {
        stream.free();
      }
    }

    assertThat(writes).hasValue(1);
    assertThat(closes).hasValue(1);
    assertThat(swallowed)
        .hasSize(4)
        .allSatisfy(e -> assertThat(e).hasMessage("libgit2 cannot take the filtered content of refused.txt: error -1"));
  }

  @Test
  void aFailedInputWriteClosesNextOnceAndTheCloseThatFollowsNeitherFiltersNorTouchesNext() throws IOException {
    AtomicInteger writes = new AtomicInteger();
    AtomicInteger closes = new AtomicInteger();
    AtomicInteger filtered = new AtomicInteger();
    Path missingSpillDirectory = Path.of("target", "no-such-directory-" + System.nanoTime());

    try (Arena arena = Arena.ofConfined()) {
      MemorySegment next = countingNext(arena, writes, closes, 0);
      FilterStream stream = FilterStream.open(
          new CountingInvocations(filtered),
          SOURCE,
          true,
          next,
          MemorySegment.NULL,
          MemorySegment.NULL,
          MemorySegment.NULL,
          missingSpillDirectory);
      try {
        assertThat(stream.write(arena.allocate(FilterStream.IN_MEMORY_LIMIT + 1))).isEqualTo(git2().GIT_EUSER());
        git2().git_error_set_str(git2().GIT_ERROR_FILTER(), arena.allocateFrom("the write failure"));

        assertThat(stream.filterThenCloseNextEvenOnFailure()).isEqualTo(git2().GIT_EUSER());

        assertThat(stream.writeFailure()).get().isInstanceOf(NoSuchFileException.class);
        MemorySegment lastError = git2().git_error_last().reinterpret(git2().git_error$sizeof());
        assertThat(Native.readCStringOrNull(git2().git_error$message(lastError))).isEqualTo("the write failure");
      } finally {
        stream.free();
      }
    }

    assertThat(filtered).hasValue(0);
    assertThat(writes).hasValue(0);
    assertThat(closes).hasValue(1);
  }

  private static MemorySegment countingNext(Arena arena, AtomicInteger writes, AtomicInteger closes, int writeResult) {
    MemorySegment next = git2().git_writestream$allocate(arena);
    git2().git_writestream$write(next, git2().git_writestream$write$allocate((self, buffer, length) -> {
      writes.incrementAndGet();
      return writeResult;
    }, arena));
    git2().git_writestream$close(next, git2().git_writestream$close$allocate(self -> {
      closes.incrementAndGet();
      return 0;
    }, arena));
    return next;
  }

  private record CountingInvocations(AtomicInteger invocations) implements Filter {

    @Override
    public void clean(FilterSource source, InputStream input, OutputStream output) {
      invocations.incrementAndGet();
    }

    @Override
    public void smudge(FilterSource source, InputStream input, OutputStream output) {
      invocations.incrementAndGet();
    }
  }

  private record SwallowingRefusals(List<IOException> swallowed) implements Filter {

    @Override
    public void clean(FilterSource source, InputStream input, OutputStream output) {}

    @Override
    public void smudge(FilterSource source, InputStream input, OutputStream output) {
      byte[] chunk = new byte[FilterStream.CHUNK];
      attempt(() -> output.write(chunk));
      attempt(() -> output.write(chunk));
      attempt(() -> output.write('x'));
      attempt(output::close);
    }

    private void attempt(StreamCall call) {
      try {
        call.run();
      } catch (IOException e) {
        swallowed.add(e);
      }
    }
  }

  private interface StreamCall {
    void run() throws IOException;
  }
}
