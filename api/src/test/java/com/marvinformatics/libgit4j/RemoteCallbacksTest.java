package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Checks which failures {@link RemoteCallbacks#check} reports as {@link ErrorCode#AUTH} after a
 * credentials request it left unanswered, because the caller gave no credentials or the request
 * came from another origin, how it reports a TLS certificate the system does not trust, and that
 * it wraps a remote line at the pkt-line limit, and how it reports and cancels a checkout.
 */
class RemoteCallbacksTest {

  private static final String URL = "https://host/repo.git";
  private static final String OTHER_ORIGIN_URL = "https://other.example/repo.git";
  private static final Operation OPERATION = new Operation.LsRemote(URL);
  private static final String UNAUTHORIZED = "request failed with status code: 401";

  @Test
  void wrapsARemoteLineAtThePktLineLimitSoEndlessProgressCannotGrowTheBuffer() {
    int chunks = 256;
    String chunk = "x".repeat(64 * 1024);

    List<String> lines = remoteLines(chunks, chunk);

    assertThat(lines).hasSize(chunks * chunk.length() / PktLine.PAYLOAD_LIMIT);
    assertThat(lines).allSatisfy(line -> assertThat(line).hasSize(PktLine.PAYLOAD_LIMIT));
  }

  @Test
  void keepsTheSpacesAroundAWrapSoNothingIsLost() {
    String head = "x".repeat(PktLine.PAYLOAD_LIMIT - 1) + " ";

    assertThat(remoteLines(1, head + " tail \n")).containsExactly(head, " tail");
  }

  @Test
  void stripsTheLeadingSpacesOfAWrappedLineLikeThoseOfAnyLine() {
    String text = "x".repeat(PktLine.PAYLOAD_LIMIT - 2);

    assertThat(remoteLines(1, "  " + text + "tail\n")).containsExactly(text, "tail");
  }

  @Test
  void neverWrapsBetweenTheTwoHalvesOfACharacter() {
    String text = "x".repeat(PktLine.PAYLOAD_LIMIT - 1);

    assertThat(remoteLines(1, text + "😀tail\n")).containsExactly(text, "😀tail");
  }

  private static List<String> remoteLines(int chunks, String chunk) {
    List<String> lines = new ArrayList<>();
    Logger logger =
        new Logger() {
          @Override
          protected void logRemoteMessage(Operation operation, String message) {
            lines.add(message);
          }

          @Override
          protected void log(Operation operation, String format, Object... args) {}
        };
    FetchOptions options = new FetchOptions().logger(logger);
    byte[] bytes = chunk.getBytes(StandardCharsets.UTF_8);
    NetworkOperationRunner.runWithRetriesAndLogging(
        OPERATION,
        options,
        runner -> {
          try (Arena arena = Arena.ofConfined()) {
            RemoteCallbacks callbacks = new RemoteCallbacks(arena, runner, options, URL);
            MemorySegment text = arena.allocateFrom(JAVA_BYTE, bytes);
            for (int i = 0; i < chunks; i++) {
              assertThat(callbacks.reportSidebandLines(text, bytes.length, MemorySegment.NULL)).isZero();
            }
            return List.of();
          }
        },
        () -> {});
    return lines;
  }

  @Test
  void reportsCheckoutProgressOnlyOnceTheTotalIsKnown() {
    List<String> reports = new ArrayList<>();
    Logger logger =
        new Logger() {
          @Override
          protected void logCheckoutProgress(Operation operation, String path, long completed, long total) {
            reports.add(path + " " + completed + "/" + total);
          }

          @Override
          protected void log(Operation operation, String format, Object... args) {}
        };
    FetchOptions options = new FetchOptions().logger(logger);
    NetworkOperationRunner.runWithRetriesAndLogging(
        OPERATION,
        options,
        runner -> {
          try (Arena arena = Arena.ofConfined()) {
            RemoteCallbacks callbacks = new RemoteCallbacks(arena, runner, options, URL);
            MemorySegment path = arena.allocateFrom("a.txt");
            assertThat(callbacks.reportCheckoutProgressOrCancel(MemorySegment.NULL, 0, 0, MemorySegment.NULL)).isZero();
            assertThat(callbacks.reportCheckoutProgressOrCancel(path, 0, 0, MemorySegment.NULL)).isZero();
            assertThat(callbacks.reportCheckoutProgressOrCancel(MemorySegment.NULL, 0, 1, MemorySegment.NULL)).isZero();
            assertThat(callbacks.reportCheckoutProgressOrCancel(path, 1, 1, MemorySegment.NULL)).isZero();
            callbacks.check(0);
            return List.of();
          }
        },
        () -> {});

    assertThat(reports).containsExactly("null 0/1", "a.txt 1/1");
  }

  @Test
  void cancelsACheckoutWhenTheThreadIsInterrupted() {
    FetchOptions options = new FetchOptions().logLevel(Logger.Level.NONE);
    GitException error =
        catchThrowableOfType(
            GitException.class,
            () ->
                NetworkOperationRunner.runWithRetriesAndLogging(
                    OPERATION,
                    options,
                    runner -> {
                      try (Arena arena = Arena.ofConfined()) {
                        RemoteCallbacks callbacks = new RemoteCallbacks(arena, runner, options, URL);
                        Thread.currentThread().interrupt();
                        assertThat(callbacks.reportCheckoutProgressOrCancel(
                                MemorySegment.NULL, 0, 0, MemorySegment.NULL))
                            .isEqualTo(git2().GIT_EUSER());
                        callbacks.check(git2().GIT_EUSER());
                        return List.of();
                      }
                    },
                    () -> {}));

    assertThat(Thread.interrupted()).isTrue();
    assertThat(error.isCancelled()).isTrue();
  }

  @Test
  void keepsLibgit2sErrorAsTheCauseOfAnAuthFailure() {
    GitException error =
        failure(URL, userpass(), git2().GIT_ERROR_HTTP(), UNAUTHORIZED, -1);

    assertThat(error.getCause())
        .isInstanceOf(GitException.class)
        .hasMessageStartingWith(UNAUTHORIZED);
  }

  @Test
  void reportsAnAuthenticationFailureAfterARefusedOriginAsAuth() {
    GitException fromHttp = refusal(userpass(), git2().GIT_ERROR_HTTP(), UNAUTHORIZED, -1);
    GitException fromResult =
        refusal(userpass(), git2().GIT_ERROR_HTTP(), "remote authentication required", git2().GIT_EAUTH());

    for (GitException error : List.of(fromHttp, fromResult)) {
      assertThat(error.code()).isEqualTo(ErrorCode.AUTH);
      assertThat(error.isTransientNetworkFailure()).isFalse();
      assertThat(error)
          .hasMessageStartingWith(OTHER_ORIGIN_URL + " asked for credentials, which are only sent to https://host:443")
          .hasCauseInstanceOf(GitException.class);
    }
  }

  @Test
  void keepsAFailureAfterARefusedOriginThatIsNotAboutAuthentication() {
    GitException reset = refusal(userpass(), git2().GIT_ERROR_NET(), "connection reset", -1);
    GitException rejected =
        refusal(userpass(), git2().GIT_ERROR_REFERENCE(), "not fast-forward", git2().GIT_ENONFASTFORWARD());

    assertThat(reset.code()).isEqualTo(ErrorCode.GENERIC);
    assertThat(reset.errorClass()).isEqualTo(ErrorClass.NET);
    assertThat(reset).hasMessageStartingWith("connection reset");
    assertThat(rejected.code()).isEqualTo(ErrorCode.NOT_FAST_FORWARD);
  }

  @Test
  void reportsA401AfterARefusedRequestThatAlsoOfferedWindowsCredentialsAsAuth() {
    GitException error =
        refusal(withDefault(), git2().GIT_ERROR_HTTP(), UNAUTHORIZED, -1);

    assertThat(error.code()).isEqualTo(ErrorCode.AUTH);
    assertThat(error).hasMessageStartingWith(OTHER_ORIGIN_URL + " asked for credentials");
  }

  @Test
  void keepsATransientHttpFailureAfterAcceptedWindowsCredentialsRetryable() {
    GitException unanswered =
        failure(URL, withDefault(), git2().GIT_ERROR_HTTP(), "request failed with status code: 500", -1);
    GitException refused =
        refusal(withDefault(), git2().GIT_ERROR_HTTP(), "request failed with status code: 500", -1);

    for (GitException error : List.of(unanswered, refused)) {
      assertThat(error.code()).isEqualTo(ErrorCode.GENERIC);
      assertThat(error.errorClass()).isEqualTo(ErrorClass.HTTP);
      assertThat(error.isTransientNetworkFailure()).isTrue();
      assertThat(error).hasMessageStartingWith("request failed with status code: 500");
    }
  }

  @Test
  void keepsAClientErrorAfterAcceptedWindowsCredentials() {
    for (String message : List.of("request failed with status code: 404", "request failed with status code: 413")) {
      GitException unanswered = failure(URL, withDefault(), git2().GIT_ERROR_HTTP(), message, -1);
      GitException refused = refusal(withDefault(), git2().GIT_ERROR_HTTP(), message, -1);

      for (GitException error : List.of(unanswered, refused)) {
        assertThat(error.code()).isEqualTo(ErrorCode.GENERIC);
        assertThat(error.errorClass()).isEqualTo(ErrorClass.HTTP);
        assertThat(error).hasMessageStartingWith(message);
      }
    }
  }

  @Test
  void reportsAProxyAuthenticationFailureAsAuth() {
    GitException error =
        failure(URL, withDefault(), git2().GIT_ERROR_HTTP(), "request failed with status code: 407", -1);

    assertThat(error.code()).isEqualTo(ErrorCode.AUTH);
  }

  @Test
  void reportsRejectedWindowsCredentialsAsAuth() {
    GitException unanswered =
        failure(URL, withDefault(), git2().GIT_ERROR_HTTP(), "too many redirects or authentication replays", -1);
    GitException refused =
        refusal(withDefault(), git2().GIT_ERROR_HTTP(), "too many redirects or authentication replays", -1);

    for (GitException error : List.of(unanswered, refused)) {
      assertThat(error.code()).isEqualTo(ErrorCode.AUTH);
      assertThat(error.getCause()).hasMessageStartingWith("too many redirects or authentication replays");
    }
  }

  @Test
  void reportsAnHttpFailureAfterAnUnansweredRequestAsAuth() {
    GitException error =
        failure(URL, userpass(), git2().GIT_ERROR_HTTP(), UNAUTHORIZED, -1);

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
  void reportsA401AfterAnUnansweredRequestThatAlsoOfferedWindowsCredentialsAsAuth() {
    GitException error =
        failure(URL, withDefault(), git2().GIT_ERROR_HTTP(), UNAUTHORIZED, -1);

    assertThat(error.code()).isEqualTo(ErrorCode.AUTH);
    assertThat(error).hasMessageStartingWith(URL + " asked for credentials and none were given");
  }

  @Test
  void saysTheUrlCredentialsWereNotEnoughOnlyWhenTheUrlHasAPassword() {
    String withPassword = "https://user:secret@host/repo.git";
    String withUsername = "https://user@host/repo.git";

    assertThat(failure(withPassword, userpass(), git2().GIT_ERROR_HTTP(), UNAUTHORIZED, -1))
        .hasMessageStartingWith("https://user:***@host/repo.git asked for credentials beyond those in its URL");
    assertThat(failure(withUsername, userpass(), git2().GIT_ERROR_HTTP(), UNAUTHORIZED, -1))
        .hasMessageContaining(" asked for credentials and none were given");
  }

  @Test
  void keepsAnHttpFailureThatIsNotAboutAuthenticationAfterAcceptedWindowsCredentials() {
    GitException error =
        failure(URL, withDefault(), git2().GIT_ERROR_HTTP(), "received unexpected content-type", -1);

    assertThat(error.code()).isEqualTo(ErrorCode.GENERIC);
    assertThat(error.errorClass()).isEqualTo(ErrorClass.HTTP);
    assertThat(error).hasMessageStartingWith("received unexpected content-type");
  }

  @Test
  void reportsEachOfLibgit2sAuthenticationMessagesAsAuth() {
    for (String message :
        List.of(
            "too many redirects or authentication replays",
            "remote authentication required but no callback set",
            "server requires authentication that we do not support",
            "proxy requires authentication that we do not support",
            "unexpected authentication failure",
            "failed to respond to authentication challenge",
            "could not find appropriate mechanism for credentials",
            "'Negotiate' authentication is not supported",
            "invalid authentication scheme")) {
      assertThat(failure(URL, withDefault(), git2().GIT_ERROR_HTTP(), message, -1).code())
          .as(message)
          .isEqualTo(ErrorCode.AUTH);
    }
  }

  @Test
  void reportsNtlmFailuresFromTheNetworkLayerAsAuth() {
    for (String message :
        List.of("ntlm authentication failed: invalid credentials", "ntlm challenge failed: bad challenge")) {
      assertThat(failure(URL, withDefault(), git2().GIT_ERROR_NET(), message, -1).code())
          .as(message)
          .isEqualTo(ErrorCode.AUTH);
    }
  }

  @Test
  void keepsLibgit2sErrorAsTheCauseOfRejectedCredentials() {
    GitException error =
        failure(
            new FetchOptions().credentials("user", "wrong"),
            URL,
            URL,
            userpass(),
            2,
            git2().GIT_EAUTH(),
            git2().GIT_ERROR_HTTP(),
            "unexpected authentication failure",
            git2().GIT_EAUTH());

    assertThat(error.code()).isEqualTo(ErrorCode.AUTH);
    assertThat(error).hasMessageStartingWith(URL + " rejected the credentials for user 'user'");
    assertThat(error.getCause())
        .isInstanceOf(GitException.class)
        .hasMessageStartingWith("unexpected authentication failure");
  }

  @Test
  void namesTheHostInsteadOfWinHttpsCancelledCheckForAnUntrustedTlsCertificate() {
    GitException winHttp = untrustedTlsCertificate("user cancelled certificate check");
    GitException openSsl = untrustedTlsCertificate("certificate verify failed: self-signed certificate");

    assertThat(winHttp.code()).isEqualTo(ErrorCode.CERTIFICATE);
    assertThat(winHttp)
        .hasMessageStartingWith("host presented a TLS certificate that the system does not trust")
        .cause()
        .hasMessageStartingWith("user cancelled certificate check");
    assertThat(openSsl.code()).isEqualTo(ErrorCode.CERTIFICATE);
    assertThat(openSsl).hasMessageStartingWith("certificate verify failed: self-signed certificate");
  }

  private static GitException untrustedTlsCertificate(String message) {
    FetchOptions options = new FetchOptions().logLevel(Logger.Level.NONE);
    return catchThrowableOfType(
        GitException.class,
        () ->
            NetworkOperationRunner.runWithRetriesAndLogging(
                OPERATION,
                options,
                runner -> {
                  try (Arena arena = Arena.ofConfined()) {
                    RemoteCallbacks callbacks = new RemoteCallbacks(arena, runner, options, URL);
                    MemorySegment cert = arena.allocate(git2().git_cert$sizeof());
                    git2().git_cert$cert_type(cert, git2().GIT_CERT_X509());
                    assertThat(callbacks.checkCertificate(cert, 0, arena.allocateFrom("host"), MemorySegment.NULL))
                        .isEqualTo(git2().GIT_PASSTHROUGH());
                    git2().git_error_set_str(git2().GIT_ERROR_HTTP(), arena.allocateFrom(message));
                    callbacks.check(git2().GIT_ECERTIFICATE());
                    return List.of();
                  }
                },
                () -> {}));
  }

  private static int userpass() {
    return git2().GIT_CREDENTIAL_USERPASS_PLAINTEXT();
  }

  private static int withDefault() {
    return userpass() | git2().GIT_CREDENTIAL_DEFAULT();
  }

  private static GitException failure(String url, int allowedTypes, int errorClass, String message, int result) {
    return failure(
        new FetchOptions(), url, url, allowedTypes, 1, git2().GIT_PASSTHROUGH(), errorClass, message, result);
  }

  private static GitException refusal(int allowedTypes, int errorClass, String message, int result) {
    FetchOptions credentials = new FetchOptions().credentials("user", "secret");
    return failure(
        credentials, URL, OTHER_ORIGIN_URL, allowedTypes, 1, git2().GIT_PASSTHROUGH(), errorClass, message, result);
  }

  private static GitException failure(
      FetchOptions options,
      String credentialUrl,
      String challengeUrl,
      int allowedTypes,
      int challenges,
      int lastAnswer,
      int errorClass,
      String message,
      int result) {
    options.logLevel(Logger.Level.NONE);
    return catchThrowableOfType(
        GitException.class,
        () ->
            NetworkOperationRunner.runWithRetriesAndLogging(
                OPERATION,
                options,
                runner -> {
                  try (Arena arena = Arena.ofConfined()) {
                    RemoteCallbacks callbacks = new RemoteCallbacks(arena, runner, options, credentialUrl);
                    for (int challenge = 1; challenge <= challenges; challenge++) {
                      MemorySegment credential = arena.allocate(ADDRESS);
                      int answer =
                          callbacks.acquireCredentialOnce(
                              credential,
                              arena.allocateFrom(challengeUrl),
                              MemorySegment.NULL,
                              allowedTypes,
                              MemorySegment.NULL);
                      if (answer == 0) {
                        git2().git_credential_free(credential.get(ADDRESS, 0));
                      }
                      assertThat(answer).isEqualTo(challenge < challenges ? 0 : lastAnswer);
                    }
                    git2().git_error_set_str(errorClass, arena.allocateFrom(message));
                    callbacks.check(result);
                    return List.of();
                  }
                },
                () -> {}));
  }
}
