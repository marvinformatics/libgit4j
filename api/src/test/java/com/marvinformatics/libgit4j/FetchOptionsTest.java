package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Checks the push options {@link FetchOptions} accepts, which libgit2 would send unchecked. */
class FetchOptionsTest {

  @Test
  void acceptsAPushOptionOfExactlyTheDocumented65516Bytes() {
    String longest = "x".repeat(65516);

    assertThat(new FetchOptions().pushOptions(List.of(longest)).pushOptions()).containsExactly(longest);
    assertThatThrownBy(() -> new FetchOptions().pushOptions(List.of(longest + "x")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("A push option is at most 65516 UTF-8 bytes, not 65517");
  }

  @Test
  void keepsPushOptionsThatFitAPktLine() {
    String longest = "é".repeat(FetchOptions.MAX_PUSH_OPTION_BYTES / 2);

    FetchOptions options = new FetchOptions().pushOptions(List.of("ci.skip", "topic=one two", longest, ""));

    assertThat(options.pushOptions()).containsExactly("ci.skip", "topic=one two", longest, "");
  }

  @Test
  void refusesNewlinesAndNuls() {
    for (String option : List.of("a\nb", "trailing\n", "a\0b")) {
      assertThatThrownBy(() -> new FetchOptions().pushOptions(List.of("ok", option)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessage("A push option cannot hold a newline or a NUL");
    }
  }

  @Test
  void refusesOptionsLongerThanAPktLineInUtf8Bytes() {
    String tooLong = "é".repeat(FetchOptions.MAX_PUSH_OPTION_BYTES / 2) + "x";

    assertThatThrownBy(() -> new FetchOptions().pushOptions(List.of(tooLong)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("A push option is at most 65516 UTF-8 bytes, not 65517");
  }

  @Test
  void leavesTheOptionsUnchangedWhenOneIsRefused() {
    FetchOptions options = new FetchOptions().pushOptions(List.of("kept"));

    assertThatThrownBy(() -> options.pushOptions(List.of("new", "bad\n"))).isInstanceOf(IllegalArgumentException.class);

    assertThat(options.pushOptions()).containsExactly("kept");
  }
}
