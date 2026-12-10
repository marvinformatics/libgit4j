package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Checks {@link Retryer#NEVER} and the git-style retry settings of {@link Retryer.Default}. */
class RetryerTest {

  private static final GitException NETWORK_ERROR =
      new GitException(ErrorCode.GENERIC, ErrorClass.NET, "connection reset", false);
  private static final GitException NOT_FOUND_ERROR =
      new GitException(ErrorCode.NOT_FOUND, ErrorClass.REFERENCE, "missing", false);

  @AfterEach
  void clearInterrupt() {
    Thread.interrupted();
  }

  @Test
  void neverRetries() {
    assertThatThrownBy(() -> Retryer.NEVER.clone().continueOrPropagate(NETWORK_ERROR)).isSameAs(NETWORK_ERROR);
  }

  @Test
  void defaultRetriesNetworkFailuresUpToMaxRetries() {
    Retryer retryer = new Retryer.Default(2, Duration.ZERO, Duration.ZERO).clone();

    assertThatCode(() -> retryer.continueOrPropagate(NETWORK_ERROR)).doesNotThrowAnyException();
    assertThatCode(() -> retryer.continueOrPropagate(NETWORK_ERROR)).doesNotThrowAnyException();
    assertThatThrownBy(() -> retryer.continueOrPropagate(NETWORK_ERROR)).isSameAs(NETWORK_ERROR);
  }

  @Test
  void zeroMaxRetriesNeverRetries() {
    Retryer retryer = new Retryer.Default(0, Duration.ZERO, Duration.ZERO).clone();

    assertThatThrownBy(() -> retryer.continueOrPropagate(NETWORK_ERROR)).isSameAs(NETWORK_ERROR);
  }

  @Test
  void rejectsNegativeMaxRetries() {
    assertThatThrownBy(() -> new Retryer.Default(-1, Duration.ZERO, Duration.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsNegativeOrMissingDurations() {
    assertThatThrownBy(() -> new Retryer.Default(1, Duration.ofSeconds(-1), Duration.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Retryer.Default(1, Duration.ZERO, Duration.ofSeconds(-1)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Retryer.Default(1, null, Duration.ZERO))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new Retryer.Default(1, Duration.ZERO, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void capsTheWaitWithoutOverflowingAfterManyRetries() {
    Retryer retryer = new Retryer.Default(100, Duration.ofSeconds(Long.MAX_VALUE / 4), Duration.ZERO).clone();

    for (int retry = 0; retry < 100; retry++) {
      assertThatCode(() -> retryer.continueOrPropagate(NETWORK_ERROR)).doesNotThrowAnyException();
    }
  }

  @Test
  void defaultDoesNotRetryNonNetworkFailures() {
    assertThatThrownBy(() -> new Retryer.Default().clone().continueOrPropagate(NOT_FOUND_ERROR))
        .isSameAs(NOT_FOUND_ERROR);
  }

  @Test
  void cloneCountsRetriesFromZero() {
    Retryer prototype = new Retryer.Default(1, Duration.ZERO, Duration.ZERO);
    Retryer exhaustedClone = prototype.clone();
    assertThatCode(() -> exhaustedClone.continueOrPropagate(NETWORK_ERROR)).doesNotThrowAnyException();

    assertThatCode(() -> prototype.clone().continueOrPropagate(NETWORK_ERROR)).doesNotThrowAnyException();
  }

  @Test
  void defaultRethrowsFailureAndKeepsInterruptStatusWhenInterruptedWhileWaiting() {
    Retryer retryer = new Retryer.Default(4, Duration.ofMinutes(1), Duration.ofMinutes(1)).clone();
    Thread.currentThread().interrupt();

    assertThatThrownBy(() -> retryer.continueOrPropagate(NETWORK_ERROR)).isSameAs(NETWORK_ERROR);
    assertThat(Thread.currentThread().isInterrupted()).isTrue();
  }

  @Test
  void defaultStopsWhenInterruptedWithoutWaiting() {
    Retryer retryer = new Retryer.Default(4, Duration.ZERO, Duration.ZERO).clone();
    Thread.currentThread().interrupt();

    assertThatThrownBy(() -> retryer.continueOrPropagate(NETWORK_ERROR)).isSameAs(NETWORK_ERROR);
    assertThat(Thread.currentThread().isInterrupted()).isTrue();
  }
}
