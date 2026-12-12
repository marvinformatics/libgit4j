package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Checks which failures {@link RemoteCallbacks#check} reports as {@link ErrorCode#AUTH} after a
 * credentials request it left unanswered because the caller gave no credentials.
 */
class RemoteCallbacksTest {

  private static final String URL = "https://host/repo.git";
  private static final Operation OPERATION = new Operation.LsRemote(URL);

  @Test
  void reportsAnHttpFailureAfterAnUnansweredRequestAsAuth() {
    GitException error =
        failure(URL, userpass(), git2().GIT_ERROR_HTTP(), "request failed with status code: 401", -1);

    assertThat(error.code()).isEqualTo(ErrorCode.AUTH);
    assertThat(error.errorClass()).isEqualTo(ErrorClass.HTTP);
    assertThat(error.isTransientNetworkFailure()).isFalse();
    assertThat(error).hasMessageStartingWith(URL + " asked for credentials and none were given");
  }

  @Test
  void reportsAnAuthResultAfterAnUnansweredRequestAsAuth() {
    GitException error =
        failure(URL, userpass(), git2().GIT_ERROR_NET(), "authentication failed", git2().GIT_EAUTH());

    assertThat(error.code()).isEqualTo(ErrorCode.AUTH);
    assertThat(error).hasMessageStartingWith(URL + " asked for credentials and none were given");
  }

  @Test
  void keepsAFailureThatIsNotAboutAuthentication() {
    GitException reset = failure(URL, userpass(), git2().GIT_ERROR_NET(), "connection reset", -1);
    GitException rejected =
        failure(URL, userpass(), git2().GIT_ERROR_REFERENCE(), "not fast-forward", git2().GIT_ENONFASTFORWARD());

    assertThat(reset.code()).isEqualTo(ErrorCode.GENERIC);
    assertThat(reset.errorClass()).isEqualTo(ErrorClass.NET);
    assertThat(reset).hasMessageStartingWith("connection reset");
    assertThat(rejected.code()).isEqualTo(ErrorCode.NOT_FAST_FORWARD);
    assertThat(rejected).hasMessageStartingWith("not fast-forward");
  }

  @Test
  void leavesARequestThatDefaultCredentialsMayAnswerToLibgit2() {
    GitException error =
        failure(
            URL,
            userpass() | git2().GIT_CREDENTIAL_DEFAULT(),
            git2().GIT_ERROR_HTTP(),
            "request failed with status code: 500",
            -1);

    assertThat(error.code()).isEqualTo(ErrorCode.GENERIC);
    assertThat(error).hasMessageStartingWith("request failed with status code: 500");
  }

  @Test
  void saysTheUrlCredentialsWereNotEnoughOnlyWhenTheUrlHasAPassword() {
    String withPassword = "https://user:secret@host/repo.git";
    String withUsername = "https://user@host/repo.git";

    assertThat(failure(withPassword, userpass(), git2().GIT_ERROR_HTTP(), "401", -1))
        .hasMessageStartingWith("https://user:***@host/repo.git asked for credentials beyond those in its URL");
    assertThat(failure(withUsername, userpass(), git2().GIT_ERROR_HTTP(), "401", -1))
        .hasMessageContaining(" asked for credentials and none were given");
  }

  private static int userpass() {
    return git2().GIT_CREDENTIAL_USERPASS_PLAINTEXT();
  }

  private static GitException failure(String url, int allowedTypes, int errorClass, String message, int result) {
    FetchOptions options = new FetchOptions().logLevel(Logger.Level.NONE);
    return catchThrowableOfType(
        GitException.class,
        () ->
            NetworkOperationRunner.runWithRetriesAndLogging(
                OPERATION,
                options,
                runner -> {
                  try (Arena arena = Arena.ofConfined()) {
                    RemoteCallbacks callbacks = new RemoteCallbacks(arena, runner, options, url);
                    int answer =
                        callbacks.acquireCredentialOnce(
                            arena.allocate(ADDRESS),
                            arena.allocateFrom(url),
                            MemorySegment.NULL,
                            allowedTypes,
                            MemorySegment.NULL);
                    assertThat(answer).isEqualTo(git2().GIT_PASSTHROUGH());
                    git2().git_error_set_str(errorClass, arena.allocateFrom(message));
                    callbacks.check(result);
                    return List.of();
                  }
                },
                () -> {}));
  }
}
