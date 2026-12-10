package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReportingTest {

  private static final Operation OPERATION = new Operation.Fetch("https://host/repo.git", List.of(), 0);
  private static final GitException NETWORK =
      new GitException(ErrorCode.GENERIC, ErrorClass.NET, "connection reset", false);

  private final List<GitException> errors = new ArrayList<>();
  private final Logger logger =
      new Logger() {
        @Override
        protected void log(Operation operation, String format, Object... args) {}

        @Override
        protected void logError(Operation operation, GitException error, Duration elapsed) {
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

    assertThatThrownBy(() -> Reporting.run(OPERATION, options, reporting -> fail(), () -> {}))
        .isSameAs(giveUp)
        .hasSuppressedException(NETWORK);
    assertThat(errors).containsExactly(NETWORK);
  }

  @Test
  void aFailingCleanupIsReportedWithTheFailure() {
    IllegalStateException cleanup = new IllegalStateException("cannot clean");
    FetchOptions options =
        new FetchOptions()
            .logger(logger)
            .retryer(new Retryer.Default(2, Duration.ZERO, Duration.ZERO));

    assertThatThrownBy(
            () ->
                Reporting.run(
                    OPERATION,
                    options,
                    reporting -> fail(),
                    () -> {
                      throw cleanup;
                    }))
        .isSameAs(cleanup)
        .hasSuppressedException(NETWORK);
    assertThat(errors).containsExactly(NETWORK);
  }

  private static Object fail() {
    throw NETWORK;
  }
}
