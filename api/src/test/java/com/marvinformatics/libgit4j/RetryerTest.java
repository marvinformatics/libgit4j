package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class RetryerTest {

  private static final GitException NETWORK =
      new GitException(ErrorCode.GENERIC, ErrorClass.NET, "connection reset", false);
  private static final GitException NOT_FOUND =
      new GitException(ErrorCode.NOT_FOUND, ErrorClass.REFERENCE, "missing", false);

  @AfterEach
  void clearInterrupt() {
    Thread.interrupted();
  }

  @Test
  void neverRetries() {
    assertThatThrownBy(() -> Retryer.NEVER.clone().continueOrPropagate(NETWORK)).isSameAs(NETWORK);
  }

  @Test
  void defaultRetriesNetworkFailuresUpToMaxAttempts() {
    Retryer retryer = new Retryer.Default(3, Duration.ZERO, Duration.ZERO).clone();

    assertThatCode(() -> retryer.continueOrPropagate(NETWORK)).doesNotThrowAnyException();
    assertThatCode(() -> retryer.continueOrPropagate(NETWORK)).doesNotThrowAnyException();
    assertThatThrownBy(() -> retryer.continueOrPropagate(NETWORK)).isSameAs(NETWORK);
  }

  @Test
  void defaultDoesNotRetryOtherFailures() {
    assertThatThrownBy(() -> new Retryer.Default().clone().continueOrPropagate(NOT_FOUND))
        .isSameAs(NOT_FOUND);
  }

  @Test
  void clonesStartFresh() {
    Retryer prototype = new Retryer.Default(2, Duration.ZERO, Duration.ZERO);
    Retryer first = prototype.clone();
    assertThatCode(() -> first.continueOrPropagate(NETWORK)).doesNotThrowAnyException();

    assertThatCode(() -> prototype.clone().continueOrPropagate(NETWORK)).doesNotThrowAnyException();
  }

  @Test
  void defaultStopsWhenInterruptedWhileWaiting() {
    Retryer retryer = new Retryer.Default(5, Duration.ofMinutes(1), Duration.ofMinutes(1)).clone();
    Thread.currentThread().interrupt();

    assertThatThrownBy(() -> retryer.continueOrPropagate(NETWORK)).isSameAs(NETWORK);
    assertThat(Thread.currentThread().isInterrupted()).isTrue();
  }

  @Test
  void defaultStopsWhenInterruptedWithoutWaiting() {
    Retryer retryer = new Retryer.Default(5, Duration.ZERO, Duration.ZERO).clone();
    Thread.currentThread().interrupt();

    assertThatThrownBy(() -> retryer.continueOrPropagate(NETWORK)).isSameAs(NETWORK);
    assertThat(Thread.currentThread().isInterrupted()).isTrue();
  }
}
