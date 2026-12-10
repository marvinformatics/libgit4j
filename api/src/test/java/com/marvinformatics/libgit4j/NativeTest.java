package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.foreign.Arena;
import org.junit.jupiter.api.Test;

class NativeTest {

  private static final int GIT_ERROR = -1;
  private static final int GIT_ERROR_REPOSITORY = 6;

  @Test
  void returnsNonNegativeResults() {
    assertThat(Native.check(0)).isZero();
    assertThat(Native.check(3)).isEqualTo(3);
  }

  @Test
  void buildsTheExceptionFromTheLastLibgit2ErrorOfThisThread() {
    Libgit2.init();
    try (Arena arena = Arena.ofConfined()) {
      assertThat(git2().git_error_set_str(GIT_ERROR_REPOSITORY, arena.allocateFrom("could not find repository at 'x'")))
          .isZero();
    }

    assertThatThrownBy(() -> Native.check(GIT_ERROR))
        .isInstanceOfSatisfying(
            GitException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.GENERIC);
              assertThat(e.errorClass()).isEqualTo(ErrorClass.REPOSITORY);
            })
        .hasMessage("could not find repository at 'x' [GENERIC/REPOSITORY]");
  }
}
