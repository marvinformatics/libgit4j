package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Checks which failures {@link GitException#isTransientNetworkFailure()} counts as worth retrying. */
class GitExceptionTest {

  @ParameterizedTest
  @CsvSource({
    "TIMEOUT, OS, failure, true",
    "EOF, NONE, failure, true",
    "GENERIC, NET, early EOF, true",
    "GENERIC, NET, connection reset by peer, true",
    "GENERIC, HTTP, unexpected EOF, true",
    "GENERIC, HTTP, unexpected http status code: 500, true",
    "GENERIC, HTTP, unexpected http status code: 503, true",
    "GENERIC, HTTP, unexpected http status code: 429, true",
    "GENERIC, HTTP, request failed with status code: 502, true",
    "GENERIC, HTTP, unexpected http status code: 404, false",
    "GENERIC, HTTP, unexpected http status code: 403, false",
    "GENERIC, NET, unexpected packet type, false",
    "GENERIC, HTTP, too many redirects or authentication replays, false",
    "GENERIC, SSL, failure, false",
    "AUTH, HTTP, unexpected http status code: 503, false",
    "CERTIFICATE, SSL, failure, false",
    "USER, NET, early EOF, false",
    "NOT_SUPPORTED, NET, failure, false",
    "NOT_FOUND, REFERENCE, failure, false",
    "GENERIC, ODB, unexpected EOF, false"
  })
  void retriesOnlyFailuresARetryCanFix(
      ErrorCode code, ErrorClass errorClass, String message, boolean expectedTransientNetworkFailure) {
    assertThat(new GitException(code, errorClass, message, false).isTransientNetworkFailure())
        .isEqualTo(expectedTransientNetworkFailure);
  }

  @ParameterizedTest
  @CsvSource({
    "failed to connect to 127.0.0.1: Connection refused",
    "failed to send request: A connection with the server could not be established",
    "failed to make directory '/x'"
  })
  void osErrorIsNetworkOnlyWhenTheServerWasUnreachable(String message) {
    GitException error = new GitException(ErrorCode.GENERIC, ErrorClass.OS, message, false);

    assertThat(error.isTransientNetworkFailure()).isFalse();
    assertThat(error.unreachable().isTransientNetworkFailure()).isTrue();
    assertThat(error.unreachable()).hasMessage(error.getMessage());
  }

  @Test
  void unreachableNeverOverridesNonNetworkCodes() {
    assertThat(
            new GitException(ErrorCode.AUTH, ErrorClass.OS, "denied", false)
                .unreachable()
                .isTransientNetworkFailure())
        .isFalse();
  }

  @ParameterizedTest
  @CsvSource({"GENERIC, NET", "TIMEOUT, NET"})
  void cancellationIsNeverNetwork(ErrorCode code, ErrorClass errorClass) {
    assertThat(new GitException(code, errorClass, "fetch was cancelled", true).isTransientNetworkFailure())
        .isFalse();
  }
}
