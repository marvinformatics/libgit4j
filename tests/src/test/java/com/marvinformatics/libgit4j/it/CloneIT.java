package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CloneBuilder;
import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.Logger;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Operation;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Retryer;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Clones SHA-1 and SHA-256 repositories over HTTP through the public API: revisions, depth,
 * credentials and their origin binding, redirects, retries, cancellation and reporting.
 */
class CloneIT {

  private static final String WINDOWS_REDIRECT_REPLAY_LOOP = "too many redirects or authentication replays";

  @TempDir static Path root;
  @TempDir Path target;

  private static Fixture fixture;

  @BeforeAll
  static void createFixtureRepositoriesAndStartGitHttpBackend() throws IOException {
    fixture = new Fixture(root);
  }

  @AfterAll
  static void stopGitHttpBackend() {
    fixture.close();
  }

  @AfterEach
  void clearInterrupt() {
    Thread.interrupted();
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void detectsObjectFormatOverProtocolV0(ObjectFormat format) throws IOException {
    try (Repository repository =
        Repository.clone(fixture.url(Fixture.permissiveRepositoryName(format)), target)) {
      assertThat(repository.objectFormat()).isEqualTo(format);
      assertThat(readHeadCommitId(repository)).isEqualTo(fixture.history(format).tip());
      assertThat(repository.isShallow()).isFalse();
    }
    assertThat(Files.readString(target.resolve("three"))).isEqualToNormalizingNewlines("three\n");
    assertThat(fixture.server().requestsWithGitProtocolHeader(Fixture.permissiveRepositoryName(format)))
        .isEmpty();
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void clonesOnlyTheRevisionIdAtDepthOne(ObjectFormat format) {
    String middle = fixture.history(format).middle();

    try (Repository repository =
        new CloneBuilder().revision(middle).fetchOptions(new FetchOptions().depth(1)).clone(fixture.url(Fixture.permissiveRepositoryName(format)), target)) {
      assertThat(repository.objectFormat()).isEqualTo(format);
      try (Reference head = repository.head()) {
        assertThat(head.name()).isEqualTo("HEAD");
      }
      assertThat(readHeadCommitId(repository)).isEqualTo(middle);
      assertThat(repository.isShallow()).isTrue();
      assertThatThrownBy(() -> repository.revParse(middle + "^")).isInstanceOf(GitException.class);
      assertThatThrownBy(() -> repository.revParse(fixture.history(format).tip()))
          .isInstanceOf(GitException.class);
    }
    assertThat(target.resolve("two")).exists();
    assertThat(target.resolve("three")).doesNotExist();
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void clonesReachableRevisionIdWithoutServerOptIn(ObjectFormat format) {
    String middle = fixture.history(format).middle();

    try (Repository repository =
        new CloneBuilder().revision(middle).fetchOptions(new FetchOptions().depth(1)).clone(fixture.url(Fixture.strictRepositoryName(format)), target)) {
      assertThat(readHeadCommitId(repository)).isEqualTo(middle);
    }
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void clonesUnreachableRevisionIdWhenServerAllowsAnyId(ObjectFormat format) {
    String unreachable = fixture.history(format).unreachable();

    try (Repository repository =
        new CloneBuilder().revision(unreachable).fetchOptions(new FetchOptions().depth(1)).clone(fixture.url(Fixture.permissiveRepositoryName(format)), target)) {
      assertThat(readHeadCommitId(repository)).isEqualTo(unreachable);
    }
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void rejectsUnreachableRevisionIdWithoutServerOptIn(ObjectFormat format) {
    String unreachable = fixture.history(format).unreachable();

    assertThatThrownBy(
            () ->
                new CloneBuilder()
                    .revision(unreachable)
                    .fetchOptions(new FetchOptions().depth(1))
                    .clone(fixture.url(Fixture.strictRepositoryName(format)), target))
        .isInstanceOf(GitException.class)
        .hasMessageContaining("unexpected packet type");
    assertThat(target).isEmptyDirectory();
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void resolvesNonDefaultBranchThroughOrigin(ObjectFormat format) {
    try (Repository repository =
        new CloneBuilder().revision("feature").fetchOptions(new FetchOptions().depth(1)).clone(fixture.url(Fixture.permissiveRepositoryName(format)), target)) {
      assertThat(readHeadCommitId(repository)).isEqualTo(fixture.history(format).feature());
    }
    assertThat(target.resolve("feature")).exists();
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void resolvesAbbreviatedRevisionInFullHistory(ObjectFormat format) {
    String middle = fixture.history(format).middle();

    try (Repository repository =
        new CloneBuilder().revision(middle.substring(0, 10)).clone(fixture.url(Fixture.permissiveRepositoryName(format)), target)) {
      assertThat(readHeadCommitId(repository)).isEqualTo(middle);
    }
  }

  @Test
  void treatsFortyHexCharactersAsAnAbbreviationOnASha256Remote() {
    String middle = fixture.history(ObjectFormat.SHA256).middle();

    try (Repository repository =
        new CloneBuilder()
            .revision(middle.substring(0, 40))
            .clone(fixture.url(Fixture.permissiveRepositoryName(ObjectFormat.SHA256)), target)) {
      assertThat(repository.objectFormat()).isEqualTo(ObjectFormat.SHA256);
      assertThat(readHeadCommitId(repository)).isEqualTo(middle);
    }
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void cannotResolveAbbreviatedRevisionBeyondDepth(ObjectFormat format) {
    String middle = fixture.history(format).middle();
    Path createdByClone = target.resolve("clone");

    assertThatThrownBy(
            () ->
                new CloneBuilder()
                    .revision(middle.substring(0, 10))
                    .fetchOptions(new FetchOptions().depth(1))
                    .clone(fixture.url(Fixture.permissiveRepositoryName(format)), createdByClone))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    assertThat(createdByClone).doesNotExist();
  }

  @Test
  void authenticatesWithCredentials() {
    FetchOptions options = new FetchOptions().credentials(Fixture.USERNAME, Fixture.PASSWORD);

    try (Repository repository =
        new CloneBuilder()
            .fetchOptions(options)
            .clone(fixture.url(Fixture.privateRepositoryName(ObjectFormat.SHA256)), target)) {
      assertThat(readHeadCommitId(repository)).isEqualTo(fixture.history(ObjectFormat.SHA256).tip());
    }
  }

  @Test
  void failsWithAuthErrorWithoutResubmittingRejectedCredentials() {
    int unauthorizedResponsesBeforeClone = fixture.server().unauthorizedResponseCount();
    FetchOptions options = new FetchOptions().credentials(Fixture.USERNAME, "wrong");

    assertThatThrownBy(
            () ->
                new CloneBuilder()
                    .fetchOptions(options)
                    .clone(fixture.url(Fixture.privateRepositoryName(ObjectFormat.SHA256)), target))
        .isInstanceOfSatisfying(
            GitException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.AUTH);
              assertThat(e.isTransientNetworkFailure()).isFalse();
            });
    assertThat(fixture.server().unauthorizedResponseCount() - unauthorizedResponsesBeforeClone)
        .isEqualTo(2);
  }

  @Test
  void threadInterruptCancelsCloneAndKeepsInterruptFlag() {
    Thread.currentThread().interrupt();

    assertThatThrownBy(
            () -> Repository.clone(fixture.url(Fixture.permissiveRepositoryName(ObjectFormat.SHA256)), target))
        .isInstanceOfSatisfying(
            GitException.class,
            e -> {
              assertThat(e.isCancelled()).isTrue();
              assertThat(e.isTransientNetworkFailure()).isFalse();
            });
    assertThat(Thread.interrupted()).isTrue();
  }

  @Test
  void refusedConnectionFailsWithNetworkError() throws IOException {
    String refused = refusedUrl();

    assertThatThrownBy(() -> Repository.clone(refused, target))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.isTransientNetworkFailure()).isTrue());
  }

  @Test
  void cloneByFullIdIntoNonEmptyDirectoryKeepsTheFiles() throws IOException {
    Files.writeString(target.resolve("precious.txt"), "mine");
    Files.createDirectories(target.resolve("sub"));
    Files.writeString(target.resolve("sub").resolve("nested.txt"), "mine");
    FetchOptions options =
        new FetchOptions()
            .retryer(new Retryer.Default(1, Duration.ZERO, Duration.ZERO))
            .logLevel(Logger.Level.NONE);
    String refused = refusedUrl();

    assertThatThrownBy(
            () ->
                new CloneBuilder()
                    .revision(fixture.history(ObjectFormat.SHA1).middle())
                    .fetchOptions(options)
                    .clone(refused, target))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
    assertThat(target.resolve("precious.txt")).hasContent("mine");
    assertThat(target.resolve("sub").resolve("nested.txt")).hasContent("mine");
    assertThat(target.resolve(".git")).doesNotExist();
  }

  @Test
  void cloneByFullIdIntoAnExistingRepositoryLeavesItUntouched() throws IOException {
    Repository.init(target).close();
    byte[] config = Files.readAllBytes(target.resolve(".git").resolve("config"));

    assertThatThrownBy(
            () ->
                new CloneBuilder()
                    .revision(fixture.history(ObjectFormat.SHA256).middle())
                    .clone(fixture.url(Fixture.permissiveRepositoryName(ObjectFormat.SHA256)), target))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
    assertThat(target.resolve(".git").resolve("config")).hasBinaryContent(config);
  }

  @Test
  @DisabledOnOs(value = OS.WINDOWS, disabledReason = "libgit2's Windows transport follows only redirects to https://")
  void credentialsFollowARedirectOnTheSameOrigin() {
    FetchOptions options = new FetchOptions().credentials(Fixture.USERNAME, Fixture.PASSWORD);

    try (Repository repository =
        new CloneBuilder()
            .fetchOptions(options)
            .clone(
                fixture.server().redirectUrl(Fixture.privateRepositoryName(ObjectFormat.SHA1)), target)) {
      assertThat(readHeadCommitId(repository)).isEqualTo(fixture.history(ObjectFormat.SHA1).tip());
    }
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void libgit2sWindowsTransportNeverFollowsARedirectToPlainHttp() {
    FetchOptions options = new FetchOptions().credentials(Fixture.USERNAME, Fixture.PASSWORD);

    assertThatThrownBy(
            () ->
                new CloneBuilder()
                    .fetchOptions(options)
                    .clone(fixture.server().redirectUrl(Fixture.privateRepositoryName(ObjectFormat.SHA1)), target))
        .isInstanceOf(GitException.class)
        .hasMessageContaining(WINDOWS_REDIRECT_REPLAY_LOOP);
  }

  @ParameterizedTest
  @CsvSource({"false, 0", "true, 0", "false, 1"})
  void credentialsNeverFollowARedirectToAnotherHost(boolean byFullId, int depth) {
    FetchOptions options =
        new FetchOptions()
            .credentials(Fixture.USERNAME, Fixture.PASSWORD)
            .depth(depth)
            .logLevel(Logger.Level.NONE);
    String otherOrigin = fixture.server().otherOrigin();
    CloneBuilder builder = new CloneBuilder().fetchOptions(options);
    if (byFullId) {
      builder.revision(fixture.history(ObjectFormat.SHA1).middle());
    }

    assertThatThrownBy(
            () ->
                builder
                    .clone(
                        fixture.server().offSiteRedirectUrl(Fixture.privateRepositoryName(ObjectFormat.SHA1)),
                        target))
        .isInstanceOf(GitException.class)
        .hasMessageContaining(OS.WINDOWS.isCurrentOs() ? WINDOWS_REDIRECT_REPLAY_LOOP : "cannot redirect");
    assertThat(fixture.server().authorizedRequests()).noneMatch(request -> request.startsWith(otherOrigin));
  }

  @ParameterizedTest
  @ValueSource(strings = {"x-access-token:dummy-stale", "dummy-stale", "x-access-token:dummy%40stale"})
  void neverReportsSecretsFromTheUrl(String userInfo) {
    RecordingLogger logger = new RecordingLogger();
    FetchOptions options =
        new FetchOptions()
            .credentials(Fixture.USERNAME, "wrong")
            .logger(logger)
            .logLevel(Logger.Level.FULL);
    String url =
        fixture
            .url(Fixture.privateRepositoryName(ObjectFormat.SHA1))
            .replace("http://", "http://" + userInfo + "@");

    assertThatThrownBy(() -> new CloneBuilder().fetchOptions(options).clone(url, target))
        .isInstanceOfSatisfying(
            GitException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.AUTH);
              assertThat(e.getMessage()).doesNotContain("stale");
            });
    assertThat(logger.lines).isNotEmpty().noneMatch(line -> line.contains("stale"));
  }

  @Test
  void aFailingLoggerFailsTheCloneWithItsCause() {
    IllegalStateException broken = new IllegalStateException("broken logger");
    Logger logger =
        new Logger() {
          @Override
          protected void log(Operation operation, String format, Object... args) {}

          @Override
          protected void logCheckoutProgress(
              Operation operation, String checkedOutFilePath, long completedFiles, long totalFiles) {
            throw broken;
          }
        };
    FetchOptions options =
        new FetchOptions()
            .logger(logger)
            .retryer(new Retryer.Default(2, Duration.ZERO, Duration.ZERO));

    assertThatThrownBy(
            () -> new CloneBuilder().fetchOptions(options).clone(fixture.url(Fixture.permissiveRepositoryName(ObjectFormat.SHA1)), target))
        .isInstanceOfSatisfying(
            GitException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.USER);
              assertThat(e.isTransientNetworkFailure()).isFalse();
            })
        .hasCause(broken);
  }

  private static String refusedUrl() throws IOException {
    try (ServerSocket socket = new ServerSocket(0)) {
      return "http://127.0.0.1:" + socket.getLocalPort() + "/missing.git";
    }
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void logsTheCheckedOutCommitLikeGit(ObjectFormat format) {
    RecordingLogger logger = new RecordingLogger();
    String middle = fixture.history(format).middle();

    try (Repository repository =
        new CloneBuilder()
            .revision(middle)
            .fetchOptions(new FetchOptions().depth(1).logger(logger).logLevel(Logger.Level.BASIC))
            .clone(fixture.url(Fixture.permissiveRepositoryName(format)), target)) {
      assertThat(repository.objectFormat()).hasToString(format.toString());
      assertThat(repository.isShallow()).isTrue();
    }
    assertThat(logger.lines).contains("HEAD is now at " + middle.substring(0, 7) + " two");
  }

  @Test
  void ignoresTheDepthOfALocalPathCloneWithGitsWarning() {
    RecordingLogger logger = new RecordingLogger();
    String localPath =
        fixture.localPath(Fixture.permissiveRepositoryName(ObjectFormat.SHA1)).toString();

    try (Repository repository =
        new CloneBuilder()
            .fetchOptions(new FetchOptions().depth(1).logger(logger).logLevel(Logger.Level.BASIC))
            .clone(localPath, target)) {
      assertThat(repository.isShallow()).isFalse();
      try (GitObject parent = repository.revParse(fixture.history(ObjectFormat.SHA1).tip() + "^")) {
        assertThat(parent.id()).hasToString(fixture.history(ObjectFormat.SHA1).middle());
      }
    }
    assertThat(logger.lines)
        .startsWith("warning: --depth is ignored in local clones; use file:// instead.");
  }

  @Test
  void refusesAShallowCloneFromAFileUrlAsLibgit2Does() {
    String fileUrl =
        fixture.localPath(Fixture.permissiveRepositoryName(ObjectFormat.SHA1)).toUri().toString();

    assertThatThrownBy(
            () ->
                new CloneBuilder()
                    .fetchOptions(new FetchOptions().depth(1).logLevel(Logger.Level.NONE))
                    .clone(fileUrl, target))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED))
        .hasMessageContaining("shallow fetch is not supported by the local transport");
  }

  @Test
  void retriesTransientFailuresAfterCleaningTheTarget() {
    RecordingLogger logger = new RecordingLogger();
    FetchOptions options =
        new FetchOptions()
            .retryer(new Retryer.Default(2, Duration.ZERO, Duration.ZERO))
            .logger(logger)
            .logLevel(Logger.Level.BASIC);
    fixture.server().respondServiceUnavailableToNextRequests(1);

    try (Repository repository =
        new CloneBuilder()
            .revision(fixture.history(ObjectFormat.SHA256).middle())
            .fetchOptions(options)
            .clone(fixture.url(Fixture.permissiveRepositoryName(ObjectFormat.SHA256)), target)) {
      assertThat(readHeadCommitId(repository)).isEqualTo(fixture.history(ObjectFormat.SHA256).middle());
    }
    assertThat(logger.retriedErrors)
        .hasSize(1)
        .allSatisfy(e -> assertThat(e.isTransientNetworkFailure()).isTrue());
    assertThat(logger.errors).isEmpty();
  }

  @Test
  void logsTheCloneAtFullLevelWithoutLeakingThePassword() {
    RecordingLogger logger = new RecordingLogger();
    FetchOptions options =
        new FetchOptions()
            .depth(1)
            .credentials(Fixture.USERNAME, Fixture.PASSWORD)
            .logger(logger)
            .logLevel(Logger.Level.FULL);
    String url = fixture.url(Fixture.privateRepositoryName(ObjectFormat.SHA256));
    String middleRevisionId = fixture.history(ObjectFormat.SHA256).middle();

    new CloneBuilder().revision(middleRevisionId).fetchOptions(options).clone(url, target).close();

    Operation expectedCloneOperation = new Operation.Clone(url, middleRevisionId, 1);
    assertThat(logger.startedOperations).containsExactly(expectedCloneOperation);
    assertThat(logger.endedOperations).containsExactly(expectedCloneOperation);
    assertThat(logger.credentialUsernames).containsExactly(Fixture.USERNAME);
    assertThat(logger.transferProgressReports).isNotEmpty();
    assertThat(logger.remoteMessages).isNotEmpty();
    assertThat(logger.lines).noneMatch(line -> line.contains(Fixture.PASSWORD));
  }

  private static String readHeadCommitId(Repository repository) {
    try (Reference head = repository.head();
        Commit commit = head.peelToCommit()) {
      return commit.id().toString();
    }
  }
}
