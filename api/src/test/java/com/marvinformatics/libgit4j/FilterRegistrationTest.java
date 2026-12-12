package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.io.OutputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Checks the names {@link Libgit4j#registerFilter} accepts, that closing unregisters, and that the
 * stream upcalls name a stream they never opened.
 */
class FilterRegistrationTest {

  private static final Filter COPY =
      new Filter() {
        @Override
        public void clean(FilterSource source, InputStream input, OutputStream output) {}

        @Override
        public void smudge(FilterSource source, InputStream input, OutputStream output) {}
      };

  @ParameterizedTest
  @ValueSource(strings = {"", "two words", "a=b", "tab\there", "nul\0"})
  void refusesNamesThatCannotBeAFilterAttributeValue(String name) {
    assertThatThrownBy(() -> Libgit4j.registerFilter(name, COPY))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("cannot be empty or hold spaces or '='");
  }

  @Test
  void closingUnregistersSoTheNameCanBeRegisteredAgain() {
    FilterRegistration first = Libgit4j.registerFilter("registration-test", COPY);
    first.close();

    try (FilterRegistration second = Libgit4j.registerFilter("registration-test", COPY)) {
      assertThat(second.name()).isEqualTo("registration-test");
      assertThat(first).hasToString("FilterRegistration registration-test (closed)");
    }
  }

  @Test
  void cannotRegisterOverLibgit2sOwnFilters() {
    assertThatThrownBy(() -> Libgit4j.registerFilter("crlf", COPY))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
  }

  @Test
  void theWriteAndCloseUpcallsRefuseAStreamTheRegistrationNeverOpened() {
    try (FilterRegistration registration = Libgit4j.registerFilter("unknown-stream-test", COPY);
        Arena arena = Arena.ofConfined()) {
      MemorySegment neverOpened = git2().git_writestream$allocate(arena);
      MemorySegment content = arena.allocateFrom("content");

      int written = git2().git_writestream$write$invoke(registration.writeUpcall, neverOpened, content, content.byteSize());
      assertThat(written).isEqualTo(git2().GIT_ERROR());
      assertThat(lastErrorMessage()).isEqualTo("filter unknown-stream-test got a write for a stream it never opened");

      int closed = git2().git_writestream$close$invoke(registration.closeUpcall, neverOpened);
      assertThat(closed).isEqualTo(git2().GIT_ERROR());
      assertThat(lastErrorMessage()).isEqualTo("filter unknown-stream-test got a close for a stream it never opened");
    }
  }

  private static String lastErrorMessage() {
    MemorySegment lastError = git2().git_error_last().reinterpret(git2().git_error$sizeof());
    return Native.readCStringOrNull(git2().git_error$message(lastError));
  }
}
