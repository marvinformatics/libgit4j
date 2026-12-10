package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
    Native.git2();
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

  @Test
  void addsGitsSafeDirectoryHintToLibgit2sOwnershipMessage() {
    assertThat(Native.withSafeDirectoryHint("repository path '/srv/repo' is not owned by current user"))
        .isEqualTo(
            "repository path '/srv/repo' is not owned by current user. To add an exception for this"
                + " directory, call: git config --global --add safe.directory /srv/repo");
    assertThat(Native.withSafeDirectoryHint("some other message")).isEqualTo("some other message");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      quoteCharacter = '"',
      value = {
        "/home/me/my repo      | '/home/me/my repo'",
        "/srv/it's             | '/srv/it'\\''s'",
        "/srv/wow!             | '/srv/wow'\\!''",
        "C:/Users/me/repo      | C:/Users/me/repo"
      })
  void quotesThePathInTheHintLikeGitWhenItNeedsIt(String path, String quoted) {
    assertThat(Native.withSafeDirectoryHint("repository path '" + path + "' is not owned by current user"))
        .endsWith("safe.directory " + quoted);
  }
}
