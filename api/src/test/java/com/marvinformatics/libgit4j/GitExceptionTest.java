package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GitExceptionTest {

  @ParameterizedTest
  @CsvSource({
    "GENERIC, NET, true",
    "GENERIC, HTTP, true",
    "GENERIC, SSL, true",
    "TIMEOUT, OS, true",
    "EOF, NONE, true",
    "AUTH, HTTP, false",
    "CERTIFICATE, SSL, false",
    "USER, NET, false",
    "NOT_SUPPORTED, NET, false",
    "NOT_FOUND, REFERENCE, false",
    "GENERIC, ODB, false"
  })
  void classifiesNetworkFailures(ErrorCode code, ErrorClass errorClass, boolean network) {
    assertThat(new GitException(code, errorClass, "failure", false).isNetwork()).isEqualTo(network);
  }

  @ParameterizedTest
  @CsvSource({
    "failed to connect to 127.0.0.1: Connection refused",
    "failed to send request: A connection with the server could not be established",
    "failed to make directory '/x'"
  })
  void osErrorIsNetworkOnlyWhenTheServerWasUnreachable(String message) {
    GitException error = new GitException(ErrorCode.GENERIC, ErrorClass.OS, message, false);

    assertThat(error.isNetwork()).isFalse();
    assertThat(error.unreachable().isNetwork()).isTrue();
    assertThat(error.unreachable()).hasMessage(error.getMessage());
  }

  @Test
  void unreachableNeverOverridesNeverNetworkCodes() {
    assertThat(new GitException(ErrorCode.AUTH, ErrorClass.OS, "denied", false).unreachable().isNetwork())
        .isFalse();
  }

  @ParameterizedTest
  @CsvSource({"GENERIC, NET", "TIMEOUT, NET"})
  void cancellationIsNeverNetwork(ErrorCode code, ErrorClass errorClass) {
    assertThat(new GitException(code, errorClass, "fetch was cancelled", true).isNetwork()).isFalse();
  }
}
