package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.io.OutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks the names {@link Libgit4j#registerFilter} accepts and that closing unregisters. */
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
}
