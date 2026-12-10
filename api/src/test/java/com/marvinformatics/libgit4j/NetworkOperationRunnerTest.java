package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Checks how the runner reports a failure when the retryer or the cleanup before a retry throws. */
class NetworkOperationRunnerTest {

  private static final Operation OPERATION = new Operation.Fetch("https://host/repo.git", List.of(), 0);
  private static final GitException NETWORK_ERROR =
      new GitException(ErrorCode.GENERIC, ErrorClass.NET, "connection reset", false);

  private final List<GitException> errors = new ArrayList<>();
  private final Logger logger =
      new Logger() {
        @Override
        protected void log(Operation operation, String format, Object... args) {}

        @Override
        protected void logFatalError(Operation operation, GitException error, Duration elapsed) {
          errors.add(error);
        }
      };

  @Test
  void aRetryerGivingUpWithItsOwnExceptionKeepsTheFailureSuppressed() {
    IllegalStateException giveUp = new IllegalStateException("give up");
    Retryer retryer =
        new Retryer() {
          @Override
          public void continueOrPropagate(GitException error) {
            throw giveUp;
          }

          @Override
          public Retryer clone() {
            return this;
          }
        };
    FetchOptions options = new FetchOptions().logger(logger).retryer(retryer);

    assertThatThrownBy(
            () -> NetworkOperationRunner.runWithRetriesAndLogging(OPERATION, options, runner -> fail(), () -> {}))
        .isSameAs(giveUp)
        .hasSuppressedException(NETWORK_ERROR);
    assertThat(errors).containsExactly(NETWORK_ERROR);
  }

  @Test
  void aFailingCleanupIsReportedWithTheFailure() {
    IllegalStateException cleanup = new IllegalStateException("cannot clean");
    FetchOptions options =
        new FetchOptions()
            .logger(logger)
            .retryer(new Retryer.Default(1, Duration.ZERO, Duration.ZERO));

    assertThatThrownBy(
            () ->
                NetworkOperationRunner.runWithRetriesAndLogging(
                    OPERATION,
                    options,
                    runner -> fail(),
                    () -> {
                      throw cleanup;
                    }))
        .isSameAs(cleanup)
        .hasSuppressedException(NETWORK_ERROR);
    assertThat(errors).containsExactly(NETWORK_ERROR);
  }

  @Test
  void aLoggerFailingAfterSuccessClosesTheResult() {
    IllegalStateException loggingFailure = new IllegalStateException("cannot log");
    Logger failingOnSuccess =
        new Logger() {
          @Override
          protected void log(Operation operation, String format, Object... args) {}

          @Override
          protected void logSuccess(Operation operation, Duration elapsed) {
            throw loggingFailure;
          }
        };
    List<String> closed = new ArrayList<>();
    AutoCloseable result = () -> closed.add("closed");

    assertThatThrownBy(
            () ->
                NetworkOperationRunner.runWithRetriesAndLogging(
                    OPERATION, new FetchOptions().logger(failingOnSuccess), runner -> result, () -> {}))
        .isSameAs(loggingFailure);
    assertThat(closed).containsExactly("closed");
  }

  private static Object fail() {
    throw NETWORK_ERROR;
  }
}
