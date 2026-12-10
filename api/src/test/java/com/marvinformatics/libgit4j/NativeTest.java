package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** Checks that {@link Native#check} passes non-negative results and turns negative ones into a {@link GitException}. */
class NativeTest {

  private static final int GIT_ERROR = -1;

  @Test
  void returnsNonNegativeResults() {
    assertThat(Native.check(0)).isZero();
    assertThat(Native.check(3)).isEqualTo(3);
  }

  @Test
  void namesTheReturnCodeWhenLibgit2HasNoErrorOnThisThread() throws InterruptedException {
    Libgit4j.init();
    AtomicReference<Throwable> thrown = new AtomicReference<>();
    Thread freshThread = Thread.ofPlatform().start(() -> {
      try {
        Native.check(GIT_ERROR);
      } catch (Throwable e) {
        thrown.set(e);
      }
    });
    freshThread.join();

    assertThat(thrown.get())
        .isInstanceOfSatisfying(
            GitException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.GENERIC);
              assertThat(e.errorClass()).isEqualTo(ErrorClass.NONE);
            })
        .hasMessage("libgit2 error -1 [GENERIC/NONE]");
  }
}
